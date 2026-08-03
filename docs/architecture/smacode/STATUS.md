# SmaCode cross-platform migration status

## Repository

- SmaCode: `https://github.com/yuga-hashimoto/sma-code` (public)
- Upstream AndCode: `https://github.com/yuga-hashimoto/and-code`
- Inherited Git history and 49 tag names are preserved.
- `origin` points to SmaCode; `upstream` points to AndCode.
- No SmaCode migration commit has been pushed to `upstream`.

## Current branch

`feat/smacode-ktor-client`

## Current scope

- Issue #2, the KMP foundation, is complete.
- PR #9 (`feat: establish SmaCode KMP foundation`) is merged.
- Issue #3 is complete; PR #10 is merged.
- Issue #4 is complete; PR #11 is merged (merge commit `1b537cb`).
- Issue #4 title: `SmaCode Issue #4: Agent Backend and Runtime Host Adapters`.
- Issue #5 transport implementation is complete; PR #12 is open with all CI runs green at head
  `46103a1`. Ktor 3.0.3 shared
  transport defaults to legacy OkHttp through `OpenCodeTransportFeature`; only health, sessions,
  session lookup/create, and events are routable through Ktor, and rollback is a config flip.
- Ktor 3.0.3 does not publish `io.ktor:ktor-client-sse`, and no `ktor-sse` artifact is used:
  the transport decodes `text/event-stream` bodies manually from the response channel
  (`readUTF8Line`). Content negotiation is not installed; bodies are decoded with the shared
  lenient `Json`.
- Issue #5 independent-review blocking findings (C1-C4, I1-I7) are all fixed with RED/GREEN tests;
  see `## Issue #5 hardening` below.
- Issue #5 final-review findings (I-1, I-2, M-1..M-8) are all resolved with RED/GREEN tests: the
  chat error presentation classifies the sealed `TransportError` hierarchy, the five-method
  routing table is observable as an immutable secret-free snapshot, and the Ktor stack has
  explicit idempotent close ownership; see `## Issue #5 hardening` below.
- Issue #5 final blocking pre-push review findings are resolved with RED/GREEN tests: the iOS
  SecureTransport TLS range is corrected to the authoritative Apple `errSSL` span
  (-9890..-9800) and stays non-retryable, and the `RemoteOpenCodeBackend` close-versus-lazy
  slice-client race is closed so a client can never be created after close or leak; M-1
  (completed stream-job pruning) and M-2 (atomic close idempotency) are also fixed with tests.
  See `## Issue #5 hardening` below.
- Latest implementation commits: `1966290`..`19155a3` (Base64, no-throw endpoint normalization,
  SSE timeout exemption, bounded/scoped reconnect, cause-chain platform classification, API
  version + diagnostics, redaction, fixtures/parity coverage, Android pin construction,
  boundary-safe cancellation checks, exact Android REST timeout parity, redacted config string
  forms, IPv6 diagnostics, unused ktor-sse removal, exact diagnostics assertions, typed
  TransportError chat classification, immutable routing snapshot, precise boundary-guard Context
  token, idempotent close ownership, authoritative iOS errSSL TLS range, serialized backend
  close with lazy slice realization, and stream-job pruning with atomic transport close).
- Branch base: merged PR #11 commit `1b537cb`.

## Pull requests

- PR #1: `https://github.com/yuga-hashimoto/sma-code/pull/1`
  - state: merged
  - merge commit: `75f6886efed978971342a573360d3a8590904255`
- PR #9: `https://github.com/yuga-hashimoto/sma-code/pull/9`
  - title: `feat: establish SmaCode KMP foundation`
  - issue: closes #2
  - state: merged
  - merge commit: `60cdaba`
- PR #10: `https://github.com/yuga-hashimoto/sma-code/pull/10`
  - title: `refactor: move shared API models, events and stream parsers to commonMain`
  - issue: closes #3
  - state: merged
  - merge commit: `7bd2a3b`
  - independent final review: Critical 0, Important 0
