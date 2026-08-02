# ADR: Retain the Android applicationId during bootstrap

- Status: Accepted for bootstrap
- Date: 2026-08-02

## Context

Play listing, signing key availability, existing-user upgrade needs and coexistence requirements are not yet verified. Changing identity now would risk data loss or an unintended new app.

## Decision

Keep `com.yugahashimoto.andcode`, namespace, Kotlin packages, intent actions, persistence identifiers and signing variable names unchanged.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
