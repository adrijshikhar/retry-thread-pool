# retry-thread-pool

[![Build](https://github.com/adrijshikhar/retry-thread-pool/actions/workflows/build.yml/badge.svg)](https://github.com/adrijshikhar/retry-thread-pool/actions/workflows/build.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.adrijshikhar/retry-thread-pool)](https://central.sonatype.com/artifact/io.github.adrijshikhar/retry-thread-pool)
[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![javadoc](https://javadoc.io/badge2/io.github.adrijshikhar/retry-thread-pool/javadoc.svg)](https://javadoc.io/doc/io.github.adrijshikhar/retry-thread-pool)

A retrying task executor for Java 17+. Wrap any `ExecutorService` and get automatic retries
with backoff, retry predicates, per-attempt timeouts, lifecycle listeners, and stats — behind
a plain `CompletableFuture` API. No reflection, no polling, zero runtime dependencies (logging
via the JDK `System.Logger` facade).

> **Using this with an AI coding agent?** See [docs/AI_USAGE.md](docs/AI_USAGE.md) for a dense,
> copy-paste-ready API reference and recipes (every snippet is a passing test). Agents and tools
> can also start from [llms.txt](llms.txt).

## Install

```xml
<dependency>
    <groupId>io.github.adrijshikhar</groupId>
    <artifactId>retry-thread-pool</artifactId>
    <version>0.2.0</version>
</dependency>
```

## 30-second example

```java
RetryPolicy policy = RetryPolicy.builder()
    .maxRetries(3)
    .backoff(Backoff.exponentialWithJitter(Duration.ofMillis(100), Duration.ofSeconds(5)))
    .retryOn(IOException.class)
    .attemptTimeout(Duration.ofSeconds(30))
    .build();

try (RetryExecutor executor = RetryExecutor.builder().retryPolicy(policy).build()) {
    CompletableFuture<User> user = executor.submit("fetch-user", () -> client.fetchUser(id));
    // compose, join, or collect — it's a normal CompletableFuture
}
```

## Features

| Feature | |
|---|---|
| Backoff | `none`, `fixed`, `exponential`, `exponentialWithJitter` |
| Retry predicates | `retryOn(...)` / `abortOn(...)` exception classes; `abortOn` wins |
| Per-attempt timeout | hung attempts interrupted and retried |
| Per-task policy | `submit(name, task, policyOverride)` |
| Listeners | `onRetry` / `onSuccess` / `onExhausted` / `onAbort` |
| Stats | `executor.stats()` — immutable counter snapshot |
| Bring your own pool | wrap any `ExecutorService` (incl. virtual-thread executors) |

## Failure semantics

- Retries exhausted → future fails with `RetryExhaustedException` (cause = last failure)
- Non-retryable exception → future fails with the original exception
- `Error` and `InterruptedException` never retry
- Listener exceptions are logged, never propagated

## When to use this (vs resilience4j / failsafe)

This library does one thing: named task execution on a pool with retries. If you need
circuit breakers, rate limiters, bulkheads, or annotation-driven config, use
[resilience4j](https://github.com/resilience4j/resilience4j) or
[failsafe](https://github.com/failsafe-lib/failsafe) — they're excellent. Reach for
retry-thread-pool when you want pool + retry semantics in one small, explicit API and
nothing else.

## Contributing

Bug reports and pull requests are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md), and report
security issues privately as described in [SECURITY.md](SECURITY.md).

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for release notes.

## License

[Apache-2.0](LICENSE)