- PR #11: `https://github.com/yuga-hashimoto/sma-code/pull/11`
  - title: `refactor: introduce AgentBackend and runtime host adapters`
  - issue: closes #4
  - state: merged
  - merge commit: `1b537cb`
  - merged at: 2026-08-02T15:42:23Z
  - independent final review after hardening: Critical 0, Important 0, Minor 0
- PR #12: `https://github.com/yuga-hashimoto/sma-code/pull/12`
  - title: `feat: add shared Ktor REST and SSE transport`
  - issue: closes #5
  - state: open, all CI green, pending merge
  - head: `46103a1`
  - independent final Qwen review: Critical 0, Important 0, SAFE TO PUSH

## Repository and KMP foundation

- Independent public repository creation with history and tags preserved.
- Origin/upstream safety and isolated worktree workflow.
- Bootstrap architecture, feasibility, licensing, security and App Store documents.
- Compatibility-safe SmaCode branding.
- One `shared` Kotlin Multiplatform module consumed by the existing Android app.
- Kotlin targets: Android, `iosX64`, `iosArm64` and `iosSimulatorArm64`.
- Compose Multiplatform runtime, Foundation, Material 3 and resources foundation.
- Common Koin module and platform capability feature flags.
- `ProductIdentity` in `commonMain` under its inherited Kotlin package.
- SwiftUI iOS shell hosting the Compose `UIViewController`.
- Xcode project generated reproducibly from `iosApp/project.yml`.
- Provisional unsigned bundle identifier: `com.yugahashimoto.smacode`.
- VM support remains absent and compile-time excluded from the iOS shell.
- Android CI includes KMP structure checks and shared tests.
- macOS iOS/KMP CI includes shared tests, Apple framework links, Xcode project reproducibility, unsigned app build and Kotlin/Native Simulator tests.

## Issue #3 completed migration

The following pure code moved from `app` to `shared/src/commonMain`:

- `OpenCodeApiModels.kt`: all OpenCode API domain models, the `OpenCodeEvent` hierarchy and `OpenCodeApiException`.
- `OpenCodeProviderAuthModels.kt`: `ProviderAuthWhen`, `ProviderAuthOption`, `ProviderAuthPrompt`, `ProviderAuthMethod` and `ProviderAuthAuthorization`.
- `OpenCodeEventParser.kt`: OpenCode `global/event` and per-instance event parsing.
- `ClaudeStreamJsonParser.kt`: Claude Code `--output-format stream-json` parsing with injected `Clock` and `IdGenerator`.
- `AntigravityStreamJsonParser.kt`: `agy --output-format stream-json` parsing with injected `Clock` and `IdGenerator`.
- `SessionAggregation.kt`: `mergeSessionLists`, `mergeWorkspaceRefs` and `WorkspaceRef`.
- `RuntimeCapabilities.kt`.
- `Clock.kt` and `IdGenerator` interfaces.

## Issue #4 completed implementation slice

- Added agent-neutral common contracts for descriptors, capabilities, health/state, sessions, events,
  diagnostics, typed workspace locations, runtime hosts, drivers, backends, workspace access and
  platform service ownership boundaries.
- Added pure OpenCode health/session and legacy capability mappings, preserving `forcesQueue` and
  unavailable future capabilities.
- Added Android legacy OpenCode driver/backend, runtime-host, workspace-access and runtime-target
  backend adapters without removing or deprecating `OpenCodeBackend` or `RuntimeTarget`.
- Added the narrow `AndroidProotRuntimeHost` facade with injected lifecycle and diagnostics functions;
  local installer, manager, service, updater, rollback and recovery owners remain unchanged.
- Exposed parallel `AgentBackend` and selected-backend flows from `RuntimeRegistry` while retaining
  target ordering, selection persistence, fallback and unusable-profile behavior.
- Added common catalog health/session/workspace views and common activity event subscription while
  retaining legacy provider, prompt, message, permission, question, file, VCS and UI callers.
- Added `scripts/check_agent_backend_boundaries.py` alongside the existing common boundary guard.

Platform implementations are present in both platform source sets:

