package io.github.adrijshikhar.retrypool;

/**
 * Point-in-time immutable snapshot of a {@link RetryExecutor}'s counters.
 *
 * @param submitted tasks accepted via submit/submitAll
 * @param succeeded tasks whose future completed normally
 * @param exhausted tasks that failed after using all retries
 * @param aborted tasks that failed with a non-retryable exception
 * @param retriesScheduled total retries scheduled across all tasks
 * @param timedOut attempts cancelled by the per-attempt timeout
 * @param rejected submissions rejected by the work executor
 * @param activeTasks tasks not yet in a terminal state
 * @param queuedTasks work-queue depth when the work pool is a ThreadPoolExecutor, else -1
 * @param totalExecutionMillis sum of all attempt durations
 */
public record RetryExecutorStats(
    long submitted,
    long succeeded,
    long exhausted,
    long aborted,
    long retriesScheduled,
    long timedOut,
    long rejected,
    int activeTasks,
    int queuedTasks,
    long totalExecutionMillis) {}
