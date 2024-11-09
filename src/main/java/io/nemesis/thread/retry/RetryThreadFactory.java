package io.nemesis.thread.retry;

import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * RetryThreadFactory is a class that creates a thread factory for the retry thread pool.
 *
 * @author Adrij Shikhar
 */
public class RetryThreadFactory implements ThreadFactory {

  private static final Logger logger = LoggerFactory.getLogger(RetryThreadFactory.class);
  private static final String DEFAULT_NAME_FORMAT = "retry-thread-%s-%%d";
  private final String uniqueIdentifier;
  private final String nameFormat;
  private Thread.UncaughtExceptionHandler uncaughtExceptionHandler =
      (t, e) -> logger.error("Thread " + t.getName() + " failed with exception", e);

  private final ThreadFactory backingThreadFactory = Executors.defaultThreadFactory();

  final AtomicLong count;

  public RetryThreadFactory() {
    this(DEFAULT_NAME_FORMAT, UUID.randomUUID().toString());
  }

  public RetryThreadFactory(String defaultNameFormat, String uniqueIdentifier) {
    this.uniqueIdentifier = uniqueIdentifier;
    this.nameFormat = String.format(defaultNameFormat, uniqueIdentifier);
    this.count = new AtomicLong(0);
  }

  @Override
  public Thread newThread(Runnable r) {
    Thread thread = backingThreadFactory.newThread(r);
    thread.setName(String.format(nameFormat, count.getAndIncrement()));
    thread.setUncaughtExceptionHandler(uncaughtExceptionHandler);
    return thread;
  }
}
