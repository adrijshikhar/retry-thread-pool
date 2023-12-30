package io.nemesis.thread.retry;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * RetryThreadPoolConfig is a class that contains the configuration for the retry thread pool.
 *
 * @author Adrij Shikhar
 */
public class RetryThreadPoolConfig {
  private static final Logger logger = LoggerFactory.getLogger(RetryThreadPoolConfig.class);
  private long integrationId = 0;
  private int corePoolSize = 1;
  private int maximumPoolSize = 1;
  private long keepAliveTime = 0;
  private int maxRetryCount = 3;
  private TimeUnit unit = TimeUnit.SECONDS;
  private BlockingQueue<Runnable> workQueue = new LinkedBlockingQueue<>();
  private RetryThreadFactory threadFactory = new RetryThreadFactory();
  private RejectedExecutionHandler rejectedExecutionHandler =
      (r, e) -> logger.error("Task " + r.toString() + " rejected from " + e.toString());
  private long waitTimeForTaskExecutionInMillis = 1000;
  private long runTimeOutInMillis = 300000;

  public long getIntegrationId() {
    return integrationId;
  }

  public int getCorePoolSize() {
    return corePoolSize;
  }

  public int getMaximumPoolSize() {
    return maximumPoolSize;
  }

  public long getKeepAliveTime() {
    return keepAliveTime;
  }

  public int getMaxRetryCount() {
    return maxRetryCount;
  }

  public TimeUnit getUnit() {
    return unit;
  }

  public BlockingQueue<Runnable> getWorkQueue() {
    return workQueue;
  }

  public RetryThreadFactory getThreadFactory() {
    return threadFactory;
  }

  public RejectedExecutionHandler getRejectedExecutionHandler() {
    return rejectedExecutionHandler;
  }

  public long getWaitTimeForTaskExecutionInMillis() {
    return waitTimeForTaskExecutionInMillis;
  }

  public long getRunTimeOutInMillis() {
    return runTimeOutInMillis;
  }

  public static class RetryThreadPoolConfigBuilder {

    private long integrationId;

    private int corePoolSize;

    private int maximumPoolSize;

    private long keepAliveTime;

    private int maxRetryCount;

    private TimeUnit unit;

    private BlockingQueue<Runnable> workQueue;

    private RetryThreadFactory threadFactory;

    private RejectedExecutionHandler rejectedExecutionHandler;

    private long waitTimeForTaskExecutionInMillis;

    private long runTimeOutInMillis;

    RetryThreadPoolConfigBuilder() {}

    /**
     * @return {@code this}.
     */
    public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder integrationId(
        final long integrationId) {
      this.integrationId = integrationId;
      return this;
    }

    /**
     * @return {@code this}.
     */
    public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder corePoolSize(final int corePoolSize) {
      this.corePoolSize = corePoolSize;
      return this;
    }

    /**
     * @return {@code this}.
     */
    public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder maximumPoolSize(
        final int maximumPoolSize) {
      this.maximumPoolSize = maximumPoolSize;
      return this;
    }

    /**
     * @return {@code this}.
     */
    public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder keepAliveTime(
        final long keepAliveTime) {
      this.keepAliveTime = keepAliveTime;
      return this;
    }

    /**
     * @return {@code this}.
     */
    public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder maxRetryCount(
        final int maxRetryCount) {
      this.maxRetryCount = maxRetryCount;
      return this;
    }

    /**
     * @return {@code this}.
     */
    public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder unit(final TimeUnit unit) {
      this.unit = unit;
      return this;
    }

    /**
     * @return {@code this}.
     */
    public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder workQueue(
        final BlockingQueue<Runnable> workQueue) {
      this.workQueue = workQueue;
      return this;
    }

    /**
     * @return {@code this}.
     */
    public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder threadFactory(
        final RetryThreadFactory threadFactory) {
      this.threadFactory = threadFactory;
      return this;
    }

    /**
     * @return {@code this}.
     */
    public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder rejectedExecutionHandler(
        final RejectedExecutionHandler rejectedExecutionHandler) {
      this.rejectedExecutionHandler = rejectedExecutionHandler;
      return this;
    }

