package io.nemesis.thread.retry;

import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

/**
 * NamedFutureTask is a FutureTask that has a name associated with it. This name is used to identify
 * the task in the thread pool.
 *
 * @param <V> The result type returned by this FutureTask's {@code get} method
 * @author Adrij Shikhar
 */
public class NamedFutureTask<V> extends FutureTask<V> {
  private final String taskName;

  public NamedFutureTask(Runnable runnable, V result, String taskName) {
    super(runnable, result);
    this.taskName = taskName;
  }

  public NamedFutureTask(Callable<V> callable, String taskName) {
    super(callable);
    this.taskName = taskName;
  }

  public String getTaskName() {
    return taskName;
  }

  /**
   * The run state of a task, initially PENDING. The run state transitions to a terminal state only
   * in methods set, setException, and cancel. When the task is submitted, the state is NEW. During
   * completion, state may take on transient values of COMPLETING (while outcome is being set) or
   * INTERRUPTING (only while interrupting the runner to satisfy a cancel(true)). Transitions from
   * these intermediate to final states use cheaper ordered/lazy writes because values are unique
   * and cannot be further modified. The FAILED state is reached when the task has been retried the
   * max retry count and still was not able to complete. Possible state transitions:
   *
   * <p>PENDING -> NEW -> COMPLETING -> NORMAL
   *
   * <p>PENDING -> NEW -> COMPLETING -> EXCEPTIONAL -> FAILED (after retrying <i>maxRetryCount</i>
   * times)
   *
   * <p>PENDING -> NEW -> CANCELLED -> FAILED (after retrying <i>maxRetryCount</i> times)
   *
   * <p>PENDING -> NEW -> INTERRUPTING -> INTERRUPTED -> FAILED (after retrying <i>maxRetryCount</i>
   * times)
   */
  enum TaskState {
    PENDING(-1, "PENDING"),
    NEW(0, "NEW"),
    COMPLETING(1, "COMPLETING"),
    NORMAL(2, "NORMAL"),
    EXCEPTIONAL(3, "EXCEPTIONAL"),
    CANCELLED(4, "CANCELLED"),
    INTERRUPTING(5, "INTERRUPTING"),
    INTERRUPTED(6, "INTERRUPTED"),
    FAILED(7, "FAILED"),
    UNKNOWN(8, "UNKNOWN");

    final int value;
    final String identifier;

    static final String PREFIX = "TASK_STATE_";

    TaskState(int value, String identifier) {
      this.value = value;
      this.identifier = PREFIX + identifier;
    }

    public static TaskState fromValue(int value) {
      for (TaskState state : TaskState.values()) {
        if (state.value == value) {
          return state;
        }
      }
      return UNKNOWN;
    }

    public static TaskState fromIdentifierOrName(String identifier) {

      if (!identifier.startsWith(PREFIX)) {
        identifier = PREFIX + identifier;
      }
      for (TaskState state : TaskState.values()) {
        if (state.identifier.equalsIgnoreCase(identifier)) {
          return state;
        }
      }
      return UNKNOWN;
    }

    public static boolean isUnfinished(TaskState state) {
      return state.value < NORMAL.value;
    }

    public static boolean isSuccessfullyDone(TaskState state) {
      return state == NORMAL;
    }

    public static boolean isExceptional(TaskState state) {
      return NORMAL.value < state.value && state.value < FAILED.value;
    }

    public static boolean isFailed(TaskState state) {
      return FAILED.value == state.value;
    }

    public static boolean isPending(TaskState state) {
      return PENDING.value == state.value;
    }

    public String getIdentifier() {
      return identifier;
    }
  }
}
