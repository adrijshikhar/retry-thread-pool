# Security Policy

## Reporting a vulnerability

Please report security issues **privately** through GitHub's
[private vulnerability reporting](https://github.com/adrijshikhar/retry-thread-pool/security/advisories/new)
rather than opening a public issue.

I'll acknowledge within a few days. This is a personal project, so there is no formal SLA,
but security reports go to the front of the queue.

## Supported versions

Only the latest release on
[Maven Central](https://central.sonatype.com/artifact/io.github.adrijshikhar/retry-thread-pool)
receives fixes.

## What's in scope

The library has no runtime dependencies and does no network, file or deserialization work of its
own. The interesting reports are about availability:

- Retries that continue past the limits set in `RetryPolicy`.
- Threads, scheduled work or memory that the library leaks or grows without bound.
- A way for one task or listener to stop the shared scheduler from serving other tasks.

## What's out of scope

- The behavior of the tasks, listeners, predicates or `ExecutorService` you supply.
- Load that follows from the policy you chose, such as a high `maxRetries` with `Backoff.none()`.