    /**
     * @return {@code this}.
     */
    public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder waitTimeForTaskExecutionInMillis(
        final long waitTimeForTaskExecutionInMillis) {
      this.waitTimeForTaskExecutionInMillis = waitTimeForTaskExecutionInMillis;
      return this;
    }

    /**
     * @return {@code this}.
     */
    public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder runTimeOutInMillis(
        final long runTimeOutInMillis) {
      this.runTimeOutInMillis = runTimeOutInMillis;
      return this;
    }

    public RetryThreadPoolConfig build() {
      return new RetryThreadPoolConfig(
          this.integrationId,
          this.corePoolSize,
          this.maximumPoolSize,
          this.keepAliveTime,
          this.maxRetryCount,
          this.unit,
          this.workQueue,
          this.threadFactory,
          this.rejectedExecutionHandler,
          this.waitTimeForTaskExecutionInMillis,
          this.runTimeOutInMillis);
    }

    @java.lang.Override
    public java.lang.String toString() {
      return "RetryThreadPoolConfig.RetryThreadPoolConfigBuilder(integrationId="
          + this.integrationId
          + ", corePoolSize="
          + this.corePoolSize
          + ", maximumPoolSize="
          + this.maximumPoolSize
          + ", keepAliveTime="
          + this.keepAliveTime
          + ", maxRetryCount="
          + this.maxRetryCount
          + ", unit="
          + this.unit
          + ", workQueue="
          + this.workQueue
          + ", threadFactory="
          + this.threadFactory
          + ", rejectedExecutionHandler="
          + this.rejectedExecutionHandler
          + ", waitTimeForTaskExecutionInMillis="
          + this.waitTimeForTaskExecutionInMillis
          + ", runTimeOutInMillis="
          + this.runTimeOutInMillis
          + ")";
    }
  }

  public static RetryThreadPoolConfig.RetryThreadPoolConfigBuilder builder() {
    return new RetryThreadPoolConfig.RetryThreadPoolConfigBuilder();
  }

  public RetryThreadPoolConfig.RetryThreadPoolConfigBuilder toBuilder() {
    return new RetryThreadPoolConfig.RetryThreadPoolConfigBuilder()
        .integrationId(this.integrationId)
        .corePoolSize(this.corePoolSize)
        .maximumPoolSize(this.maximumPoolSize)
        .keepAliveTime(this.keepAliveTime)
        .maxRetryCount(this.maxRetryCount)
        .unit(this.unit)
        .workQueue(this.workQueue)
        .threadFactory(this.threadFactory)
        .rejectedExecutionHandler(this.rejectedExecutionHandler)
        .waitTimeForTaskExecutionInMillis(this.waitTimeForTaskExecutionInMillis)
        .runTimeOutInMillis(this.runTimeOutInMillis);
  }

  public void setIntegrationId(final long integrationId) {
    this.integrationId = integrationId;
  }

  public void setCorePoolSize(final int corePoolSize) {
    this.corePoolSize = corePoolSize;
  }

  public void setMaximumPoolSize(final int maximumPoolSize) {
    this.maximumPoolSize = maximumPoolSize;
  }

  public void setKeepAliveTime(final long keepAliveTime) {
    this.keepAliveTime = keepAliveTime;
  }

  public void setMaxRetryCount(final int maxRetryCount) {
    this.maxRetryCount = maxRetryCount;
  }

  public void setUnit(final TimeUnit unit) {
    this.unit = unit;
  }

  public void setWorkQueue(final BlockingQueue<Runnable> workQueue) {
    this.workQueue = workQueue;
  }

  public void setThreadFactory(final RetryThreadFactory threadFactory) {
    this.threadFactory = threadFactory;
  }

  public void setRejectedExecutionHandler(final RejectedExecutionHandler rejectedExecutionHandler) {
    this.rejectedExecutionHandler = rejectedExecutionHandler;
  }

