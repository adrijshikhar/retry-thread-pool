package io.github.adrijshikhar.retrypool;

/**
 * Recorded as an attempt's failure when the attempt exceeded {@code RetryPolicy.attemptTimeout}.
 * Retryable under the default policy.
 */
public final class TaskTimeoutException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  /**
   * Creates a timeout exception with the given detail message.
   *
   * @param message describes which attempt of which task timed out and after how long
   */
  public TaskTimeoutException(String message) {
    super(message);
  }
}
