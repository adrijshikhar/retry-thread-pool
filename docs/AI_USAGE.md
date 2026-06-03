# retry-thread-pool — AI Usage Guide

Dense, copy-paste-ready reference for coding agents writing code that uses this library.
Every snippet here is mirrored by a compiling test in
`src/test/java/io/github/adrijshikhar/retrypool/ExamplesTest.java`, so it is guaranteed correct
against the published API.

## What it is

A retrying task executor for Java 17+. Wrap any `ExecutorService`; submit named tasks; failed
tasks are retried automatically per a `RetryPolicy`. Async API returning `CompletableFuture`.
Zero runtime dependencies (logging via the JDK `System.Logger` facade). No reflection.

## Install

```xml
<dependency>
    <groupId>io.github.adrijshikhar</groupId>
    <artifactId>retry-thread-pool</artifactId>
    <version>0.2.0</version>
</dependency>
```

Single import for everything: `import io.github.adrijshikhar.retrypool.*;`

## Public API (complete surface — nothing else is public)

```java
// Entry point. AutoCloseable.
RetryExecutor.builder()
    .executor(ExecutorService)     // optional; default = fixed pool sized to availableProcessors()
    .retryPolicy(RetryPolicy)      // optional; default = RetryPolicy.ofDefaults()
    .listener(RetryListener)       // optional; default = no-op
    .build();                      // -> RetryExecutor

<T> CompletableFuture<T> submit(String taskName, Callable<T> task);
<T> CompletableFuture<T> submit(String taskName, Callable<T> task, RetryPolicy override); // per-task policy
<T> Map<String,CompletableFuture<T>> submitAll(Map<String,Callable<T>> tasks);            // input-ordered
RetryExecutorStats stats();        // immutable point-in-time snapshot
void shutdown();                   // stop accepting; in-flight + scheduled retries finish
void close();                      // shutdown + block until terminated (try-with-resources)

// Policy. Immutable. Builder validates at build().
RetryPolicy.ofDefaults();          // 3 retries, exponential 100ms->5s, retry any Exception, no timeout
RetryPolicy.builder()
    .maxRetries(int)               // >= 0  (0 = single attempt, no retries)
    .backoff(Backoff)
    .retryOn(Class<? extends Throwable>...)   // default (unset) = any Exception is retryable
    .abortOn(Class<? extends Throwable>...)   // wins over retryOn; matched by subclass too
    .attemptTimeout(Duration)      // optional; > 0
    .build();

// Backoff strategies. attempt is 1-based.
Backoff.none();
Backoff.fixed(Duration);
Backoff.exponential(Duration initial, Duration max);            // doubles, capped at max
Backoff.exponentialWithJitter(Duration initial, Duration max);  // full jitter [0, exp delay]

// Listener. All methods default no-op; override what you need. Exceptions thrown are logged, never propagated.
interface RetryListener {
  void onRetry(TaskEvent);      // attempt failed, retry scheduled (event.nextDelay set)
  void onSuccess(TaskEvent);
  void onExhausted(TaskEvent);  // retries used up -> future fails with RetryExhaustedException
  void onAbort(TaskEvent);      // non-retryable -> future fails with the original exception
}

record TaskEvent(String taskName, int attempt, int maxRetries,
                 Duration nextDelay, Duration attemptDuration, Throwable failure);

record RetryExecutorStats(long submitted, long succeeded, long exhausted, long aborted,
                          long retriesScheduled, long timedOut, long rejected,
                          int activeTasks, int queuedTasks, long totalExecutionMillis);
// queuedTasks is -1 unless the work executor is a ThreadPoolExecutor.

// Exceptions
RetryExhaustedException  // future cause when retries exhausted; .taskName(), .attempts(), getCause() = last failure
TaskTimeoutException     // recorded failure when an attempt exceeds attemptTimeout (retryable by default)
```

## Failure semantics (important)

- **Retries exhausted** → future completes exceptionally with `RetryExhaustedException`; its
  `getCause()` is the last failure, `attempts()` = initial + retries.
