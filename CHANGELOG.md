# Changelog

All notable changes to this project are documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.2.0] - 2026-06-03

### Changed

- **Zero runtime dependencies.** Replaced the sole runtime dependency (`slf4j-api`) with the JDK
  built-in `System.Logger` facade. Logging is automatically routed to whatever backend
  (SLF4J, Log4j, `java.util.logging`) the consuming application provides, or discarded if none.
  Consumers now pull in retry-thread-pool with no transitive dependencies.

### Documentation

- Added agent-first documentation: `llms.txt` (AI/agent discovery index), `docs/AI_USAGE.md`
  (dense copy-paste API reference and recipes), and `AGENTS.md` (contributor guide).
- Added `ExamplesTest` — every documented recipe is a compiling, passing test, so the docs can
  never drift from the API.
- Added a javadoc.io badge to the README.

## [0.1.0] - 2026-06-02

Initial public release.

### Added

- `RetryExecutor` — a retrying task executor that wraps any `ExecutorService` and retries failed
  tasks transparently, exposing a `CompletableFuture`-based API (`submit`, `submitAll`).
- `RetryPolicy` — immutable, builder-configured: `maxRetries`, `backoff`, `retryOn`/`abortOn`
  exception predicates, and an optional per-attempt `attemptTimeout`.
- `Backoff` strategies: `none`, `fixed`, `exponential`, and `exponentialWithJitter`.
- `RetryListener` — `onRetry` / `onSuccess` / `onExhausted` / `onAbort` lifecycle callbacks.
- `RetryExecutorStats` — point-in-time immutable snapshot of execution counters.
- `RetryExhaustedException` and `TaskTimeoutException`.
- Composition-based engine with no reflection and no polling; retries scheduled on a shared
  single-thread scheduler.
- Apache-2.0 license. Requires Java 17+.

[Unreleased]: https://github.com/adrijshikhar/retry-thread-pool/compare/v0.2.0...HEAD
[0.2.0]: https://github.com/adrijshikhar/retry-thread-pool/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/adrijshikhar/retry-thread-pool/releases/tag/v0.1.0
