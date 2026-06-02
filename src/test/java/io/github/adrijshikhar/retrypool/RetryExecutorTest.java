package io.github.adrijshikhar.retrypool;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RetryExecutorTest {

  private DirectExecutorService work;
  private ManualScheduler scheduler;

  @BeforeEach
  void setUp() {
    work = new DirectExecutorService();
    scheduler = new ManualScheduler();
  }

  private RetryExecutor executor(RetryPolicy policy) {
    return new RetryExecutor(work, scheduler, policy, new RetryListener() {}, false);
  }

  private static RetryPolicy retries(int n) {
    return RetryPolicy.builder()
        .maxRetries(n)
        .backoff(Backoff.fixed(Duration.ofMillis(50)))
        .build();
  }

  @Test
  void successOnFirstAttemptCompletesFuture() throws Exception {
    var ex = executor(retries(3));
    CompletableFuture<String> f = ex.submit("t", () -> "ok");
    assertEquals("ok", f.get());
    assertEquals(0, scheduler.pendingCount());
  }

  @Test
  void failureSchedulesRetryWithBackoffDelayThenSucceeds() throws Exception {
    var ex = executor(retries(3));
    AtomicInteger calls = new AtomicInteger();
    CompletableFuture<String> f =
        ex.submit(
            "t",
            () -> {
              if (calls.incrementAndGet() < 3) throw new RuntimeException("flaky");
              return "ok";
            });

    assertFalse(f.isDone());
    assertEquals(Duration.ofMillis(50), scheduler.lastDelay);
    scheduler.runNext(); // retry 1 — fails again
    assertFalse(f.isDone());
    scheduler.runNext(); // retry 2 — succeeds
    assertEquals("ok", f.get());
    assertEquals(3, calls.get());
  }

  @Test
  void exhaustionFailsWithRetryExhaustedException() {
    var ex = executor(retries(2));
    var boom = new RuntimeException("always");
    CompletableFuture<String> f =
        ex.submit(
            "t",
            () -> {
              throw boom;
            });

    scheduler.runNext(); // retry 1
    scheduler.runNext(); // retry 2 — budget used up
    var thrown = assertThrows(ExecutionException.class, f::get);
    var cause = assertInstanceOf(RetryExhaustedException.class, thrown.getCause());
    assertEquals("t", cause.taskName());
    assertEquals(3, cause.attempts()); // 1 initial + 2 retries
    assertSame(boom, cause.getCause());
  }

  @Test
  void nonRetryableFailureAbortsImmediatelyWithOriginalException() {
    RetryPolicy p =
        RetryPolicy.builder()
            .maxRetries(5)
            .backoff(Backoff.none())
            .abortOn(IllegalArgumentException.class)
            .build();
    var ex = executor(p);
    var boom = new IllegalArgumentException("bad input");
    CompletableFuture<String> f =
        ex.submit(
            "t",
            () -> {
              throw boom;
            });

    assertEquals(0, scheduler.pendingCount()); // no retry scheduled
    var thrown = assertThrows(ExecutionException.class, f::get);
    assertSame(boom, thrown.getCause());
  }

  @Test
  void zeroMaxRetriesExhaustsAfterFirstFailure() {
    var ex = executor(retries(0));
    CompletableFuture<String> f =
        ex.submit(
            "t",
            () -> {
              throw new RuntimeException("once");
            });
    var thrown = assertThrows(ExecutionException.class, f::get);
    var cause = assertInstanceOf(RetryExhaustedException.class, thrown.getCause());
    assertEquals(1, cause.attempts());
  }

  @Test
  void perTaskPolicyOverridesDefault() throws Exception {
    var ex = executor(retries(0)); // pool default: no retries
    AtomicInteger calls = new AtomicInteger();
    CompletableFuture<String> f =
        ex.submit(
            "t",
            () -> {
              if (calls.incrementAndGet() < 2) throw new RuntimeException("flaky");
              return "ok";
            },
            retries(3)); // per-task override allows retries
    scheduler.runNext();
    assertEquals("ok", f.get());
  }

  @Test
  void submitValidatesArguments() {
    var ex = executor(retries(1));
    assertThrows(NullPointerException.class, () -> ex.submit(null, () -> "x"));
    assertThrows(NullPointerException.class, () -> ex.submit("t", null));
    assertThrows(NullPointerException.class, () -> ex.submit("t", () -> "x", null));
  }
}