- `shared/src/androidMain/.../SystemEpochClock.kt` and `UuidIdGenerator.kt`.
- `shared/src/iosMain/.../SystemEpochClock.kt` and `UuidIdGenerator.kt`.

## Adapters retained in `app`

- `OpenCodeApiClient.kt` (OkHttp + `ConnectionProfile`, stays Android until Phase 4 Ktor transport).
- `OpenCodeBackend.kt` (suspend interface + `Flow`, stays Android until Phase 3 runtime API adapters).
- `RuntimeTarget.kt` (`RuntimeType`, `RuntimeState`, `RuntimeTarget`, `RuntimeConnectionStore` stay Android).
- `ClaudeCodeRuntime.kt`, `AntigravityRuntime.kt`, all local-runtime controllers and targets.
- `RemoteOpenCodeBackend.kt`, `RemoteRuntimeTarget.kt`.
- `ClaudeModels.kt`, `AntigravityModels.kt`.

## Common test coverage

The historical baseline is 86 shared and 540 app JVM tests. Issue #5 adds the shared Ktor
transport contract suite and app adapter/routing/parity coverage. Executed local totals on this
branch: **226 shared** and **629 app** JVM tests, all passing (see `## Local verification`).

Shared transport coverage includes: request/auth capture, Base64 credential lengths mod 3 = 0/1/2,
HTTP status matrix (2xx/204-empty/400/401/403/404/409/429/500, unmapped status, Retry-After),
malformed-JSON and empty-body parse mapping, endpoint normalization with no construction throws,
SSE framing and fixtures (permission/question/tool/idle/error/abort/unknown), global-to-instance
fallback, bounded reconnect with attempt reset only after a delivered event, cancellation
propagation, cause-chain platform error classification, 2,000+ ordered high-volume delivery with a
slow collector, redaction, redacted config string forms, diagnostics (including bracketed IPv6
hosts), API-version recording, Android certificate-pin construction, real-socket Android REST
timeout parity, close ownership (`TransportCloseTest`: idempotent close, typed
`TransportError.Closed` rejection of REST and streams with zero requests sent, no reconnect after
close, cancellation of an in-flight collection, close diagnostics, non-retryability, sequential
close adds no release work after the first close, and sixteen gate-aligned racing closers release
the engine no more than a single sequential close), completed stream-job pruning
(`TransportStreamJobPruningTest`: three completed collections plus one active leave exactly one
tracked job), and `SharedOpenCodeApiTest` close propagation exactly once with typed rejection of
all five methods and event collection after close. App coverage includes legacy `OpenCodeUrl`
parity (39 cases), adapter construction safety, the five-method routing table with flag rollback
and debug override, the immutable secret-free routing snapshot (`TransportRoutingSnapshotTest`:
default legacy, global Ktor, per-profile debug override ignored in release, exact five-method set,
no secrets rendered), MockWebServer-vs-MockEngine parity for the migrated slice, typed
`TransportError` chat classification for every user-facing category (`ChatErrorPresentationTest`),
backend close ownership (`RemoteOpenCodeBackendCloseTest`: self-created slice client closed,
injected client and legacy client never closed, unrealized slice falls back to legacy, idempotent
close), and the close-versus-realization race (`RemoteOpenCodeBackendCloseRaceTest`: a latch-held
mid-flight realization plus a barrier-aligned stress round prove close racing first realization
never leaves a created client open nor serves Ktor after close). iOS-specific Darwin
classification runs on the CI simulator (`DarwinErrorClassificationTest`), now including the
authoritative SecureTransport `errSSL` span (-9890..-9800) asserted as non-retryable TLS plus
boundary and out-of-range control codes.

## Issue #5 hardening

The independent pre-PR review's blocking findings are all fixed, each with RED-then-GREEN tests:

- C1 Base64: replaced the hand-rolled encoder with `kotlin.io.encoding.Base64`; covered for
  credential byte lengths mod 3 = 0/1/2 plus UTF-8 and blank-username fallback.
- C2/I7 SSE timeouts: the event stream disables its own request and socket timeouts per request
  (OkHttp maps to `readTimeout(0)`/`writeTimeout(0)`, Darwin to an unbounded interval) while
  Android REST keeps the exact legacy policy — 15s connect, 120s read, 30s write and no overall
  call timeout; proven by capability tests and real-socket OkHttp behavior and parity tests.
