# ADR: Adopt Compose Multiplatform incrementally

- Status: Accepted
- Date: 2026-08-02

## Context

The existing app is Compose-based, so reuse reduces risk. iOS text input, accessibility or lifecycle defects may require narrow UIKit/SwiftUI wrappers.

## Decision

Use Compose Multiplatform for shareable theme, components and screens. Keep Android-only and iOS-only system surfaces platform-specific. Do not rewrite the complete UI or gate the iOS Remote MVP on perfect UI sharing.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
