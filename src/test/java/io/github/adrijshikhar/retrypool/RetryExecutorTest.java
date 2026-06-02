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

  // --- listener + stats ---

  static final class RecordingListener implements RetryListener {
    final java.util.List<String> events = new java.util.ArrayList<>();

    @Override
    public void onRetry(TaskEvent e) {
      events.add("retry:" + e.taskName() + ":attempt=" + e.attempt() + ":delay=" + e.nextDelay());
    }

    @Override
    public void onSuccess(TaskEvent e) {
      events.add("success:" + e.taskName() + ":attempt=" + e.attempt());
    }

    @Override
    public void onExhausted(TaskEvent e) {
      events.add("exhausted:" + e.taskName() + ":attempt=" + e.attempt());
    }

    @Override
    public void onAbort(TaskEvent e) {
      events.add("abort:" + e.taskName());
    }
  }

  @Test
  void listenerSeesRetryThenSuccess() throws Exception {
    var listener = new RecordingListener();
    var ex = new RetryExecutor(work, scheduler, retries(3), listener, false);
    AtomicInteger calls = new AtomicInteger();
    var f =
        ex.submit(
            "t",
            () -> {
              if (calls.incrementAndGet() < 2) throw new RuntimeException("flaky");
              return "ok";
            });
    scheduler.runNext();
    f.get();
    assertEquals(
        java.util.List.of("retry:t:attempt=1:delay=PT0.05S", "success:t:attempt=2"),
        listener.events);
  }

  @Test
  void listenerSeesExhaustedAndAbort() {
    var listener = new RecordingListener();
    var ex = new RetryExecutor(work, scheduler, retries(1), listener, false);
    ex.submit(
        "dies",
        () -> {
          throw new RuntimeException("always");
        });
    scheduler.runNext();
    var abortPolicy =
        RetryPolicy.builder().maxRetries(3).abortOn(IllegalStateException.class).build();
    ex.submit(
        "aborts",
        () -> {
          throw new IllegalStateException("no");
        },
        abortPolicy);
    assertEquals(
        java.util.List.of(
            "retry:dies:attempt=1:delay=PT0.05S", "exhausted:dies:attempt=2", "abort:aborts"),
        listener.events);
  }

  @Test
  void throwingListenerDoesNotBreakTask() throws Exception {
    RetryListener bad =
        new RetryListener() {
          @Override
          public void onSuccess(TaskEvent e) {
            throw new RuntimeException("listener bug");
          }
        };
    var ex = new RetryExecutor(work, scheduler, retries(1), bad, false);
    assertEquals("ok", ex.submit("t", () -> "ok").get());
  }

  @Test
  void statsCountTerminalOutcomes() throws Exception {
    var ex = executor(retries(1));
    ex.submit("ok", () -> "fine").get();
    // DirectExecutorService runs inline — futures are settled when runNext() returns; no get()
    // needed
    ex.submit(
        "dies",
        () -> {
          throw new RuntimeException("x");
        });
    scheduler.runNext(); // retry 1 → exhausted
    var abortPolicy = RetryPolicy.builder().abortOn(IllegalStateException.class).build();
    ex.submit(
        "aborts",
        () -> {
          throw new IllegalStateException();
        },
        abortPolicy);

    RetryExecutorStats s = ex.stats();
    assertEquals(3, s.submitted());
    assertEquals(1, s.succeeded());
    assertEquals(1, s.exhausted());
    assertEquals(1, s.aborted());
    assertEquals(1, s.retriesScheduled());
    assertEquals(0, s.activeTasks());
    assertEquals(-1, s.queuedTasks()); // DirectExecutorService is not a ThreadPoolExecutor
  }

  // --- rejection + lifecycle ---

  @Test
  void workPoolRejectionFailsFutureAndCounts() {
    var ex = executor(retries(3));
    work.rejectNext = true;
    var f = ex.submit("t", () -> "never");
    var thrown = assertThrows(ExecutionException.class, f::get);
    assertInstanceOf(java.util.concurrent.RejectedExecutionException.class, thrown.getCause());
    assertEquals(1, ex.stats().rejected());
    assertEquals(1, ex.stats().submitted());
  }

  @Test
  void submitAfterShutdownIsRejected() {
    var ex = executor(retries(1));
    ex.shutdown();
    assertThrows(
        java.util.concurrent.RejectedExecutionException.class, () -> ex.submit("t", () -> "x"));
  }

  @Test
  void shutdownLetsScheduledRetryFinish() throws Exception {
    var ex = executor(retries(2));
    AtomicInteger calls = new AtomicInteger();
    var f =
        ex.submit(
            "t",
            () -> {
              if (calls.incrementAndGet() < 2) throw new RuntimeException("flaky");
              return "ok";
            });
    ex.shutdown(); // retry already scheduled — must still run
    scheduler.runNext();
    assertEquals("ok", f.get());
  }

  @Test
  void closeShutsDownOwnedResources() {
    var ownedWork = new DirectExecutorService();
    var ownedScheduler = new ManualScheduler();
    var ex = new RetryExecutor(ownedWork, ownedScheduler, retries(1), new RetryListener() {}, true);
    ex.close();
    assertTrue(ownedWork.isShutdown());
    assertTrue(ownedScheduler.isShutdown());
  }

  @Test
  void closeDoesNotShutDownUserSuppliedExecutor() {
    var ex = executor(retries(1)); // ownsWorkExecutor=false
    ex.close();
    assertFalse(work.isShutdown());
    assertTrue(scheduler.isShutdown()); // scheduler always owned
  }

  // --- cancellation ---

  @Test
  void cancelBeforeScheduledRetryPreventsFurtherAttempts() {
    var ex = executor(retries(3));
    AtomicInteger calls = new AtomicInteger();
    var f =
        ex.submit(
            "t",
            () -> {
              calls.incrementAndGet();
              throw new RuntimeException("flaky");
            });
    assertEquals(1, calls.get());
    assertTrue(f.cancel(true));
    scheduler.runNext(); // fire the scheduled retry — must be a no-op
    assertEquals(1, calls.get());
    assertTrue(f.isCancelled());
  }

  @Test
  void cancelledTaskFiresNoExhaustedEvent() {
    var listener = new RecordingListener();
    var ex = new RetryExecutor(work, scheduler, retries(1), listener, false);
    var f =
        ex.submit(
            "t",
            () -> {
              throw new RuntimeException("flaky");
            });
    f.cancel(true);
    scheduler.runNext();
    assertEquals(java.util.List.of("retry:t:attempt=1:delay=PT0.05S"), listener.events);
    assertTrue(f.isCancelled());
  }

  // --- per-attempt timeout ---

  @Test
  void watchdogIsScheduledWithAttemptTimeoutAndCancelledOnSuccess() {
    RetryPolicy p =
        RetryPolicy.builder()
            .maxRetries(1)
            .backoff(Backoff.none())
            .attemptTimeout(Duration.ofSeconds(2))
            .build();
    var ex = executor(p);
    ex.submit("t", () -> "ok");
    // Attempt ran inline and succeeded; watchdog was scheduled then cancelled.
    assertEquals(1, scheduler.pendingCount());
    assertEquals(Duration.ofSeconds(2), scheduler.lastDelay);
    assertTrue(scheduler.queue.peekFirst().future().isCancelled());
  }

  @Test
  void firedWatchdogRecordsTimeoutAndSchedulesRetry() throws Exception {
    RetryPolicy p =
        RetryPolicy.builder()
            .maxRetries(1)
            .backoff(Backoff.fixed(Duration.ofMillis(10)))
            .attemptTimeout(Duration.ofSeconds(2))
            .build();
    var ex = executor(p);
    AtomicInteger calls = new AtomicInteger();
    work.swallowNext = true; // first attempt hangs
    var f =
        ex.submit(
            "t",
            () -> {
              calls.incrementAndGet();
              return "ok";
            });

    assertEquals(1, scheduler.pendingCount()); // watchdog pending
    scheduler.runNext(); // fire watchdog → timeout → retry scheduled
    assertEquals(1, ex.stats().timedOut());
    assertEquals(1, scheduler.pendingCount()); // the retry
    assertEquals(Duration.ofMillis(10), scheduler.lastDelay);
    scheduler.runNext(); // run retry — succeeds inline
    assertEquals("ok", f.get());
    assertEquals(1, calls.get());
  }

  @Test
  void timeoutExhaustsAfterMaxRetries() {
    RetryPolicy p =
        RetryPolicy.builder()
            .maxRetries(0)
            .backoff(Backoff.none())
            .attemptTimeout(Duration.ofSeconds(1))
            .build();
    var ex = executor(p);
    work.swallowNext = true;
    var f = ex.submit("t", () -> "never");
    scheduler.runNext(); // watchdog → timeout, no budget → exhausted
    var thrown = assertThrows(ExecutionException.class, f::get);
    var cause = assertInstanceOf(RetryExhaustedException.class, thrown.getCause());
    assertInstanceOf(TaskTimeoutException.class, cause.getCause());
  }
}
