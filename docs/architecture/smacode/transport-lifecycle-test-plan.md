# Ktor Transport Lifecycle Test Plan

The shared flow is lifecycle-neutral. Platform owners cancel the collector when the app is
backgrounded and create exactly one new collector on foreground. Cancellation is intentional and
must not enter the reconnect loop.

## Android

- Drive fake foreground/background callbacks around a `TestScope`.
- Assert background cancellation closes the Ktor response and does not call session abort.
- Assert one foreground transition creates one collector, reconnects once, preserves source order,
  and does not duplicate events.
- Assert pending permission/question recovery still uses the existing REST endpoints.

## iOS

- Drive `sceneDidEnterBackground` and `sceneWillEnterForeground` through the shared lifecycle
  adapter and a fake Darwin task.
- Assert suspended tasks are cancelled, no reconnect occurs while suspended, and repeated
  transitions do not create duplicate subscriptions.
- Assert intentional lifecycle cancellation is distinct from network failure in diagnostics.

## Security boundary

The transport receives a normalized endpoint and never installs a trust-all TLS handler or
hostname verifier. HTTPS uses platform certificate and hostname validation; Android may add a
per-profile SHA-256 pin. HTTP is accepted only for the existing trusted-LAN host classes.
Credentials are request-only material and are not included in diagnostics, event fixtures, or
exceptions. Secret persistence remains in the existing app profile store for this issue; the next
`feat/smacode-sqldelight` branch owns Keystore/Keychain retrieval.
