package io.nemesis.thread.retry;

/**
 * RetryThreadPoolMetricsManager is a class that manages the metrics for the retry thread pool
 *
 * @author Adrij Shikhar
 */
public class RetryThreadPoolMetricsManager {
  private long timerStartTs;

  RetryThreadPoolMetricsManager() {}

  /** Starts the timer for the metrics */
  public void startTimer() {
    this.timerStartTs = System.currentTimeMillis();
  }

  /**
   * Stops the timer for the metrics and returns the time elapsed
   *
   * @return time elapsed
   */
  public long stopTimer() {
    long r = System.currentTimeMillis() - this.timerStartTs;
    this.timerStartTs = 0;
    return r;
  }

  public long getTimerStartTs() {
    return timerStartTs;
  }
}
