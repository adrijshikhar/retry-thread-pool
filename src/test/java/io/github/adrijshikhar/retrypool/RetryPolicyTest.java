package io.github.adrijshikhar.retrypool;

import static io.github.adrijshikhar.retrypool.RetryPolicy.FailureDecision.ABORT;
import static io.github.adrijshikhar.retrypool.RetryPolicy.FailureDecision.RETRY;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class RetryPolicyTest {

  @Test
  void defaultsAreThreeRetriesExponentialBackoffNoTimeout() {
    RetryPolicy p = RetryPolicy.ofDefaults();
    assertEquals(3, p.maxRetries());
    assertTrue(p.attemptTimeout().isEmpty());
    assertEquals(Duration.ofMillis(100), p.backoff().delayFor(1));
    assertEquals(Duration.ofSeconds(5), p.backoff().delayFor(20));
  }

  @Test
  void defaultPolicyRetriesAnyExceptionButNeverErrorOrInterrupt() {
    RetryPolicy p = RetryPolicy.ofDefaults();
    assertEquals(RETRY, p.decide(new IOException()));
    assertEquals(RETRY, p.decide(new RuntimeException()));
    assertEquals(RETRY, p.decide(new TaskTimeoutException("t")));
    assertEquals(ABORT, p.decide(new OutOfMemoryError()));
    assertEquals(ABORT, p.decide(new InterruptedException()));
  }

  @Test
  void retryOnLimitsRetryableTypes() {
    RetryPolicy p = RetryPolicy.builder().retryOn(IOException.class).build();
    assertEquals(RETRY, p.decide(new IOException()));
    assertEquals(RETRY, p.decide(new java.io.FileNotFoundException())); // subclass
    assertEquals(ABORT, p.decide(new IllegalStateException()));
  }

  @Test
  void abortOnWinsOverRetryOn() {
    RetryPolicy p =
        RetryPolicy.builder()
            .retryOn(Exception.class)
            .abortOn(IllegalArgumentException.class)
            .build();
    assertEquals(ABORT, p.decide(new IllegalArgumentException()));
    assertEquals(RETRY, p.decide(new IllegalStateException()));
  }

  @Test
  void builderValidatesInputs() {
    assertThrows(
        IllegalArgumentException.class, () -> RetryPolicy.builder().maxRetries(-1).build());
    assertThrows(NullPointerException.class, () -> RetryPolicy.builder().backoff(null).build());
    assertThrows(
        IllegalArgumentException.class,
        () -> RetryPolicy.builder().attemptTimeout(Duration.ZERO).build());
  }

  @Test
  void abortOnMatchesSubclasses() {
    RetryPolicy p = RetryPolicy.builder().abortOn(java.io.IOException.class).build();
    assertEquals(ABORT, p.decide(new java.io.FileNotFoundException()));
  }

  @Test
  void abortOnSuperclassWinsOverRetryOnSubclass() {
    RetryPolicy p =
        RetryPolicy.builder()
            .retryOn(java.io.FileNotFoundException.class)
            .abortOn(java.io.IOException.class)
            .build();
    assertEquals(ABORT, p.decide(new java.io.FileNotFoundException()));
  }

  @Test
  void directThrowableSubclassAbortsByDefault() {
    class CustomThrowable extends Throwable {}
    assertEquals(ABORT, RetryPolicy.ofDefaults().decide(new CustomThrowable()));
  }

  @Test
  void sameClassInRetryOnAndAbortOnIsRejected() {
    var b =
        RetryPolicy.builder().retryOn(java.io.IOException.class).abortOn(java.io.IOException.class);
    assertThrows(IllegalArgumentException.class, b::build);
  }
}
