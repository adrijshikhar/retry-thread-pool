# Contributing

## Build

Requires JDK 17+ and Maven.

    mvn clean verify

This runs tests, the 80% JaCoCo line-coverage gate, and applies google-java-format via
Spotless. CI runs the same with `-Dspotless.goal=check`.

## Pull requests

- One change per PR, tests included (TDD preferred — the test suite shows the style).
- Conventional commit messages: `feat:`, `fix:`, `test:`, `docs:`, `chore:`, `ci:`.
- Public API changes need Javadoc and a README update.

## Reporting bugs

Open a GitHub issue with a minimal reproduction — a failing JUnit test is ideal.
