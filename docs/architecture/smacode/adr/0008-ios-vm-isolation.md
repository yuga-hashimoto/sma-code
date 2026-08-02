# ADR: Isolate the iOS VM as an experiment

- Status: Accepted
- Date: 2026-08-02

## Context

VM work has high performance, maintenance, security, legal and store-review uncertainty.

## Decision

Place VM work under `experiments/ios-vm-poc` and guest bridge under `guest/smacode-guestd`. Do not add QEMU/UTM code to the production app before external UTM SE validation, measurements and licensing approval.

## Consequences

- Migration is incremental and independently buildable.
- Existing Android behavior remains available.
- Required tests/migration/security gates are explicit.
- Reversal is possible until old implementation removal in a later pull request.
