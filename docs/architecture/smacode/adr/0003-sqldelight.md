# ADR: Adopt SQLDelight with a non-destructive Room migration

- Status: Accepted with prerequisites
- Date: 2026-08-02

## Context

Deleting Room or clearing app data is prohibited. Secret values remain outside the database.

## Decision

SQLDelight is the target shared session/settings database. Room remains authoritative until the database filename/schema are frozen and fixture migration, verification and rollback tests pass.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