- C3 reconnect: bounded by `RetryPolicy.maxAttempts` (default 10); attempt budget resets only after
  at least one delivered event; clean EOF is `StreamClosed`, distinct from `ConnectionRefused`;
  Retry-After parses delta-seconds and RFC 1123 HTTP-date and still consumes an attempt; fallback
  happens once and never for auth errors; cancellation never reconnects or emits synthetic errors.
- C4 no-throw construction: `TransportConfig` no longer throws; endpoints normalize with exact
  legacy `OpenCodeUrl` semantics (missing scheme becomes HTTP, trusted IPv4/IPv6 LAN classes) and a
  rejected endpoint surfaces as typed `TransportError.EndpointRejected`. A 39-case parameterized
  test proves accept/reject and normalized-string parity with legacy `OpenCodeUrl`.
- I1 coverage: fixtures under `shared/src/commonTest/resources/transport` (with embedded mirrors
  for Kotlin/Native and a JVM sync guard) plus the status/timeout/refused/TLS/cancellation,
  high-volume, redaction, diagnostics, parity and routing tests above.
- I2 classification: cause-chain walk preferring typed errors, Ktor common timeout types, per-
  platform adapters (Android JVM exceptions; Darwin `NSURLError` codes), then name heuristics;
  generic I/O is retryable `Network`. Darwin cases run on the CI simulator via `shared/src/iosTest`.
- I3 leaks: the stream uses `prepareGet().execute {}` so the call/body is released on fallback,
  non-2xx, EOF, error and cancellation.
- I4 diagnostics/API version: `ConnectionDiagnostics` fills host/port/scheme, error category and
  status, reconnect count, retry timestamp, last connected/event times, and termination reason;
  `health()` records `OpenCodeHealth.version` into diagnostics via `ApiVersionSink`.
- I5 redaction: centralized `TransportRedactor` scrubs JSON/quoted/single-quoted secrets,
  Basic/Bearer header values, and the transport's own literal credentials; sensitive-route
  suppression matches the legacy full-path check; snippets keep the legacy three-line/240-char
  shape and are restored on 5xx/other HTTP errors.
- I6 evidence: this file records executed local counts and gate results; PR #12 CI run IDs are
  recorded under `## CI verification`.
- M9: `SharedOpenCodeApi.decode` rethrows `CancellationException` before wrapping decode failures.
- M11: the lifecycle plan documents iOS ATS (effectively HTTPS-only, no ATS exception) and the
  Darwin no-custom-pinning limitation.
- Dead code: removed the unused `TransportConnection` DTO and the unused ContentNegotiation
  installs/dependencies; legacy OkHttp client and dependencies are fully retained for rollback.
- Final-review I-1: Android REST timeouts are exact legacy parity. Ktor's OkHttp engine maps a
  plugin `socketTimeoutMillis` to both OkHttp read and write timeouts and enforces
  `requestTimeoutMillis` as an overall cap, so read/write moved to the engine builder
  (120s/30s) and only the connect timeout stays in the plugin. Real-socket parity tests prove
  the finite read timeout, the independent write timeout, and the absence of an overall cap;
  the SSE per-request infinite override stays proven by the behavior tests.
- Final-review I-2: `AuthMaterial` variants and `TransportConfig` override `toString()` to
  redact passwords, tokens, keys and pins, with exact-output regression tests.
- Final-review M-1: diagnostics `hostOf` parses bracketed IPv6 hosts like `portOf`; covered by
  an exact IPv6 diagnostics test.
- Final-review M-2: the unused `io.ktor:ktor-sse` dependency is removed; this file no longer
  claims the framing artifact is used.
- Final-review M-3/M-4: the tautological and disjunctive diagnostics assertions are replaced
  with exact field assertions.
