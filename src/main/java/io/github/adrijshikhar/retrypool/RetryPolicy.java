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

  /** 3 retries, exponential backoff 100ms doubling to a 5s cap, retry any Exception, no timeout. */
  public static RetryPolicy ofDefaults() {
    return builder().build();
  }

  public static Builder builder() {
    return new Builder();
  }

  /** Maximum number of retries after the initial attempt. */
  public int maxRetries() {
    return maxRetries;
  }

  /** Backoff strategy used to compute the delay before each retry. */
  public Backoff backoff() {
    return backoff;
  }

  /** Per-attempt timeout; empty means attempts may run indefinitely. */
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

    public Builder maxRetries(int maxRetries) {
      this.maxRetries = maxRetries;
      return this;
    }

    public Builder backoff(Backoff backoff) {
      this.backoff = backoff;
      return this;
    }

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
     */
    @SafeVarargs
    public final Builder abortOn(Class<? extends Throwable>... types) {
      for (Class<? extends Throwable> t : types) {
        abortOn.add(Objects.requireNonNull(t, "abortOn type"));
      }
      return this;
    }

    public Builder attemptTimeout(Duration attemptTimeout) {
      this.attemptTimeout = attemptTimeout;
      return this;
    }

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
