package io.github.adrijshikhar.retrypool;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Delayed;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * ScheduledExecutorService stub: records scheduled work instead of timing it. Tests fire entries
 * with {@link #runNext()} and assert on {@link #lastDelay}.
 */
final class ManualScheduler implements ScheduledExecutorService {

  record Scheduled(Runnable command, Duration delay, ScheduledTask<?> future) {}

  final Deque<Scheduled> queue = new ArrayDeque<>();
  Duration lastDelay;
  private boolean shutdown;

  /** Runs the oldest scheduled entry, unless its future was cancelled. */
  void runNext() {
    if (queue.isEmpty()) {
      throw new IllegalStateException("ManualScheduler queue is empty — no task was scheduled");
    }
    Scheduled s = queue.removeFirst();
    if (!s.future().isCancelled()) {
      s.command().run();
    }
  }

  int pendingCount() {
    return queue.size();
  }

  @Override
  public ScheduledFuture<?> schedule(Runnable command, long delay, TimeUnit unit) {
    if (shutdown) {
      throw new RejectedExecutionException("scheduler shut down");
    }
    lastDelay = Duration.ofNanos(unit.toNanos(delay));
    ScheduledTask<Void> future = new ScheduledTask<>(command);
    queue.addLast(new Scheduled(command, lastDelay, future));
    return future;
  }

  static final class ScheduledTask<V> extends FutureTask<V> implements ScheduledFuture<V> {
    ScheduledTask(Runnable runnable) {
      super(runnable, null);
    }

    @Override
    public long getDelay(TimeUnit unit) {
      return 0;
    }

    @Override
    public int compareTo(Delayed o) {
      return 0;
    }
  }

  // --- unsupported surface (engine never calls these) ---

  @Override
  public <V> ScheduledFuture<V> schedule(Callable<V> callable, long delay, TimeUnit unit) {
    throw new UnsupportedOperationException();
  }

  @Override
  public ScheduledFuture<?> scheduleAtFixedRate(
      Runnable command, long initialDelay, long period, TimeUnit unit) {
    throw new UnsupportedOperationException();
  }

  @Override
  public ScheduledFuture<?> scheduleWithFixedDelay(
      Runnable command, long initialDelay, long delay, TimeUnit unit) {
    throw new UnsupportedOperationException();
  }

  @Override
  public void shutdown() {
    shutdown = true;
  }

  @Override
  public List<Runnable> shutdownNow() {
    shutdown = true;
    List<Runnable> pending = queue.stream().map(Scheduled::command).toList();
    queue.clear();
    return pending;
  }

  @Override
  public boolean isShutdown() {
    return shutdown;
  }

  @Override
  public boolean isTerminated() {
    return shutdown;
  }

  @Override
  public boolean awaitTermination(long timeout, TimeUnit unit) {
    return true;
  }

  @Override
  public void execute(Runnable command) {
    if (shutdown) {
      throw new RejectedExecutionException("scheduler shut down");
    }
    command.run();
  }

  @Override
  public <T> java.util.concurrent.Future<T> submit(Callable<T> task) {
    throw new UnsupportedOperationException();
  }

  @Override
  public <T> java.util.concurrent.Future<T> submit(Runnable task, T result) {
    throw new UnsupportedOperationException();
  }

  @Override
  public java.util.concurrent.Future<?> submit(Runnable task) {
    throw new UnsupportedOperationException();
  }

  @Override
  public <T> List<java.util.concurrent.Future<T>> invokeAll(
      java.util.Collection<? extends Callable<T>> tasks) {
    throw new UnsupportedOperationException();
  }

  @Override
  public <T> List<java.util.concurrent.Future<T>> invokeAll(
      java.util.Collection<? extends Callable<T>> tasks, long timeout, TimeUnit unit) {
    throw new UnsupportedOperationException();
  }

  @Override
  public <T> T invokeAny(java.util.Collection<? extends Callable<T>> tasks) {
    throw new UnsupportedOperationException();
  }

  @Override
  public <T> T invokeAny(
      java.util.Collection<? extends Callable<T>> tasks, long timeout, TimeUnit unit) {
    throw new UnsupportedOperationException();
  }
}
