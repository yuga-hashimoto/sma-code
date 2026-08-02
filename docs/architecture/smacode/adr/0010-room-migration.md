# ADR: Require fixture-based Room migration

- Status: Accepted
- Date: 2026-08-02

## Context

Sessions/messages/settings are product data and must survive upgrades.

## Decision

Enable/freeze schemas, identify database file, create historical fixtures, migrate to SQLDelight, compare records and retain rollback. Never resolve migration by deleting user data.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
