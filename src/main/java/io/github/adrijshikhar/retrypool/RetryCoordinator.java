package io.github.adrijshikhar.retrypool;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * The retry engine: runs attempts on the work executor, classifies outcomes, schedules retries and
 * timeout watchdogs on the shared scheduler. The scheduler never runs user code — it only
 * re-submits to the work executor and fires timeout cancellations.
 *
 * <p>Logging uses the JDK's {@link System.Logger} facade so the library has no logging dependency;
 * output is routed to whatever backend (SLF4J, Log4j, java.util.logging) the consuming application
 * provides, or discarded if none. Parameterized messages use {@link java.text.MessageFormat} syntax
 * ({@code {0}}), so literal single quotes are doubled ({@code ''}).
 */
final class RetryCoordinator {
  private static final Logger logger = System.getLogger(RetryCoordinator.class.getName());

  private final ExecutorService workExecutor;
  private final ScheduledExecutorService scheduler;
  private final RetryListener listener;
  private final StatsRecorder stats;

  RetryCoordinator(
      ExecutorService workExecutor,
      ScheduledExecutorService scheduler,
      RetryListener listener,
      StatsRecorder stats) {
    this.workExecutor = workExecutor;
    this.scheduler = scheduler;
    this.listener = listener;
    this.stats = stats;
  }

  <T> void execute(RetryTask<T> task) {
    if (task.future().isCancelled()) {
      return;
    }
    AtomicBoolean settled = new AtomicBoolean();
    // Count the execution on the dispatching thread, before submit, so timeout accounting on the
    // scheduler thread always observes the correct attempt number even if the work thread has not
    // started running the attempt yet.
    task.markExecutionStarted();
    Future<?> attempt;
    try {
      attempt = workExecutor.submit(() -> runAttempt(task, settled));
    } catch (RejectedExecutionException e) {
      stats.rejected.increment();
      task.future().completeExceptionally(e);
      return;
    }
    // Publish the attempt before arming the watchdog so the watchdog's cancelCurrentAttempt()
    // always sees the live attempt future.
    task.setCurrentAttempt(attempt);
    if (task.future().isCancelled()) {
      attempt.cancel(true);
      return;
    }
    task.policy()
        .attemptTimeout()
        .ifPresent(
            timeout -> {
              scheduleWatchdog(task, settled, timeout);
              // If the attempt already settled (inline or very fast executor) it could not cancel
              // a watchdog that did not exist yet — cancel it here instead of leaking it.
              if (settled.get()) {
                task.cancelWatchdog();
              }
            });
  }

  private <T> void scheduleWatchdog(RetryTask<T> task, AtomicBoolean settled, Duration timeout) {
    ScheduledFuture<?> watchdog =
        scheduler.schedule(
            () -> {
              if (settled.compareAndSet(false, true)) {
                int executionsSoFar = task.executions(); // read BEFORE cancel for accurate message
                task.cancelCurrentAttempt();
                stats.timedOut.increment();
                logger.log(
                    Level.DEBUG,
                    "task ''{0}'' attempt {1} timed out after {2}",
                    task.name(),
                    executionsSoFar,
                    timeout);
                TaskTimeoutException failure =
                    new TaskTimeoutException(
                        "attempt "
                            + executionsSoFar
                            + " of task '"
                            + task.name()
                            + "' timed out after "
                            + timeout);
                try {
                  workExecutor.submit(() -> handleFailure(task, failure, timeout));
                } catch (RejectedExecutionException e) {
                  stats.rejected.increment();
                  task.future().completeExceptionally(e);
                }
              }
            },
            timeout.toMillis(),
            TimeUnit.MILLISECONDS);
    task.setWatchdog(watchdog);
  }

  private <T> void runAttempt(RetryTask<T> task, AtomicBoolean settled) {
    long startNanos = System.nanoTime();
    try {
      T result = task.callable().call();
      if (settled.compareAndSet(false, true)) {
        task.cancelWatchdog();
        Duration duration = elapsed(startNanos);
        // Record stats before completing the future: a thread blocked on future.get() must observe
        // the updated counters the moment it wakes, otherwise stats() can lag a completed task.
        stats.totalExecutionMillis.add(duration.toMillis());
        stats.succeeded.increment();
        task.future().complete(result);
        logger.log(
            Level.DEBUG, "task ''{0}'' succeeded on attempt {1}", task.name(), task.executions());
        notifyListener(
            listener::onSuccess,
            new TaskEvent(
                task.name(), task.executions(), task.policy().maxRetries(), null, duration, null));
      }
    } catch (Throwable t) {
      if (t instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      if (settled.compareAndSet(false, true)) {
        task.cancelWatchdog();
        Duration duration = elapsed(startNanos);
        stats.totalExecutionMillis.add(duration.toMillis());
        handleFailure(task, t, duration);
      }
    }
  }

  private <T> void handleFailure(RetryTask<T> task, Throwable failure, Duration attemptDuration) {
    if (task.future().isDone()) {
      return;
    }
    RetryPolicy policy = task.policy();
    boolean retryable = policy.decide(failure) == RetryPolicy.FailureDecision.RETRY;
    int retriesSoFar = task.executions() - 1;

    if (retryable && retriesSoFar < policy.maxRetries()) {
      int retryNumber = retriesSoFar + 1;
      Duration delay = policy.backoff().delayFor(retryNumber);
      stats.retriesScheduled.increment();
      logger.log(
          Level.DEBUG,
          "task ''{0}'' attempt {1} failed ({2}); retry {3} of {4} in {5}",
          task.name(),
          task.executions(),
          failure,
          retryNumber,
          policy.maxRetries(),
          delay);
      notifyListener(
          listener::onRetry,
          new TaskEvent(
              task.name(),
              task.executions(),
              policy.maxRetries(),
              delay,
              attemptDuration,
              failure));
      try {
        scheduler.schedule(() -> execute(task), delay.toMillis(), TimeUnit.MILLISECONDS);
      } catch (RejectedExecutionException e) {
        stats.rejected.increment();
        task.future().completeExceptionally(e);
      }
    } else if (retryable) {
      stats.exhausted.increment();
      logger.log(
          Level.DEBUG, "task ''{0}'' exhausted after {1} attempts", task.name(), task.executions());
      notifyListener(
          listener::onExhausted,
          new TaskEvent(
              task.name(), task.executions(), policy.maxRetries(), null, attemptDuration, failure));
      task.future()
          .completeExceptionally(
              new RetryExhaustedException(task.name(), task.executions(), failure));
    } else {
      stats.aborted.increment();
      logger.log(Level.DEBUG, "task ''{0}'' aborted: {1}", task.name(), failure.toString());
      notifyListener(
          listener::onAbort,
          new TaskEvent(
              task.name(), task.executions(), policy.maxRetries(), null, attemptDuration, failure));
      task.future().completeExceptionally(failure);
    }
  }

  private void notifyListener(Consumer<TaskEvent> callback, TaskEvent event) {
    try {
      callback.accept(event);
    } catch (RuntimeException e) {
      logger.log(Level.WARNING, "retry listener threw for task '" + event.taskName() + "'", e);
    }
  }

  private static Duration elapsed(long startNanos) {
    return Duration.ofNanos(System.nanoTime() - startNanos);
  }
}
