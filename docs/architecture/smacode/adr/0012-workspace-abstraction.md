# ADR: Replace path-only workspaces with typed locations

- Status: Accepted
- Date: 2026-08-02

## Context

A raw path cannot safely represent permissions, bookmarks, remote identity or VM confinement.

## Decision

Introduce WorkspaceRef with stable ID, runtime ID, display name and WorkspaceLocation variants for remote, Android storage/SAF/PRoot, iOS Application Support/bookmarks and VM guest.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
