package io.github.adrijshikhar.retrypool;

/**
 * Recorded as an attempt's failure when the attempt exceeded {@code RetryPolicy.attemptTimeout}.
 * Retryable under the default policy.
 */
public final class TaskTimeoutException extends RuntimeException {
  public TaskTimeoutException(String message) {
    super(message);
  }
}