- **Non-retryable exception** (`abortOn` match, or not in `retryOn`) → future completes with the
  **original** exception (not wrapped).
- **`Error` and `InterruptedException`** are never retried (always abort).
- **`abortOn` beats `retryOn`** when both could match. A class in both sets is rejected at `build()`.
- **Listener exceptions** are caught and logged; they never break task execution.
- **Cancellation**: `future.cancel(true)` interrupts the in-flight attempt, cancels any pending
  retry, and fires no `onExhausted` (cancelled ≠ exhausted).

## Lifecycle

- Builder-created (internal) pool → owned by the executor, shut down on `close()`.
- User-supplied executor → you own it; `close()` does NOT shut it down. The internal scheduler is
  always shut down.
- Use try-with-resources: `try (RetryExecutor ex = ...build()) { ... }`.

## Recipes

All recipes are live tests in `ExamplesTest.java` — method names given for cross-reference.

### Basic retry — `basicRetry`
```java
try (RetryExecutor executor =
    RetryExecutor.builder().retryPolicy(RetryPolicy.ofDefaults()).build()) {
  CompletableFuture<String> result = executor.submit("load-config", () -> loadConfig());
  String value = result.get();
}
```

### Exponential backoff + jitter, retry only IOException — `backoffWithJitterAndRetryPredicate`
```java
RetryPolicy policy = RetryPolicy.builder()
    .maxRetries(5)
    .backoff(Backoff.exponentialWithJitter(Duration.ofMillis(50), Duration.ofSeconds(2)))
    .retryOn(IOException.class)
    .build();
try (RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build()) {
  CompletableFuture<String> result = executor.submit("fetch", () -> client.fetch());
}
```

### Fail fast on non-retryable — `abortOnNonRetryable`
```java
RetryPolicy policy = RetryPolicy.builder()
    .maxRetries(5).backoff(Backoff.fixed(Duration.ofMillis(10)))
    .retryOn(Exception.class)
    .abortOn(IllegalArgumentException.class)   // wins over retryOn
    .build();
```

### Per-attempt timeout — `perAttemptTimeout`
```java
RetryPolicy policy = RetryPolicy.builder()
    .maxRetries(2).backoff(Backoff.none())
    .attemptTimeout(Duration.ofMillis(150))    // hung attempt interrupted + retried
    .build();
```
Caveat: interruption only works if the task responds to thread interruption.

### Listener — `listenerObservesLifecycle`
```java
RetryListener listener = new RetryListener() {
  @Override public void onRetry(TaskEvent e) {
    metrics.increment("retry", e.taskName());
  }
};
RetryExecutor.builder().retryPolicy(policy).listener(listener).build();
```

### Stats — `statsSnapshot`
```java
RetryExecutorStats s = executor.stats();
log.info("submitted={} succeeded={} exhausted={} retries={}",
    s.submitted(), s.succeeded(), s.exhausted(), s.retriesScheduled());
```

### Batch — `batchSubmit`
```java
Map<String, CompletableFuture<String>> futures = executor.submitAll(taskMap);
```

### Bring your own executor (virtual threads on 21+) — `bringYourOwnExecutor`
```java
RetryExecutor.builder()
    .executor(Executors.newVirtualThreadPerTaskExecutor())  // you own its lifecycle
    .retryPolicy(RetryPolicy.ofDefaults())
    .build();
```

### Handle exhaustion — `exhaustionSurfacesLastFailure`
```java
try {
  result.get();
} catch (ExecutionException e) {
  if (e.getCause() instanceof RetryExhaustedException ex) {
    log.error("task {} failed after {} attempts", ex.taskName(), ex.attempts(), ex.getCause());
  }
}
```

## Gotchas for code generation

- `taskName` is a label for events/logs/stats — NOT a unique key. Reuse is allowed.
- `attempt` in `TaskEvent` is 1-based (first execution = 1).
- Don't call raw `execute()` — there is none; only `submit`/`submitAll`.
- Always close the executor (try-with-resources) unless you supplied your own long-lived pool.
- `maxRetries(0)` means exactly one attempt.
