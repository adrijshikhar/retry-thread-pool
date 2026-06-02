package io.github.adrijshikhar.retrypool;

import java.util.concurrent.atomic.LongAdder;

/** Mutable counter set behind {@link RetryExecutor#stats()}. Thread-safe via LongAdder. */
final class StatsRecorder {
  final LongAdder submitted = new LongAdder();
  final LongAdder succeeded = new LongAdder();
  final LongAdder exhausted = new LongAdder();
  final LongAdder aborted = new LongAdder();
  final LongAdder retriesScheduled = new LongAdder();
  final LongAdder timedOut = new LongAdder();
  final LongAdder rejected = new LongAdder();
  final LongAdder totalExecutionMillis = new LongAdder();

  RetryExecutorStats snapshot(int activeTasks, int queuedTasks) {
    return new RetryExecutorStats(
        submitted.sum(),
        succeeded.sum(),
        exhausted.sum(),
        aborted.sum(),
        retriesScheduled.sum(),
        timedOut.sum(),
        rejected.sum(),
        activeTasks,
        queuedTasks,
        totalExecutionMillis.sum());
  }
}