  public void setWaitTimeForTaskExecutionInMillis(final long waitTimeForTaskExecutionInMillis) {
    this.waitTimeForTaskExecutionInMillis = waitTimeForTaskExecutionInMillis;
  }

  public void setRunTimeOutInMillis(final long runTimeOutInMillis) {
    this.runTimeOutInMillis = runTimeOutInMillis;
  }

  @java.lang.Override
  public int hashCode() {
    final int PRIME = 59;
    int result = 1;
    final long $integrationId = this.getIntegrationId();
    result = result * PRIME + (int) ($integrationId >>> 32 ^ $integrationId);
    result = result * PRIME + this.getCorePoolSize();
    result = result * PRIME + this.getMaximumPoolSize();
    final long $keepAliveTime = this.getKeepAliveTime();
    result = result * PRIME + (int) ($keepAliveTime >>> 32 ^ $keepAliveTime);
    result = result * PRIME + this.getMaxRetryCount();
    final long $waitTimeForTaskExecutionInMillis = this.getWaitTimeForTaskExecutionInMillis();
    result =
        result * PRIME
            + (int) ($waitTimeForTaskExecutionInMillis >>> 32 ^ $waitTimeForTaskExecutionInMillis);
    final long $runTimeOutInMillis = this.getRunTimeOutInMillis();
    result = result * PRIME + (int) ($runTimeOutInMillis >>> 32 ^ $runTimeOutInMillis);
    final java.lang.Object $unit = this.getUnit();
    result = result * PRIME + ($unit == null ? 43 : $unit.hashCode());
    final java.lang.Object $workQueue = this.getWorkQueue();
    result = result * PRIME + ($workQueue == null ? 43 : $workQueue.hashCode());
    final java.lang.Object $threadFactory = this.getThreadFactory();
    result = result * PRIME + ($threadFactory == null ? 43 : $threadFactory.hashCode());
    final java.lang.Object $rejectedExecutionHandler = this.getRejectedExecutionHandler();
    result =
        result * PRIME
            + ($rejectedExecutionHandler == null ? 43 : $rejectedExecutionHandler.hashCode());
    return result;
  }

  @java.lang.Override
  public java.lang.String toString() {
    return "RetryThreadPoolConfig(integrationId="
        + this.getIntegrationId()
        + ", corePoolSize="
        + this.getCorePoolSize()
        + ", maximumPoolSize="
        + this.getMaximumPoolSize()
        + ", keepAliveTime="
        + this.getKeepAliveTime()
        + ", maxRetryCount="
        + this.getMaxRetryCount()
        + ", unit="
        + this.getUnit()
        + ", workQueue="
        + this.getWorkQueue()
        + ", threadFactory="
        + this.getThreadFactory()
        + ", rejectedExecutionHandler="
        + this.getRejectedExecutionHandler()
        + ", waitTimeForTaskExecutionInMillis="
        + this.getWaitTimeForTaskExecutionInMillis()
        + ", runTimeOutInMillis="
        + this.getRunTimeOutInMillis()
        + ")";
  }

  public RetryThreadPoolConfig(
      final long integrationId,
      final int corePoolSize,
      final int maximumPoolSize,
      final long keepAliveTime,
      final int maxRetryCount,
      final TimeUnit unit,
      final BlockingQueue<Runnable> workQueue,
      final RetryThreadFactory threadFactory,
      final RejectedExecutionHandler rejectedExecutionHandler,
      final long waitTimeForTaskExecutionInMillis,
      final long runTimeOutInMillis) {
    this.integrationId = integrationId;
    this.corePoolSize = corePoolSize;
    this.maximumPoolSize = maximumPoolSize;
    this.keepAliveTime = keepAliveTime;
    this.maxRetryCount = maxRetryCount;
    this.unit = unit;
    this.workQueue = workQueue;
    this.threadFactory = threadFactory;
    this.rejectedExecutionHandler = rejectedExecutionHandler;
    this.waitTimeForTaskExecutionInMillis = waitTimeForTaskExecutionInMillis;
    this.runTimeOutInMillis = runTimeOutInMillis;
  }

  public RetryThreadPoolConfig() {}
}
