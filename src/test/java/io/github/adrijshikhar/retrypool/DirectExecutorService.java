package io.github.adrijshikhar.retrypool;

import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/** Runs every task inline on the caller thread. Supports manual rejection for tests. */
final class DirectExecutorService extends AbstractExecutorService {
  private boolean shutdown;
  boolean rejectNext;
  boolean swallowNext;

  @Override
  public void execute(Runnable command) {
    if (shutdown) {
      throw new RejectedExecutionException("executor shut down");
    }
    if (rejectNext) {
      rejectNext = false;
      throw new RejectedExecutionException("rejected by test");
    }
    if (swallowNext) {
      swallowNext = false;
      return; // simulate an attempt that never finishes
    }
    command.run();
  }

  @Override
  public void shutdown() {
    shutdown = true;
  }

  @Override
  public List<Runnable> shutdownNow() {
    shutdown = true;
    return List.of();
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
}
