# ADR: Adopt Ktor Client for shared transport

- Status: Accepted
- Date: 2026-08-02

## Context

Direct OkHttp use blocks commonMain. A staged dual implementation provides rollback and behavior comparison.

## Decision

Implement common REST/SSE/auth/error contracts with OkHttp engine on Android and Darwin engine on iOS. Retain the current OkHttp implementation until shared contract tests establish equivalence.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
