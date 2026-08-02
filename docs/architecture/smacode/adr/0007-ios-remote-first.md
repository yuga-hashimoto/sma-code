# ADR: Ship iOS as Remote-first

- Status: Accepted
- Date: 2026-08-02

## Context

Remote functionality is independently valuable and does not depend on uncertain VM performance or review policy.

## Decision

Build the initial iOS product around remote OpenCode REST/SSE, sessions, chat, models, permissions, files, Git/diff, Keychain, QR, LAN/Bonjour and lifecycle reconnection.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
