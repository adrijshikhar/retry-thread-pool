package io.github.adrijshikhar.retrypool;

/**
 * Recorded as an attempt's failure when the attempt exceeded {@code RetryPolicy.attemptTimeout}.
 * Retryable under the default policy.
 */
public final class TaskTimeoutException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public TaskTimeoutException(String message) {
    super(message);
  }
}
