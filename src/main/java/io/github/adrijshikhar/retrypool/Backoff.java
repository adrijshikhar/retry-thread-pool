package io.github.adrijshikhar.retrypool;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Strategy producing the delay before a given retry.
 *
 * <p>{@code attempt} is 1-based: {@code delayFor(1)} is the delay before the first retry.
 */
@FunctionalInterface
public interface Backoff {

  /** Delay before retry number {@code attempt} (1-based). */
  Duration delayFor(int attempt);

  /** No delay between retries. */
  static Backoff none() {
    return attempt -> Duration.ZERO;
  }

  /** Same delay before every retry. */
  static Backoff fixed(Duration delay) {
    Objects.requireNonNull(delay, "delay");
    if (delay.isNegative()) {
      throw new IllegalArgumentException("delay must be >= 0, was " + delay);
    }
    return attempt -> delay;
  }

  /** Delay doubles each retry, starting at {@code initial}, capped at {@code max}. */
  static Backoff exponential(Duration initial, Duration max) {
    validateExponential(initial, max);
    return attempt -> exponentialDelay(initial, max, attempt);
  }

  /**
   * Exponential backoff with full jitter: a uniformly random delay in {@code [0, exponential
   * delay]}. Spreads out retry storms from many tasks failing at once.
   */
  static Backoff exponentialWithJitter(Duration initial, Duration max) {
    validateExponential(initial, max);
    return attempt -> {
      long capped = exponentialDelay(initial, max, attempt).toMillis();
      return Duration.ofMillis(ThreadLocalRandom.current().nextLong(capped + 1));
    };
  }

  private static void validateExponential(Duration initial, Duration max) {
    Objects.requireNonNull(initial, "initial");
    Objects.requireNonNull(max, "max");
    if (initial.isNegative() || initial.isZero()) {
      throw new IllegalArgumentException("initial must be > 0, was " + initial);
    }
    if (max.compareTo(initial) < 0) {
      throw new IllegalArgumentException("max (" + max + ") must be >= initial (" + initial + ")");
    }
  }

  private static Duration exponentialDelay(Duration initial, Duration max, int attempt) {
    int shift = Math.min(attempt - 1, 62);
    long delayMillis;
    try {
      delayMillis = Math.multiplyExact(initial.toMillis(), 1L << shift);
    } catch (ArithmeticException overflow) {
      delayMillis = Long.MAX_VALUE;
    }
    return Duration.ofMillis(Math.min(delayMillis, max.toMillis()));
  }
}
