# ADR: Defer final iOS bundle identifier allocation

- Status: Accepted
- Date: 2026-08-02

## Context

The identifier is plausible but has not been checked in the owner account.

## Decision

Use `com.yugahashimoto.smacode` as the design candidate. Do not claim or commit production provisioning until Apple Developer Team, identifier availability and target strategy are verified.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
