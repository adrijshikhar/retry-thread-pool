package io.github.adrijshikhar.retrypool;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class RetryExecutorIntegrationTest {

  @Test
  void hundredConcurrentFlakyTasksAllComplete() throws Exception {
    RetryPolicy policy =
        RetryPolicy.builder().maxRetries(5).backoff(Backoff.fixed(Duration.ofMillis(5))).build();
    Map<String, java.util.concurrent.atomic.AtomicInteger> attempts = new ConcurrentHashMap<>();

    try (RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build()) {
      Map<String, Callable<String>> tasks = new LinkedHashMap<>();
      for (int i = 0; i < 100; i++) {
        String name = "task-" + i;
        attempts.put(name, new java.util.concurrent.atomic.AtomicInteger());
        tasks.put(
            name,
            () -> {
              // fail twice, succeed on third execution
              if (attempts.get(name).incrementAndGet() < 3) {
                throw new java.io.IOException("flaky " + name);
              }
              return name;
            });
      }
      Map<String, CompletableFuture<String>> futures = executor.submitAll(tasks);
      assertEquals(100, futures.size());
      for (var entry : futures.entrySet()) {
        assertEquals(entry.getKey(), entry.getValue().get(20, TimeUnit.SECONDS));
      }
      RetryExecutorStats stats = executor.stats();
      assertEquals(100, stats.submitted());
      assertEquals(100, stats.succeeded());
      assertEquals(200, stats.retriesScheduled()); // 2 retries each
    }
  }

  @Test
  void attemptTimeoutCancelsHungTaskAndRetries() throws Exception {
    RetryPolicy policy =
        RetryPolicy.builder()
            .maxRetries(1)
            .backoff(Backoff.none())
            .attemptTimeout(Duration.ofMillis(200))
            .build();
    java.util.concurrent.atomic.AtomicInteger calls =
        new java.util.concurrent.atomic.AtomicInteger();
    CountDownLatch interrupted = new CountDownLatch(1);

    try (RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build()) {
      CompletableFuture<String> f =
          executor.submit(
              "hung",
              () -> {
                if (calls.incrementAndGet() == 1) {
                  try {
                    Thread.sleep(60_000); // hang — interrupt expected
                  } catch (InterruptedException e) {
                    interrupted.countDown();
                    throw e;
                  }
                }
                return "recovered";
              });
      assertEquals("recovered", f.get(10, TimeUnit.SECONDS));
      assertTrue(interrupted.await(5, TimeUnit.SECONDS), "hung attempt was not interrupted");
      assertEquals(1, executor.stats().timedOut());
    }
  }

  @Test
  void closeDrainsInFlightWork() throws Exception {
    RetryPolicy policy = RetryPolicy.builder().maxRetries(0).backoff(Backoff.none()).build();
    RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build();
    try {
      CountDownLatch started = new CountDownLatch(1);
      CompletableFuture<String> f =
          executor.submit(
              "slow",
              () -> {
                started.countDown();
                Thread.sleep(300);
                return "done";
              });
      assertTrue(started.await(5, TimeUnit.SECONDS));
      executor.close(); // must block until the task completes
      assertEquals("done", f.getNow("not-done"));
    } finally {
      executor.close(); // idempotent — guarantees thread teardown on assertion failure
    }
  }

  @Test
  void exhaustedTaskSurfacesLastFailureUnderRealConcurrency() {
    RetryPolicy policy =
        RetryPolicy.builder().maxRetries(2).backoff(Backoff.fixed(Duration.ofMillis(5))).build();
    try (RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build()) {
      CompletableFuture<String> f =
          executor.submit(
              "doomed",
              () -> {
                throw new java.io.IOException("permanent");
              });
      await().atMost(Duration.ofSeconds(10)).until(f::isDone);
      ExecutionException thrown = assertThrows(ExecutionException.class, f::get);
      RetryExhaustedException cause =
          assertInstanceOf(RetryExhaustedException.class, thrown.getCause());
      assertEquals(3, cause.attempts());
      assertInstanceOf(java.io.IOException.class, cause.getCause());
    }
  }
}
