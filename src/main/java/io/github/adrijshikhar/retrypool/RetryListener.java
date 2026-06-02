package io.github.adrijshikhar.retrypool;

/**
 * Lifecycle callbacks for tasks running in a {@link RetryExecutor}. All methods default to no-op —
 * override only what you need. Exceptions thrown by listeners are caught and logged; they never
 * affect task execution.
 */
public interface RetryListener {

  /**
   * An attempt failed and a retry has been scheduled ({@code nextDelay} is set).
   *
   * @param event the event describing the failed attempt and scheduled retry
   */
  default void onRetry(TaskEvent event) {}

  /**
   * The task completed successfully ({@code failure} is null).
   *
   * @param event the event describing the successful attempt
   */
  default void onSuccess(TaskEvent event) {}

  /**
   * The task used up all retries; its future failed with {@link RetryExhaustedException}.
   *
   * @param event the event describing the final failed attempt
   */
  default void onExhausted(TaskEvent event) {}

  /**
   * A non-retryable failure; the future failed with the original exception.
   *
   * @param event the event describing the aborting failure
   */
  default void onAbort(TaskEvent event) {}
}
