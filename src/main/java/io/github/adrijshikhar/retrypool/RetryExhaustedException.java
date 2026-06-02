package io.github.adrijshikhar.retrypool;

/**
 * Thrown (as the exceptional completion of a task's future) when a task has used up all retries and
 * still failed. The {@linkplain #getCause() cause} is the last failure.
 */
public final class RetryExhaustedException extends RuntimeException {
  private static final long serialVersionUID = 1L;
  private final String taskName;
  private final int attempts;

  public RetryExhaustedException(String taskName, int attempts, Throwable cause) {
    super("Task '" + taskName + "' failed after " + attempts + " attempts", cause);
    this.taskName = taskName;
    this.attempts = attempts;
  }

  /** Name of the task that exhausted its retries. */
  public String taskName() {
    return taskName;
  }

  /** Total executions performed (initial attempt + retries). */
  public int attempts() {
    return attempts;
  }
}
