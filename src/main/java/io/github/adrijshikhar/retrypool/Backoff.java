package io.github.adrijshikhar.retrypool;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Strategy producing the delay before a given retry.
 *
 * <p>{@code attempt} is 1-based: {@code delayFor(1)} is the delay before the first retry.
 * Implementations may reject {@code attempt < 1} with an {@link IllegalArgumentException}.
 */
@FunctionalInterface
public interface Backoff {

  /**
   * Delay before retry number {@code attempt} (1-based).
   *
   * @param attempt the 1-based retry number ({@code 1} is the delay before the first retry)
   * @return the delay to wait before this retry
   * @throws IllegalArgumentException if {@code attempt < 1}
   */
  Duration delayFor(int attempt);

  /**
   * No delay between retries.
   *
   * @return a backoff that always returns {@link Duration#ZERO}
   */
  static Backoff none() {
    return attempt -> Duration.ZERO;
  }

  /**
   * Same delay before every retry.
   *
   * @param delay the fixed delay to wait before each retry; must be non-negative
   * @return a backoff that always returns {@code delay}
   */
  static Backoff fixed(Duration delay) {
    Objects.requireNonNull(delay, "delay");
    if (delay.isNegative()) {
      throw new IllegalArgumentException("delay must be >= 0, was " + delay);
    }
    return attempt -> delay;
  }

  /**
   * Delay doubles each retry, starting at {@code initial}, capped at {@code max}.
   *
   * @param initial the delay before the first retry; must be at least 1ms
   * @param max the upper bound the delay is capped at; must be {@code >= initial}
   * @return an exponential backoff bounded by {@code max}
   */
  static Backoff exponential(Duration initial, Duration max) {
    validateExponential(initial, max);
    return attempt -> exponentialDelay(initial, max, attempt);
  }

  /**
   * Exponential backoff with full jitter: a uniformly random delay in {@code [0, exponential
   * delay]}. Spreads out retry storms from many tasks failing at once.
   *
   * @param initial the base delay the exponential ceiling starts from; must be at least 1ms
   * @param max the upper bound the exponential ceiling is capped at; must be {@code >= initial}
   * @return an exponential backoff that returns a uniformly random delay up to the capped
   *     exponential delay
   */
  static Backoff exponentialWithJitter(Duration initial, Duration max) {
    validateExponential(initial, max);
    return attempt -> {
      long capped = exponentialDelay(initial, max, attempt).toMillis();
      long bound = capped == Long.MAX_VALUE ? Long.MAX_VALUE : capped + 1;
      return Duration.ofMillis(ThreadLocalRandom.current().nextLong(bound));
    };
  }

  private static void validateExponential(Duration initial, Duration max) {
    Objects.requireNonNull(initial, "initial");
    Objects.requireNonNull(max, "max");
    if (initial.toMillis() <= 0) {
      throw new IllegalArgumentException("initial must be >= 1ms, was " + initial);
    }
    if (max.compareTo(initial) < 0) {
      throw new IllegalArgumentException("max (" + max + ") must be >= initial (" + initial + ")");
    }
  }

  private static Duration exponentialDelay(Duration initial, Duration max, int attempt) {
    if (attempt < 1) {
      throw new IllegalArgumentException("attempt must be >= 1, was " + attempt);
    }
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
