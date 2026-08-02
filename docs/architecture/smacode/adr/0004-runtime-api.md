# ADR: Introduce agent-neutral runtime contracts

- Status: Accepted
- Date: 2026-08-02

## Context

The current interface conflates agent protocol, runtime lifecycle and workspace/file concerns and is named after one agent.

## Decision

Add AgentBackend, RuntimeHost, AgentDriver, WorkspaceAccess and PlatformServices. Wrap existing OpenCodeBackend/RuntimeTarget implementations with adapters and migrate callers incrementally.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
