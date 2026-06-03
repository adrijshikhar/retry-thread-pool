package io.github.adrijshikhar.retrypool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Copy-paste-ready usage recipes that double as documentation.
 *
 * <p>Every snippet in {@code docs/AI_USAGE.md} and {@code README.md} is mirrored here as a real
 * test. If the public API changes, these stop compiling — so the docs can never drift out of sync
 * with the code. When you edit a recipe in the docs, update the matching test here (and vice
 * versa).
 */
class ExamplesTest {

  /** Recipe: basic retry under the default policy (3 retries, exponential backoff). */
  @Test
  void basicRetry() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    try (RetryExecutor executor =
        RetryExecutor.builder().retryPolicy(RetryPolicy.ofDefaults()).build()) {
      CompletableFuture<String> result =
          executor.submit(
              "load-config",
              () -> {
                if (calls.incrementAndGet() < 2) {
                  throw new IOException("transient");
                }
                return "loaded";
              });
      assertEquals("loaded", result.get());
    }
  }

  /** Recipe: exponential backoff with jitter, retrying only IOException. */
  @Test
  void backoffWithJitterAndRetryPredicate() throws Exception {
    RetryPolicy policy =
        RetryPolicy.builder()
            .maxRetries(5)
            .backoff(Backoff.exponentialWithJitter(Duration.ofMillis(50), Duration.ofSeconds(2)))
            .retryOn(IOException.class)
            .build();

    AtomicInteger calls = new AtomicInteger();
    try (RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build()) {
      CompletableFuture<String> result =
          executor.submit(
              "fetch",
              () -> {
                if (calls.incrementAndGet() < 3) {
                  throw new IOException("flaky network");
                }
                return "ok";
              });
      assertEquals("ok", result.get());
    }
  }

  /** Recipe: fail fast on non-retryable exceptions with {@code abortOn} (wins over retryOn). */
  @Test
  void abortOnNonRetryable() {
    RetryPolicy policy =
        RetryPolicy.builder()
            .maxRetries(5)
            .backoff(Backoff.fixed(Duration.ofMillis(10)))
            .retryOn(Exception.class)
            .abortOn(IllegalArgumentException.class)
            .build();

    try (RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build()) {
      CompletableFuture<String> result =
          executor.submit(
              "validate",
              () -> {
                throw new IllegalArgumentException("bad input");
              });
      ExecutionException thrown = assertThrows(ExecutionException.class, result::get);
      // abortOn match → original exception, not RetryExhaustedException
      assertInstanceOf(IllegalArgumentException.class, thrown.getCause());
    }
  }

  /** Recipe: per-attempt timeout — a hung attempt is interrupted and retried. */
  @Test
  void perAttemptTimeout() throws Exception {
    RetryPolicy policy =
        RetryPolicy.builder()
            .maxRetries(2)
            .backoff(Backoff.none())
            .attemptTimeout(Duration.ofMillis(150))
            .build();

    AtomicInteger calls = new AtomicInteger();
    try (RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build()) {
      CompletableFuture<String> result =
          executor.submit(
              "slow-call",
              () -> {
                if (calls.incrementAndGet() == 1) {
                  Thread.sleep(60_000); // hangs → timed out → retried
                }
                return "recovered";
              });
      assertEquals("recovered", result.get());
    }
  }

  /** Recipe: observe retries via a listener (all callbacks default to no-op). */
  @Test
  void listenerObservesLifecycle() throws Exception {
    AtomicInteger retries = new AtomicInteger();
    RetryListener listener =
        new RetryListener() {
          @Override
          public void onRetry(TaskEvent event) {
            retries.incrementAndGet();
          }
        };

    RetryPolicy policy =
        RetryPolicy.builder().maxRetries(3).backoff(Backoff.fixed(Duration.ofMillis(10))).build();

    AtomicInteger calls = new AtomicInteger();
    try (RetryExecutor executor =
        RetryExecutor.builder().retryPolicy(policy).listener(listener).build()) {
      executor
          .submit(
              "task",
              () -> {
                if (calls.incrementAndGet() < 3) {
                  throw new IOException("retry me");
                }
                return "done";
              })
          .get();
      assertEquals(2, retries.get());
    }
  }

  /** Recipe: read execution counters from a point-in-time stats snapshot. */
  @Test
  void statsSnapshot() throws Exception {
    RetryPolicy policy = RetryPolicy.builder().maxRetries(0).backoff(Backoff.none()).build();
    try (RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build()) {
      executor.submit("ok", () -> "value").get();

      RetryExecutorStats stats = executor.stats();
      assertEquals(1, stats.submitted());
      assertEquals(1, stats.succeeded());
      assertEquals(0, stats.exhausted());
    }
  }

  /** Recipe: submit a batch; the returned map preserves input order. */
  @Test
  void batchSubmit() throws Exception {
    RetryPolicy policy = RetryPolicy.builder().maxRetries(1).backoff(Backoff.none()).build();
    try (RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build()) {
      Map<String, CompletableFuture<String>> futures =
          executor.submitAll(Map.of("a", () -> "1", "b", () -> "2"));
      assertEquals("1", futures.get("a").get());
      assertEquals("2", futures.get("b").get());
    }
  }

  /** Recipe: bring your own executor (e.g. virtual threads on Java 21+). */
  @Test
  void bringYourOwnExecutor() throws Exception {
    try (RetryExecutor executor =
        RetryExecutor.builder()
            .executor(Executors.newFixedThreadPool(4))
            .retryPolicy(RetryPolicy.ofDefaults())
            .build()) {
      assertEquals("ok", executor.submit("task", () -> "ok").get());
    }
    // Note: a user-supplied executor is NOT shut down by close() — you own its lifecycle.
  }

  /** Recipe: exhausted retries surface RetryExhaustedException with the last failure as cause. */
  @Test
  void exhaustionSurfacesLastFailure() {
    RetryPolicy policy =
        RetryPolicy.builder().maxRetries(2).backoff(Backoff.fixed(Duration.ofMillis(5))).build();
    try (RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build()) {
      CompletableFuture<String> result =
          executor.submit(
              "doomed",
              () -> {
                throw new IOException("permanent");
              });
      ExecutionException thrown = assertThrows(ExecutionException.class, result::get);
      RetryExhaustedException cause =
          assertInstanceOf(RetryExhaustedException.class, thrown.getCause());
      assertEquals(3, cause.attempts()); // 1 initial + 2 retries
      assertInstanceOf(IOException.class, cause.getCause());
      assertTrue(cause.getMessage().contains("doomed"));
    }
  }
}
