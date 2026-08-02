# ADR: Use platform secret stores behind a common interface

- Status: Accepted
- Date: 2026-08-02

## Context

Secret storage semantics are inherently platform-specific, while consumers need a common contract.

## Decision

Use Android Keystore-backed encryption and iOS Keychain. Common code stores opaque references and never logs or writes raw secrets into SQLDelight/preferences.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
