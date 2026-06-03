# AGENTS.md

Guidance for AI coding agents working on **this repository** (editing the library itself).
If you want to *use* the library in other code, read [docs/AI_USAGE.md](docs/AI_USAGE.md) instead.

## What this is

`io.github.adrijshikhar:retry-thread-pool` — a retrying task executor for Java 17+. A
composition-based engine: `RetryExecutor` wraps any `ExecutorService`, runs attempts on it, and
reschedules failures on a shared single-thread scheduler. No reflection, no polling.

## Build & test

```bash
mvn clean verify        # compile, run all tests, enforce 80% line coverage (JaCoCo), apply formatting
mvn test                # tests only
mvn test -Dtest=BackoffTest   # single test class
```

CI runs `mvn -B clean verify -Dspotless.goal=check` on JDK 17 and 21. Both must pass.

- **Formatting**: google-java-format via Spotless. Local builds auto-apply (`spotless:apply` runs in
  the `compile` phase). CI runs `check` and fails on any unformatted code — always run `mvn verify`
  (or `mvn spotless:apply`) before committing.
- **Coverage gate**: 80% line minimum, enforced in the `verify` phase. Do not lower it. If coverage
  drops, add tests for the uncovered branch.
- **TDD**: write the failing test first, watch it fail, implement, watch it pass. The existing test
  suite is the style reference.

## Project layout

```
src/main/java/io/github/adrijshikhar/retrypool/
  RetryExecutor.java        # public entry point + Builder + lifecycle
  RetryCoordinator.java     # package-private engine: run attempt, classify, schedule retry/watchdog
  RetryTask.java            # package-private per-task state
  RetryPolicy.java          # immutable policy + Builder + decide() classification
  Backoff.java              # interface + static factories
  RetryListener.java        # no-op default callbacks
  TaskEvent.java            # record passed to listeners
  RetryExecutorStats.java   # immutable snapshot record
  StatsRecorder.java        # package-private LongAdder counters
  RetryExhaustedException.java / TaskTimeoutException.java
src/test/java/io/github/adrijshikhar/retrypool/
  *Test.java                # unit + integration tests
  ExamplesTest.java         # doc recipes as compiling tests (keep in sync with docs/AI_USAGE.md)
  DirectExecutorService.java / ManualScheduler.java   # deterministic test doubles
```

Files that change together live together. Keep each file one responsibility.

## Conventions

- **Commits**: Conventional Commits — `feat:`, `fix:`, `test:`, `docs:`, `chore:`, `ci:`, `refactor:`.
  No `Co-Authored-By` lines.
- **Public API is frozen at release** — changing a public signature is a breaking change. Public
  types: `RetryExecutor`, `RetryPolicy`, `Backoff`, `RetryListener`, `TaskEvent`,
  `RetryExecutorStats`, `RetryExhaustedException`, `TaskTimeoutException`. Everything else is
  package-private and freely changeable.
- **Javadoc** required on every public type and method. The release build runs javadoc with
  `failOnWarnings=true` — missing/incorrect Javadoc breaks the release.
- **Immutability**: config objects (`RetryPolicy`, records) are immutable. Don't add setters.
- **Concurrency**: the engine is concurrent. The work executor runs attempts; the scheduler thread
  must never run user code (listeners/callables) — dispatch such work to the work executor. Guard
  shared lifecycle state under `lifecycleLock`. See `RetryCoordinator`/`RetryExecutor` comments.

## When you change the public API

1. Update the Javadoc.
2. Update `docs/AI_USAGE.md` (API surface section + relevant recipe).
3. Update / add the matching recipe in `ExamplesTest.java` (it must compile and pass).
4. Update `README.md` if the quickstart or feature table is affected.

## Releasing

`main` is protected (PRs only, both CI jobs required). To cut a release: bump `pom.xml` version to
`X.Y.Z` (no `-SNAPSHOT`) via PR, merge, then tag `vX.Y.Z` and push the tag — `release.yml` publishes
to Maven Central. Bump back to the next `-SNAPSHOT` afterward.
