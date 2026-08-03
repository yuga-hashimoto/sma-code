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

## Platform security behavior (Android vs iOS)

- **Android (OkHttp engine):** REST keeps the exact legacy OkHttp policy — 15s connect, 120s
  read, 30s write and no overall call timeout. Read/write are set on the engine builder because
  Ktor maps a plugin socket timeout to both OkHttp timeouts, and a plugin request timeout would
  add an overall cap the legacy client never had; the SSE request disables its own request and
  socket timeouts, which OkHttp applies as `readTimeout(0)`/`writeTimeout(0)`, matching legacy
  `readTimeout(0)`. An optional per-profile SHA-256 pin is installed with OkHttp's
  `CertificatePinner` for HTTPS endpoints only (`shared/src/androidMain/.../PlatformHttpClient.android.kt`,
  construction covered by `AndroidCertificatePinTest`). Cleartext HTTP is accepted only for the
  normalized trusted-LAN host classes (localhost, `.local`, loopback, RFC1918, link-local,
  Tailscale CGNAT, IPv6 loopback/ULA), mirroring legacy `OpenCodeUrl` exactly.
- **iOS (Darwin engine):** `iosApp/SmaCode/Info.plist` declares no `NSAppTransportSecurity`
  exceptions, so App Transport Security blocks cleartext HTTP. Even though the shared normalizer
  accepts the trusted-LAN HTTP classes for parity, an iOS build is effectively HTTPS-only until a
  documented, narrow per-domain ATS exception is added; HTTP LAN endpoints fail with a transport
  error rather than connecting. This is intentional: no ATS exception is granted in Issue #5.
- **iOS pinning limitation:** the Darwin engine performs Apple's normal certificate and hostname
  evaluation only. This implementation does not install custom certificate pins on iOS (the
  Ktor Darwin engine's challenge-handler pinning path is not wired), so the Android per-profile
  `pinSha256` has no iOS equivalent in this slice; a profile's pin is silently ignored on iOS and
  HTTPS trust relies on the system root store.
- **Timeouts on iOS:** REST uses client-level connect (15s) plus request and socket timeouts at
  the read value (120s), so unlike Android REST it carries an overall request cap; aligning the
  Darwin engine with the exact legacy read/write split is not part of this slice. The SSE request
  overrides its request/socket timeouts to infinite, which Darwin maps to an unbounded
  `timeoutInterval`. Suspended apps still lose sockets per iOS rules; the lifecycle owner
  reconnects on foreground exactly once (see iOS section above).

## Close ownership

Explicit, idempotent close ownership is implemented for the Ktor stack; the legacy OkHttp client
is deliberately untouched so legacy behavior and shared legacy clients are unchanged.

- `KtorOpenCodeTransport` implements `CloseableTransport`. `close()` is idempotent and releases
  the owned `HttpClient` (and, when the client created it, the engine). After close: new REST and
  stream requests fail with typed `TransportError.Closed` without sending a request; the stream
  loop never connects again; an in-flight event collection is cancelled through tracked collector
  jobs; diagnostics record `streamState=closed`/`terminationReason=closed` for close-initiated
  termination, distinct from lifecycle `cancelled`.
- `SharedOpenCodeApi.close()` closes the transport exactly once when it is closeable, and all five
  API methods plus event collection fail typed afterwards. `KtorOpenCodeApiClient.close()`
  delegates to it.
- `RemoteOpenCodeBackend.close()` closes exactly the slice client the backend created itself. An
  injected Ktor client stays owned by its injector; the legacy OkHttp client is never closed. A
  slice that was never realized before close falls back to legacy instead of creating a client
  that would leak; a realized self-created client rejects further slice requests typed.

Covered by `shared/src/commonTest/.../TransportCloseTest.kt`, the close tests in
`SharedOpenCodeApiTest.kt`, `app/src/test/.../KtorOpenCodeApiClientTest.kt` and
`app/src/test/.../RemoteOpenCodeBackendCloseTest.kt`. Wiring backend close into runtime-target
disposal remains a follow-up slice; until then a discarded backend's Ktor resources are released
only when its owner calls `close()`.

## Verification status of this plan

- Android foreground/background behavior is covered at the transport level by cancellation,
  reconnect-bound, duplicate-prevention and diagnostics tests in `shared/src/commonTest` and by
  real-socket timeout behavior and REST parity tests in `shared/src/androidUnitTest`; a fake
  lifecycle owner driving `TestScope` remains classified as device/integration follow-up.
- iOS scene-adapter behavior is classified as unverified locally (no usable Simulator in this
  environment); the Darwin error-classification contract is covered by `shared/src/iosTest`, which
  executes on the CI Simulator.
- Close ownership is verified by executed JVM/common tests: idempotent close, typed rejection of
  REST and stream requests with zero requests sent, no reconnect after close, cancellation of an
  active collection, close-vs-cancel diagnostics, backend ownership rules (self-created closed,
  injected and legacy never closed), and unrealized-slice legacy fallback.

