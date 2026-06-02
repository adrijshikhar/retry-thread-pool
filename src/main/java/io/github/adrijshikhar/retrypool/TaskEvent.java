package io.github.adrijshikhar.retrypool;

import java.time.Duration;

/**
 * Snapshot passed to {@link RetryListener} callbacks.
 *
 * @param taskName name given at submit time (a label, not a unique key)
 * @param attempt executions performed so far, 1-based (first attempt = 1)
 * @param maxRetries the task's effective retry budget
 * @param nextDelay delay before the next retry; null except in {@code onRetry}
 * @param attemptDuration wall-clock duration of the attempt that just finished; null in events not
 *     tied to a finished attempt
 * @param failure the attempt's failure; null in {@code onSuccess}; the reference is not copied —
 *     listeners must not mutate it
 */
public record TaskEvent(
    String taskName,
    int attempt,
    int maxRetries,
    Duration nextDelay,
    Duration attemptDuration,
    Throwable failure) {}