- Final-review M-5: `classifyChatError` now classifies the sealed `TransportError` hierarchy
  exhaustively, so typed Ktor failures map deterministically onto the existing user-facing
  categories (auth for 401/403, not-found, rate-limited, server, transient for
  timeout/refused/network/stream-closed, setup-required for a rejected endpoint, generic for
  TLS/parse/unknown/closed) instead of degrading to message matching when the flag flips;
  `OpenCodeApiException` behavior is unchanged. Covered by focused per-subtype tests in
  `ChatErrorPresentationTest`.
- Final-review M-6: the exact five-method routing table is observable through the immutable,
  secret-free `TransportRoutingSnapshot` (`OpenCodeTransportFeature.routingSnapshot`,
  `RemoteOpenCodeBackend.routingSnapshot`); covered for default legacy, global Ktor, per-profile
  debug override ignored in release, the exact method set, and absence of credentials/pins in
  `TransportRoutingSnapshotTest`.
- Final-review M-7: the untracked review notes file is removed before the final commit; no
  review/scratch files are staged.
- Final-review M-8: explicit idempotent close ownership for the Ktor stack:
  `KtorOpenCodeTransport` implements `CloseableTransport` (idempotent `close()` releases the
  owned `HttpClient`, new REST/stream requests fail with typed `TransportError.Closed` without
  touching the network, no reconnect after close, in-flight event collection is cancelled via
  tracked collector jobs, diagnostics distinguish `closed` from lifecycle `cancelled`);
  `SharedOpenCodeApi.close()` and `KtorOpenCodeApiClient.close()` propagate it and reject all
  five methods typed afterwards; `RemoteOpenCodeBackend.close()` closes exactly the slice client
  it created itself — an injected Ktor client stays owned by its injector and the legacy OkHttp
  client is never closed, so shared legacy clients neither leak nor close prematurely, and a
  slice never realized before close falls back to legacy instead of creating a client that would
  leak. Covered by `TransportCloseTest`, the `SharedOpenCodeApiTest` close tests,
  `KtorOpenCodeApiClientTest` close tests and `RemoteOpenCodeBackendCloseTest`.
- Boundary guards: the `Context` token in both boundary scripts is refined to the precise
  `android.content.Context` so the pure-common `kotlinx.coroutines.currentCoroutineContext` API
  is allowed; protection is unchanged because the `android.`/`androidx.` tokens already catch
  every Android import.

The final blocking pre-push review's two blocking findings and two actionable minors are fixed,
each with RED-then-GREEN tests:

- Pre-push I-1 (iOS TLS range off by 10x): `PlatformErrors.ios.kt` carried
  `TLS_HANDSHAKE_ERROR_RANGE = -984L..-980L`, matching no real Apple code, so raw SecureTransport
  failures in `NSURLErrorDomain` fell through to the retryable `TransportError.Unknown` and SSE
  would reconnect TLS handshake failures up to `maxAttempts`. Corrected to the authoritative
  `Security/SecBase.h` span `errSSLEarlyDataRejected = -9890` through `errSSLProtocol = -9800`
  (verified against the iPhoneOS 26.4 SDK header) and kept non-retryable. RED/GREEN via
  `DarwinErrorClassificationTest` cases for `errSSLProtocol` (-9800), `errSSLFatalAlert` (-9802),
  `errSSLXCertChainInvalid` (-9807), `errSSLPeerHandshakeFail` (-9824), the -9890/-9800
  boundaries, and out-of-range controls (-9799, -9891, `NSURLErrorBadURL`); local simulator
  execution remains environment-blocked, so these run on the CI simulator.
