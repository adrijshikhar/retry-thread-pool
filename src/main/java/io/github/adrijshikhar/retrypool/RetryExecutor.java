package io.github.adrijshikhar.retrypool;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A retrying task executor. Wraps any {@link ExecutorService} and transparently retries failed
 * tasks according to a {@link RetryPolicy}.
 *
 * <pre>{@code
 * try (RetryExecutor executor = RetryExecutor.builder()
 *         .retryPolicy(RetryPolicy.builder()
 *             .maxRetries(3)
 *             .backoff(Backoff.exponentialWithJitter(Duration.ofMillis(100), Duration.ofSeconds(5)))
 *             .retryOn(IOException.class)
 *             .build())
 *         .build()) {
 *   CompletableFuture<String> result = executor.submit("fetch-user", () -> fetchUser(id));
 * }
 * }</pre>
 *
 * <p>Lifecycle: when the builder creates the work pool internally, this executor owns and shuts it
 * down. A user-supplied executor is never shut down by this class.
 */
public final class RetryExecutor implements AutoCloseable {
  private static final AtomicInteger POOL_SEQ = new AtomicInteger();

  private final ExecutorService workExecutor;
  private final ScheduledExecutorService scheduler;
  private final RetryPolicy defaultPolicy;
  private final boolean ownsWorkExecutor;
  private final StatsRecorder stats = new StatsRecorder();
  private final RetryCoordinator coordinator;
  private final AtomicInteger activeTasks = new AtomicInteger();
  private final CompletableFuture<Void> terminated = new CompletableFuture<>();
  private final Object lifecycleLock = new Object();
  private volatile boolean shutdown;

  RetryExecutor(
      ExecutorService workExecutor,
      ScheduledExecutorService scheduler,
      RetryPolicy defaultPolicy,
      RetryListener listener,
      boolean ownsWorkExecutor) {
    this.workExecutor = workExecutor;
    this.scheduler = scheduler;
    this.defaultPolicy = defaultPolicy;
    this.ownsWorkExecutor = ownsWorkExecutor;
    this.coordinator = new RetryCoordinator(workExecutor, scheduler, listener, stats);
  }

  /**
   * Creates a new builder for a {@link RetryExecutor}.
   *
   * @return a fresh builder with default policy and a no-op listener
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * Submits a task under the executor's default retry policy.
   *
   * @param <T> the task's result type
   * @param taskName a human-readable label for the task (used in events and logs)
   * @param task the work to run, retried on retryable failures
   * @return a future completed with the result, or failed once retries are exhausted or aborted
   */
  public <T> CompletableFuture<T> submit(String taskName, Callable<T> task) {
    return submit(taskName, task, defaultPolicy);
  }

  /**
   * Submits a task with a per-task policy override.
   *
   * @param <T> the task's result type
   * @param taskName a human-readable label for the task (used in events and logs)
   * @param task the work to run, retried on retryable failures
   * @param policy the policy governing this task's retries, overriding the executor default
   * @return a future completed with the result, or failed once retries are exhausted or aborted
   */
  public <T> CompletableFuture<T> submit(String taskName, Callable<T> task, RetryPolicy policy) {
    Objects.requireNonNull(taskName, "taskName");
    Objects.requireNonNull(task, "task");
    Objects.requireNonNull(policy, "policy");
    RetryTask<T> retryTask = new RetryTask<>(taskName, task, policy);
    synchronized (lifecycleLock) {
      if (shutdown) {
        throw new RejectedExecutionException("RetryExecutor is shut down");
      }
      stats.submitted.increment();
      activeTasks.incrementAndGet();
    }
    retryTask
        .future()
        .whenComplete(
            (r, e) -> {
              if (retryTask.future().isCancelled()) {
                retryTask.cancelCurrentAttempt();
                retryTask.cancelWatchdog();
              }
              if (activeTasks.decrementAndGet() == 0 && shutdown) {
                completeTermination();
              }
            });
    coordinator.execute(retryTask);
    return retryTask.future();
  }

