package io.github.adrijshikhar.retrypool;

/**
 * Thrown (as the exceptional completion of a task's future) when a task has used up all retries and
 * still failed. The {@linkplain #getCause() cause} is the last failure.
 */
public final class RetryExhaustedException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  /** Name of the task that exhausted its retries. */
  private final String taskName;

  /** Total executions performed (initial attempt + retries). */
  private final int attempts;

  /**
   * Creates an exhaustion exception describing the failed task.
   *
   * @param taskName name of the task that exhausted its retries
   * @param attempts total executions performed (initial attempt + retries)
   * @param cause the last failure that triggered exhaustion
   */
  public RetryExhaustedException(String taskName, int attempts, Throwable cause) {
    super("Task '" + taskName + "' failed after " + attempts + " attempts", cause);
    this.taskName = taskName;
    this.attempts = attempts;
  }

  /**
   * Name of the task that exhausted its retries.
   *
   * @return the task name
   */
  public String taskName() {
    return taskName;
  }

  /**
   * Total executions performed (initial attempt + retries).
   *
   * @return the number of attempts made
   */
  public int attempts() {
    return attempts;
  }
}
