package io.github.adrijshikhar.retrypool;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class BackoffTest {

  @Test
  void noneIsAlwaysZero() {
    Backoff b = Backoff.none();
    assertEquals(Duration.ZERO, b.delayFor(1));
    assertEquals(Duration.ZERO, b.delayFor(100));
  }

  @Test
  void fixedReturnsSameDelay() {
    Backoff b = Backoff.fixed(Duration.ofMillis(250));
    assertEquals(Duration.ofMillis(250), b.delayFor(1));
    assertEquals(Duration.ofMillis(250), b.delayFor(7));
  }

  @Test
  void exponentialDoublesAndCaps() {
    Backoff b = Backoff.exponential(Duration.ofMillis(100), Duration.ofSeconds(5));
    assertEquals(Duration.ofMillis(100), b.delayFor(1));
    assertEquals(Duration.ofMillis(200), b.delayFor(2));
    assertEquals(Duration.ofMillis(400), b.delayFor(3));
    assertEquals(Duration.ofSeconds(5), b.delayFor(10)); // capped
  }

  @Test
  void exponentialDoesNotOverflowAtHighAttempts() {
    Backoff b = Backoff.exponential(Duration.ofMillis(100), Duration.ofSeconds(30));
    assertEquals(Duration.ofSeconds(30), b.delayFor(64));
    assertEquals(Duration.ofSeconds(30), b.delayFor(1000));
  }

  @Test
  void jitterStaysWithinZeroAndExponentialDelay() {
    Backoff b = Backoff.exponentialWithJitter(Duration.ofMillis(100), Duration.ofSeconds(5));
    for (int i = 0; i < 100; i++) {
      Duration d = b.delayFor(3); // un-jittered would be 400ms
      assertTrue(d.compareTo(Duration.ZERO) >= 0, "negative jitter delay");
      assertTrue(d.compareTo(Duration.ofMillis(400)) <= 0, "jitter above exponential delay");
    }
  }

  @Test
  void validationRejectsBadInputs() {
    assertThrows(NullPointerException.class, () -> Backoff.fixed(null));
    assertThrows(IllegalArgumentException.class, () -> Backoff.fixed(Duration.ofMillis(-1)));
    assertThrows(
        IllegalArgumentException.class,
        () -> Backoff.exponential(Duration.ZERO, Duration.ofSeconds(1)));
    assertThrows(
        IllegalArgumentException.class,
        () -> Backoff.exponential(Duration.ofSeconds(2), Duration.ofSeconds(1)));
  }

  @Test
  void subMillisecondInitialIsRejected() {
    assertThrows(
        IllegalArgumentException.class,
        () -> Backoff.exponential(Duration.ofNanos(500), Duration.ofSeconds(1)));
  }

  @Test
  void exponentialRejectsAttemptBelowOne() {
    Backoff b = Backoff.exponential(Duration.ofMillis(100), Duration.ofSeconds(5));
    assertThrows(IllegalArgumentException.class, () -> b.delayFor(0));
    assertThrows(IllegalArgumentException.class, () -> b.delayFor(-1));
  }
}
