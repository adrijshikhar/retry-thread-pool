package io.github.adrijshikhar.retrypool;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable retry policy: how many retries, with what backoff, for which exceptions, and an
 * optional per-attempt timeout.
 *
 * <p>Failure classification precedence: {@link Error} and {@link InterruptedException} always
 * abort; then {@code abortOn} matches abort; then {@code retryOn} matches retry (when {@code
 * retryOn} is unset, any {@link Exception} is retryable); anything else aborts.
 *
 * <p>Direct {@link Throwable} subclasses that are neither {@link Error} nor {@link Exception} abort
 * by default.
 */
public final class RetryPolicy {

  /** Outcome of classifying an attempt failure. */
  enum FailureDecision {
    RETRY,
    ABORT
  }

  private final int maxRetries;
  private final Backoff backoff;
  private final Set<Class<? extends Throwable>> retryOn;
  private final Set<Class<? extends Throwable>> abortOn;
  private final Duration attemptTimeout;

  private RetryPolicy(Builder b) {
    this.maxRetries = b.maxRetries;
    this.backoff = b.backoff;
    this.retryOn = Set.copyOf(b.retryOn);
    this.abortOn = Set.copyOf(b.abortOn);
    this.attemptTimeout = b.attemptTimeout;
  }

  /**
   * 3 retries, exponential backoff 100ms doubling to a 5s cap, retry any Exception, no timeout.
   *
   * @return the default policy
   */
  public static RetryPolicy ofDefaults() {
    return builder().build();
  }

  /**
   * Creates a new policy builder.
   *
   * @return a fresh builder seeded with the default values
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * Maximum number of retries after the initial attempt.
   *
   * @return the retry budget
   */
  public int maxRetries() {
    return maxRetries;
  }

  /**
   * Backoff strategy used to compute the delay before each retry.
   *
   * @return the backoff strategy
   */
  public Backoff backoff() {
    return backoff;
  }

  /**
   * Per-attempt timeout; empty means attempts may run indefinitely.
   *
   * @return the per-attempt timeout, or empty if unbounded
   */
  public Optional<Duration> attemptTimeout() {
    return Optional.ofNullable(attemptTimeout);
  }

  FailureDecision decide(Throwable failure) {
    if (failure instanceof Error || failure instanceof InterruptedException) {
      return FailureDecision.ABORT;
    }
    if (matches(abortOn, failure)) {
      return FailureDecision.ABORT;
    }
    boolean retryable =
        retryOn.isEmpty() ? failure instanceof Exception : matches(retryOn, failure);
    return retryable ? FailureDecision.RETRY : FailureDecision.ABORT;
  }

  private static boolean matches(Set<Class<? extends Throwable>> types, Throwable failure) {
    return types.stream().anyMatch(t -> t.isInstance(failure));
  }

  /** Builder for {@link RetryPolicy}. Validates on {@link #build()}. */
  public static final class Builder {
    private int maxRetries = 3;
    private Backoff backoff = Backoff.exponential(Duration.ofMillis(100), Duration.ofSeconds(5));
    private final Set<Class<? extends Throwable>> retryOn = new LinkedHashSet<>();
    private final Set<Class<? extends Throwable>> abortOn = new LinkedHashSet<>();
    private Duration attemptTimeout;

    private Builder() {}

    /**
     * Maximum number of retries after the initial attempt.
     *
     * @param maxRetries the retry budget; must be {@code >= 0}
     * @return this builder
     */
    public Builder maxRetries(int maxRetries) {
      this.maxRetries = maxRetries;
      return this;
    }

    /**
     * Backoff strategy used to compute the delay before each retry.
     *
     * @param backoff the backoff strategy
     * @return this builder
     */
    public Builder backoff(Backoff backoff) {
      this.backoff = backoff;
      return this;
    }

    /**
     * Types that are retryable. When unset, any {@link Exception} is retryable; {@code abortOn}
     * still wins over {@code retryOn}.
     *
     * @param types the retryable throwable types (matched by {@code isInstance})
     * @return this builder
     */
    @SafeVarargs
    public final Builder retryOn(Class<? extends Throwable>... types) {
      for (Class<? extends Throwable> t : types) {
        retryOn.add(Objects.requireNonNull(t, "retryOn type"));
      }
      return this;
    }

    /**
     * Types that abort the retry loop. {@link Error} and {@link InterruptedException} always abort
     * regardless of this set, and {@code abortOn} wins over {@code retryOn}.
     *
     * @param types the throwable types that abort retries (matched by {@code isInstance})
     * @return this builder
     */
    @SafeVarargs
    public final Builder abortOn(Class<? extends Throwable>... types) {
      for (Class<? extends Throwable> t : types) {
        abortOn.add(Objects.requireNonNull(t, "abortOn type"));
      }
      return this;
    }

    /**
     * Per-attempt timeout. A null or unset value means attempts may run indefinitely.
     *
     * @param attemptTimeout the per-attempt timeout; must be {@code > 0} when set
     * @return this builder
     */
    public Builder attemptTimeout(Duration attemptTimeout) {
      this.attemptTimeout = attemptTimeout;
      return this;
    }

    /**
     * Validates and builds the policy.
     *
     * @return a new immutable {@link RetryPolicy}
     * @throws IllegalArgumentException if {@code maxRetries < 0}, {@code attemptTimeout <= 0}, or a
     *     type appears in both {@code retryOn} and {@code abortOn}
     */
    public RetryPolicy build() {
      Objects.requireNonNull(backoff, "backoff");
      if (maxRetries < 0) {
        throw new IllegalArgumentException("maxRetries must be >= 0, was " + maxRetries);
      }
      if (attemptTimeout != null && (attemptTimeout.isNegative() || attemptTimeout.isZero())) {
        throw new IllegalArgumentException("attemptTimeout must be > 0, was " + attemptTimeout);
      }
      Set<Class<? extends Throwable>> overlap = new LinkedHashSet<>(retryOn);
      overlap.retainAll(abortOn);
      if (!overlap.isEmpty()) {
        throw new IllegalArgumentException("types present in both retryOn and abortOn: " + overlap);
      }
      return new RetryPolicy(this);
    }
  }
}