  /**
   * Submits every entry of {@code tasks} under the default policy. Returned map iterates in the
   * same order as the input map.
   *
   * @param <T> the tasks' shared result type
   * @param tasks a map of task name to work; each entry is submitted under the default policy
   * @return an unmodifiable map of task name to its result future, in input iteration order
   */
  public <T> Map<String, CompletableFuture<T>> submitAll(Map<String, Callable<T>> tasks) {
    Objects.requireNonNull(tasks, "tasks");
    Map<String, CompletableFuture<T>> futures = new LinkedHashMap<>();
    tasks.forEach((name, task) -> futures.put(name, submit(name, task)));
    return java.util.Collections.unmodifiableMap(futures);
  }

  /**
   * Point-in-time snapshot of this executor's counters.
   *
   * @return an immutable snapshot of the current counters
   */
  public RetryExecutorStats stats() {
    int queued = workExecutor instanceof ThreadPoolExecutor tpe ? tpe.getQueue().size() : -1;
    return stats.snapshot(activeTasks.get(), queued);
  }

  /**
   * Stops accepting new tasks. In-flight attempts and already-scheduled retries run to completion.
   */
  public void shutdown() {
    synchronized (lifecycleLock) {
      shutdown = true;
      if (activeTasks.get() == 0) {
        completeTermination();
      }
    }
  }

  /**
   * {@link #shutdown()} then waits for all tasks to reach a terminal state.
   *
   * <p>If interrupted while waiting, restores the interrupt flag and returns before termination
   * completes.
   *
   * <p>Waits indefinitely; tasks with long backoff schedules delay termination accordingly.
   */
  @Override
  public void close() {
    shutdown();
    try {
      terminated.get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } catch (java.util.concurrent.ExecutionException e) {
      throw new IllegalStateException("termination future failed", e);
    }
  }

  private void completeTermination() {
    if (terminated.complete(null)) {
      scheduler.shutdown();
      if (ownsWorkExecutor) {
        workExecutor.shutdown();
      }
    }
  }

  /** Builder for {@link RetryExecutor}. */
  public static final class Builder {
    private ExecutorService executor;
    private RetryPolicy retryPolicy = RetryPolicy.ofDefaults();
    private RetryListener listener = new RetryListener() {};

    private Builder() {}

    /**
     * Work pool to run attempts on. When unset, an internal fixed pool is created and owned.
     *
     * @param executor the work pool to run attempts on; not shut down by this class
     * @return this builder
     */
    public Builder executor(ExecutorService executor) {
      this.executor = Objects.requireNonNull(executor, "executor");
      return this;
    }

    /**
     * Sets the default retry policy applied to tasks submitted without a per-task override.
     *
     * @param retryPolicy the default policy
     * @return this builder
     */
    public Builder retryPolicy(RetryPolicy retryPolicy) {
      this.retryPolicy = Objects.requireNonNull(retryPolicy, "retryPolicy");
      return this;
    }

    /**
     * Sets the listener notified of task lifecycle events.
     *
     * @param listener the lifecycle listener
     * @return this builder
     */
    public Builder listener(RetryListener listener) {
      this.listener = Objects.requireNonNull(listener, "listener");
      return this;
    }

    /**
     * Builds the configured {@link RetryExecutor}.
     *
     * @return a new executor
     */
    public RetryExecutor build() {
      int poolId = POOL_SEQ.incrementAndGet();
      boolean owns = executor == null;
      ExecutorService work =
          owns
              ? Executors.newFixedThreadPool(
                  Runtime.getRuntime().availableProcessors(),
                  namedFactory("retry-pool-worker-" + poolId, false))
              : executor;
      ScheduledExecutorService scheduler =
          Executors.newSingleThreadScheduledExecutor(
              namedFactory("retry-pool-scheduler-" + poolId, true));
      return new RetryExecutor(work, scheduler, retryPolicy, listener, owns);
    }

    private static ThreadFactory namedFactory(String prefix, boolean daemon) {
      AtomicInteger seq = new AtomicInteger();
      return r -> {
        Thread t = new Thread(r, prefix + "-" + seq.incrementAndGet());
        t.setDaemon(daemon);
        return t;
      };
    }
  }
}
