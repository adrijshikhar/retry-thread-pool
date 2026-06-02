package io.github.adrijshikhar.retrypool;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledFuture;

/**
 * Per-task mutable state. The executions counter is written single-threaded (one attempt at a time
 * per task), but reads cross threads — the watchdog reads it from the scheduler thread — so it is
 * declared volatile to establish the necessary happens-before visibility.
 */
final class RetryTask<T> {
  private final String name;
  private final Callable<T> callable;
  private final RetryPolicy policy;
  private final CompletableFuture<T> future = new CompletableFuture<>();
  private volatile int executions;
  private volatile Future<?> currentAttempt;
  private volatile ScheduledFuture<?> watchdog;

  RetryTask(String name, Callable<T> callable, RetryPolicy policy) {
    this.name = name;
    this.callable = callable;
    this.policy = policy;
  }

  String name() {
    return name;
  }

  Callable<T> callable() {
    return callable;
  }

  RetryPolicy policy() {
    return policy;
  }

  CompletableFuture<T> future() {
    return future;
  }

  /** Executions dispatched so far (incremented when an attempt is dispatched, before it runs). */
  int executions() {
    return executions;
  }

  void markExecutionStarted() {
    executions++;
  }

  void setCurrentAttempt(Future<?> attempt) {
    this.currentAttempt = attempt;
  }

  void cancelCurrentAttempt() {
    Future<?> attempt = currentAttempt;
    if (attempt != null) {
      attempt.cancel(true);
    }
  }

  void setWatchdog(ScheduledFuture<?> watchdog) {
    this.watchdog = watchdog;
  }

  void cancelWatchdog() {
    ScheduledFuture<?> w = watchdog;
    if (w != null) {
      w.cancel(false);
    }
  }
}