- Pre-push I-2 (close-vs-lazy-slice race): a request thread could read the open flag, `close()`
  could mark the backend closed while the lazy client was unrealized, and the request could then
  realize a Ktor client that was never closed and kept serving after close. Check, realization,
  ownership decision and close now happen under one lock in `RemoteOpenCodeBackend`, so close
  awaits an in-flight realization and releases it, or the getter sees the closed flag and never
  creates one. RED/GREEN via `RemoteOpenCodeBackendCloseRaceTest` (RED before the fix: "a leaked
  Ktor client served a request after close expected:<0> but was:<1>").
- Pre-push M-1 (unbounded stream-job list): completed collector jobs are pruned under the
  registration mutex when the next stream registers. RED/GREEN via
  `TransportStreamJobPruningTest` (RED before the fix: expected 1 tracked job, got 4).
- Pre-push M-2 (non-atomic close): `KtorOpenCodeTransport.close()` now uses a `tryLock` guard so
  exactly one winner performs the release, making idempotency structural rather than reliant on
  the client's own CAS-guarded close. Covered by the sequential and gate-aligned concurrent
  release-count cases in `TransportCloseTest`.

## Local verification

Executed on this branch (macOS, JDK 17, Gradle 8.9):

- `python3 scripts/check_shared_common_bounds.py` — passes.
- `python3 scripts/check_agent_backend_boundaries.py` — passes.
- `./gradlew :shared:testDebugUnitTest` — 226 tests, 0 failures, 0 errors.
- `./gradlew :app:testDebugUnitTest` — 629 tests, 0 failures, 0 errors.
- `./gradlew spotlessCheck` — passes (after `spotlessApply`).
- `./gradlew detekt` — passes (root `:detekt` is NO-SOURCE, matching prior CI runs).
- `./gradlew :app:assembleDebug` — debug APK builds.
- `./gradlew :app:lintDebug` — passes.
- `./gradlew :shared:linkDebugFrameworkIosX64 :shared:linkDebugFrameworkIosArm64
  :shared:linkDebugFrameworkIosSimulatorArm64` — all three links pass.
- `./gradlew :shared:compileTestKotlinIosX64 :shared:compileTestKotlinIosSimulatorArm64` and
  `:shared:linkDebugTestIosSimulatorArm64` — Kotlin/Native test sources compile and the test binary
  links.
- `./gradlew :shared:iosSimulatorArm64Test` — attempted, environment-blocked locally: Xcode 26.4
  reports "Xcode does not support simulator tests for ios_simulator_arm64. Check that requested SDK
  is installed." Local `simctl create` also fails (device stuck in creation state). The Darwin
  classification tests therefore execute on the GitHub-hosted CI simulator, not locally. No local
  Native execution is claimed.

## CI verification

- PR #10 Android CI run `30751265887` passed static analysis, lint, and test-and-build.
- PR #10 commitlint run `30751265906` passed.
- PR #10 iOS and KMP CI run `30751265930` passed in 10m10s:
  - shared Android/JVM tests passed;
  - all three Apple framework links passed;
  - Xcode project regeneration and property-list validation passed;
  - unsigned iOS Simulator app build passed;
  - Kotlin/Native Simulator tests executed and passed on the GitHub-hosted temporary Simulator.
- PR #11 Android CI run `30753843352` passed static analysis, lint, shared tests, Android tests and debug APK build.
- PR #11 commitlint run `30753843361` passed.
- PR #11 iOS and KMP CI run `30753843365` passed in 11m35s:
  - 86 shared tests passed on the JVM;
  - all three Apple framework links passed;
  - Xcode project regeneration, property-list validation and unsigned iOS Simulator app build passed;
  - 86 Kotlin/Native tests executed and passed on the GitHub-hosted temporary Simulator.
- PR #12 Android CI run `30838564645` (initial) failed only in `OkHttpEngineRestTimeoutParityTest`:
  the test's 2 MiB body fit the Linux CI kernel's autotuned TCP buffers, so the finite write
  timeout never fired. No production timeout code was involved.
- Linux CI stabilization: fix commit `46103a1` pins the accepted socket's `SO_RCVBUF` to 8 KiB and
  grows the parity body to 16 MiB so the write path must block and the write timeout fires
  deterministically on Linux, without changing any production timeout code. The targeted
  write-timeout test then passed 10 consecutive local reruns.
- PR #12 Android CI run `30859906163` (final, head `46103a1`) passed static-analysis, lint, shared
  tests, Android tests and debug APK build.
- PR #12 commitlint run `30859906175` passed.
- PR #12 iOS and KMP CI run `30859906159` (final) passed:
  - shared JVM tests passed;
  - all three Apple framework links passed;
  - Xcode project regeneration and property-list validation passed;
  - unsigned iOS Simulator app build passed;
  - Kotlin/Native Simulator tests executed and passed on the GitHub-hosted temporary Simulator.
- Both boundary guards and the shared contract tests are wired into `android.yml` and `ios.yml`,
  so CI executes them.

## Unverified runtime and device behavior

- OpenCode local runtime: compiled and JVM tests passed; live chat, permission, question and persistence lifecycle behavior is unverified.
- Claude Code local runtime: compiled and JVM tests passed; live runtime behavior is unverified.
- Antigravity local runtime: compiled and JVM tests passed; live runtime behavior is unverified.
- Live OpenCode server over Ktor (real network, real SSE keepalive/reconnect) is unverified; the
  transport is covered by MockEngine/MockWebServer contract tests only.
- Android physical-device behavior: not tested.
- Android local PRoot install/start/update/rollback/recovery and foreground-service smoke behavior: not physically tested; the Issue #4 facade is function-injected and delegates to existing owners.
- Android UI behavior: not physically tested.
- iOS app UI launch and interaction: not tested.
- iOS physical-device behavior: not tested. iOS cleartext-LAN HTTP is blocked by ATS (documented);
  iOS pinning is not implemented in this slice (documented).
- No claim is made here about live runtime or UI behavior on OpenCode, Claude Code, Antigravity, Android or iOS.

## Verification still required

- Merge PR #12 (all CI runs green at head `46103a1`).
- Android physical smoke and regression testing.
- iOS app launch and interaction on a usable Simulator.
- iOS physical-device build, signing and launch.
- iOS Remote contract and end-to-end tests.
- Live OpenCode server validation of SSE keepalive/reconnect and REST behavior.
- Android foreground/background lifecycle owner integration test (fake callbacks around a TestScope).
- VM Phase 0 measurements on physical iPhone/iPad.
- Authoritative legal review for bundled runtimes and VM components.
- Play signing/update-path verification.
- Apple Team, Bundle ID and provisioning verification.

## Next exact task

1. Merge PR #12.
2. Update `origin/main` (`git fetch origin && git pull --ff-only origin main` in the main tree).
3. Clean this worktree: `git worktree remove` this path and delete the `feat/smacode-ktor-client`
   branch.
4. Create `feat/smacode-sqldelight` for Issue #6: `feat: add SQLDelight with non-destructive Room
   migration`, on a fresh branch based on the updated `origin/main`. It owns the data and secret
   stores (Keystore/Keychain) and must not be mixed into this transport branch.

## VM PoC verification

Not performed. Status: `UNVERIFIED`.

## Known risks

- Kotlin 2.0.21 reports local Xcode 26.4 as newer than its maximum tested Xcode 16.0.
- The local CoreSimulator data-directory redirection prevents Simulator device selection and creation.
- Debug Compose frameworks are large and are not representative of optimized release/App Store size.
- Monolithic settings repository.
- Path-only workspace model.
- `OpenCodeBackend` represents multiple agent families.
- Room schema export is disabled.
- VM and CLI redistribution are unresolved.
- App Store background execution and VM restrictions.
- Inherited Android build warnings.
- Physical-device regression remains outstanding.

## Decisions made

- Retain Android `applicationId`, namespace, Kotlin packages and compatibility identifiers.
- Use one minimally sized `shared` module rather than early module proliferation.
- Allow `androidx.compose.*` in `commonMain` because it is the Compose Multiplatform API, while rejecting Android-only imports.
- Keep existing Android UI and runtime adapters in `app` while moving pure models and parsers to `commonMain`.
- Expose capabilities rather than branching shared UI on OS names.
- Use a static `SmaCodeShared` framework for the iOS shell.
- Generate the Xcode project from XcodeGen and verify deterministic output.
- Treat `com.yugahashimoto.smacode` as a provisional unsigned build identifier until Apple availability and Team configuration are verified.
- Keep iOS VM code and binaries absent from the initial app target.
- Use GitHub-hosted macOS CI for Simulator creation and Kotlin/Native execution while the local redirected Simulator store is unusable.
