# ADR: Separate App Store and Experimental VM targets

- Status: Accepted
- Date: 2026-08-02

## Context

Hiding UI is not sufficient isolation; artifact composition must differ.

## Decision

The App Store target must compile without VM code/binaries. Experimental/TestFlight/sideload targets may enable VM only after gates and must use pinned runtimes with auto-update disabled.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
