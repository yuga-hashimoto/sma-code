# SmaCode Issue #5: Shared Ktor REST and SSE Transport

## Objective and constraints

Implement GitHub Issue #5 on `feat/smacode-ktor-client` according to ADR 0002 and migration-plan Phase 4:

- Put the REST, JSON, SSE, authentication, timeout, retry, reconnect, cancellation, error, API-version, diagnostics, and redaction contracts in `shared`.
- Use Ktor's OkHttp engine on Android and Darwin engine on iOS.
- Keep the existing Android `OpenCodeApiClient` OkHttp implementation and `RemoteOpenCodeBackend` usable until contract parity is recorded.
- Migrate only health, sessions, get-session, create-session, and events in the first vertical slice. Every other endpoint remains on the legacy client.
- Do not perform Phase 5 storage work. `feat/smacode-sqldelight` is the exact next branch for data and secret stores.
- Never enable cleartext outside the existing explicit trusted-LAN policy, and never install a trust-all TLS manager or hostname verifier.

The current baseline is 86 shared tests (79 baseline plus 7 Issue #4 tests) and 540 app tests (531 baseline plus 9 Issue #4 tests). The plan must preserve the Issue #4 `AgentBackend`/`AgentDriver`/`RuntimeHost` contracts in `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/agent/RuntimeHost.kt`; the transport is an implementation detail below those contracts, not a replacement for them.

## Existing behavior to preserve

The implementation must first characterize and then match:

- `app/src/main/java/com/yugahashimoto/andcode/core/api/OpenCodeApiClient.kt`: official paths, query encoding, JSON shapes, Basic `Authorization`, 15-second connect/120-second read/30-second write timeouts, provider-auth six-minute timeout, 204/empty-body handling, error-body suppression for auth/provider-auth, global-event fallback to instance `/event` on 400/404/405/501, exponential SSE retry capped at 15 seconds, cancellation via `Call.cancel()`, and a 512-event buffer.
- `app/src/main/java/com/yugahashimoto/andcode/runtime/remote/RemoteOpenCodeBackend.kt`: delegation and `Flow<OpenCodeEvent>` behavior. The first adapter must continue to satisfy all callers that currently use this backend.
- `app/src/main/java/com/yugahashimoto/andcode/data/connection/ConnectionProfile.kt`: `baseUrl`, username default `opencode`, optional password, explicit `allowInsecureLan`, optional `pinSha256`, redacted `toString`, and existing encrypted-preferences serialization. Do not change persisted keys or move the secret store in this issue.
- `app/src/main/java/com/yugahashimoto/andcode/core/security/OpenCodeUrl.kt`: normalize a missing scheme to HTTP, allow HTTP only for localhost, `.local`, loopback, RFC1918, link-local, and Tailscale addresses, and reject other cleartext endpoints. The common transport must receive a validated normalized URL and must not weaken this rule.
- `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/core/api/OpenCodeApiModels.kt` and `OpenCodeEventParser.kt`: retain serialized names, unknown-key tolerance, global-event envelope directory propagation, permission/question/tool/session-idle/error mappings, and unknown-event preservation.

Existing tests to use as characterization/parity fixtures are `app/src/test/java/com/yugahashimoto/andcode/core/api/OpenCodeApiClientTest.kt`, `ChatStreamDecodingTest.kt`, `OpenCodeEventParserTest.kt`, `OpenCodeApiModelsTest.kt`, `app/src/test/java/com/yugahashimoto/andcode/runtime/remote/RemoteOpenCodeBackendTest.kt`, `ConnectionProfileTest.kt`, and `OpenCodeUrlTest.kt`.

## Dependency and source-set layout

Use versions compatible with the repository's Kotlin 2.0.21, Gradle 8.9, Java 17, and kotlinx.serialization 1.7.3 toolchain. Pin all Ktor artifacts to **3.0.3** and add these exact dependencies to `shared/build.gradle.kts`:

```kotlin
commonMain.dependencies {
    implementation("io.ktor:ktor-client-core:3.0.3")
    implementation("io.ktor:ktor-client-content-negotiation:3.0.3")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.0.3")
    implementation("io.ktor:ktor-client-sse:3.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
}

commonTest.dependencies {
    implementation("io.ktor:ktor-client-mock:3.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}

androidMain.dependencies {
    implementation("io.ktor:ktor-client-okhttp:3.0.3")
}

iosMain.dependencies {
    implementation("io.ktor:ktor-client-darwin:3.0.3")
}
```

Keep `kotlinx-serialization-json:1.7.3`, Koin, and Compose dependencies unchanged. Do not add Ktor dependencies to `app`; the legacy OkHttp dependencies remain there for rollback and the unmigrated endpoints. Add MockWebServer parity tests in `app/src/test` only where the legacy client needs comparison; all protocol and transport contract tests belong in `shared/src/commonTest` and run through `MockEngine`.

Create the following source layout:

- `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/transport/TransportConfig.kt`: validated endpoint, auth material/provider boundary, timeout policy, retry policy, API-version policy, and redaction policy.
- `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/transport/Transport.kt`: engine-independent `RestTransport`, `SseTransport`, `SseEvent`, `TransportError`, `TransportResult`/response metadata, `ConnectionDiagnostics`, and cancellation semantics.
- `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/transport/KtorOpenCodeTransport.kt`: Ktor request construction, JSON negotiation, status mapping, response parsing, SSE decoding, retry/reconnect, and diagnostics. It must depend only on common Ktor APIs.
- `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/core/api/SharedOpenCodeApi.kt`: typed first-slice health/session/event API that uses the transport and existing common models/parser.
- `shared/src/androidMain/kotlin/com/yugahashimoto/andcode/transport/PlatformHttpClient.android.kt`: `HttpClient(OkHttp)` with normal certificate validation and profile pinning.
- `shared/src/iosMain/kotlin/com/yugahashimoto/andcode/transport/PlatformHttpClient.ios.kt`: `HttpClient(Darwin)` with ATS-compatible HTTPS and normal Apple trust evaluation. Document only narrow, per-profile ATS exceptions for explicitly allowed trusted LAN HTTP.
- `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/transport/...`: all MockEngine tests and deterministic policy tests.
- `app/src/main/java/com/yugahashimoto/andcode/core/api/KtorOpenCodeApiClient.kt`: Android adapter from the existing `ConnectionProfile` and secret source to the common client.
- `app/src/main/java/com/yugahashimoto/andcode/runtime/remote/RemoteOpenCodeBackend.kt`: inject/select the first-slice client without changing the `OpenCodeBackend` surface.

If the common transport needs connection-profile data, introduce a small common `TransportConnection` DTO with normalized URL, auth scheme/reference, insecure-LAN decision, and optional pin. Map the current app `ConnectionProfile` into it; do not copy a raw password into logs, diagnostics, persisted common models, or a new database. The later secret-store branch may replace the adapter's raw-password source with an opaque secret reference.

## Contracts

### Requests, responses, and JSON

- Resolve only relative API paths against the normalized base URL; preserve the current trailing-slash and percent-encoding behavior.
- Set `Accept: application/json` for REST and `Accept: text/event-stream` plus `Cache-Control: no-cache` for SSE.
- Set `Content-Type: application/json; charset=utf-8` for JSON bodies; serialize with the existing lenient, `ignoreUnknownKeys`, `encodeDefaults` `Json` instance.
- Expose typed methods for `health`, `sessions(directory)`, `session(id)`, `createSession(title, directory)`, and `events()`. `createSession` sends only a nonblank title and preserves the directory query.
- Treat every 2xx as success. Decode the expected body for 200/201/202; permit an empty body for endpoints whose legacy contract returns `204` or an empty success body; never turn a malformed nonempty body into a successful default value.
- Preserve `OpenCodeHealth.version` as the server API/version signal. Unknown version formats are retained as strings. Add an `ApiVersionPolicy` that records observed version and capabilities, does not reject a newer server by default, and only gates known incompatible endpoint behavior with an explicit diagnostic.

### Authentication and redaction

- Initially support the current Basic auth behavior (`username.ifBlank { "opencode" }`, password only when nonblank); keep auth construction in one common interceptor/request builder.
- Model auth as `AuthMaterial.Basic`/future bearer or API-key variants so iOS does not depend on the Android profile class. The adapter obtains the secret from the current profile for this issue; Phase 5 moves retrieval to Keystore/Keychain-backed `SecretStore`.
- Never log `Authorization`, `Cookie`, API-key, OAuth, proxy-auth, or equivalent secret headers. Redact values in request/response diagnostic objects before they leave the transport. Redact passwords, tokens, query strings, prompt/body content, and user-home paths where possible.
- `ConnectionProfile.toString()` remains redacted. Error snippets must suppress bodies for 401/403 and provider-auth routes, bound all other snippets to 240 characters, and pass through a centralized redactor before logging.
- Add tests proving the literal Basic credential and provider/API key never occur in logs, exception messages, diagnostics, SSE fixture output, or request debug snapshots.

### HTTP status and failure mapping

Define stable typed errors, preserving `statusCode`, safe message, request operation, and optional `retryAfter` without retaining sensitive body content:

| Response/failure | Required mapping | Retry |
|---|---|---|
| 2xx | success; parse expected JSON or allowed empty body | no |
| 400 | `TransportError.BadRequest` | no; except SSE global-event capability fallback to `/event` |
| 401 | `TransportError.Unauthorized` | no |
| 403 | `TransportError.Forbidden` | no |
| 404 | `TransportError.NotFound` | no; except SSE global-event capability fallback |
| 409 | `TransportError.Conflict` | no |
| 429 | `TransportError.RateLimited(retryAfter)` | REST no automatic retry; SSE reconnect only after policy delay and server hint |
| 500 | `TransportError.Server(500)` | retry only for SSE, bounded by policy |
| other 4xx/5xx | `TransportError.Http(status)` | SSE retries only for transient 5xx/429 |
| malformed JSON or required SSE data | `TransportError.Parse` with cause type, never raw secret body | no for REST; terminate current SSE attempt and apply reconnect policy only if the stream itself is retryable |
| Ktor connect/read/write timeout | `TransportError.Timeout(phase)` | no for REST; bounded SSE reconnect |
| `ConnectException`, `UnresolvedAddressException`, refused socket | `TransportError.ConnectionRefused` | bounded SSE reconnect |
| `SSLException`, certificate pin/trust failure, hostname failure | `TransportError.Tls` | never automatic retry; surface trust/pin diagnostics without certificate secrets |
| coroutine cancellation | propagate `CancellationException` unchanged | never convert to an application error or reconnect |

The status mapper must be common-testable from synthetic responses and platform exception adapters must normalize Android/iOS Ktor causes into these categories.

### SSE, ordering, backpressure, and cancellation

- Use Ktor SSE framing semantics but retain OpenCode's current parser: concatenate consecutive `data:` lines with `\n`, dispatch on a blank line, flush a final unterminated event at EOF, ignore comments/unknown fields, and parse the JSON envelope with `OpenCodeEventParser`.
- Start on `GET /global/event`; if the server responds 400, 404, 405, or 501, record unsupported-global capability and retry once using `/event`. Do not fall back for auth, TLS, or arbitrary server errors.
- Expose a cold `Flow<OpenCodeEvent>` with one collector-owned connection. Preserve source order; no parallel event parsing, reordering, deduplication, or replay unless an explicit server event ID is later added.
- Use a bounded channel of 512 events with `BufferOverflow.SUSPEND` so high-volume streams apply backpressure instead of unbounded memory growth or silent drops. Document that the reader suspends when the consumer is slower than the producer.
- On collector cancellation or scope cancellation, cancel/close the Ktor response body and underlying call promptly; cancellation must not trigger retry or emit a synthetic error.
- Reconnect only after unexpected EOF, connection refusal, timeout, transient parse/stream termination, 429, or 5xx. Use `500ms * 2^attempt`, capped at 15 seconds, honor a valid `Retry-After` where present, reset the attempt counter after a successful open and at least one delivered event, and stop on nonretryable errors.
- Expose reconnect attempt, last successful connection time, last event time, selected stream path, and termination reason through diagnostics without event payloads or credentials.

### Lifecycle and diagnostics

`ConnectionDiagnostics` must contain endpoint host/port and scheme only after redaction, current transport/engine, auth scheme (not secret), normalized API version, stream path/state, last safe error category/status, reconnect count, retry timestamp, and cancellation/foreground state. It must never contain an `Authorization` value, password, token, prompt, raw response body, or full URL query.

The shared flow must be lifecycle-neutral. The Android/iOS owner observes application lifecycle and cancels/restarts the collection scope:

- Android test plan: fake foreground/background callbacks around a `TestScope`; background cancellation closes the stream, foreground creates one new collector, reconnects once, does not duplicate events, and preserves pending question/permission recovery through the existing REST endpoints.
- iOS test plan: exercise `sceneDidEnterBackground`/`sceneWillEnterForeground` through the shared framework-facing lifecycle adapter; verify Darwin task cancellation, no reconnect while suspended, one foreground reconnect, and no duplicate subscription after repeated transitions.
- Both platforms: verify an active prompt can be aborted, stream cancellation reaches the engine, background disconnect does not call the abort endpoint, and diagnostics distinguish intentional lifecycle cancellation from network failure.

## First vertical slice and integration

1. Add the common transport and typed first-slice API with no app caller changes; prove it with `MockEngine`.
2. Add `KtorOpenCodeApiClient` and a feature-controlled client factory in `app`. The flag must choose `legacy-okhttp` by default and allow `ktor` for the first slice, with a per-profile override only in debug/internal builds.
3. Update `RemoteOpenCodeBackend` and the health/session/event callers to use the selected client for only five operations. `messages`, prompt/abort, permission/question, providers/auth, files, VCS, MCP, config, commands, and all remaining methods stay on `OpenCodeApiClient` until later parity slices.
4. For mixed mode, keep one explicit routing table rather than scattering flag checks. It must be visible in diagnostics and make rollback a configuration change, not a data migration.
5. Record legacy-vs-Ktor request, response, error, and event equivalence before enabling Ktor by default. Keep the legacy implementation and all OkHttp dependencies through the follow-up removal PR.

Feature-flag rollback criteria: any contract mismatch, uncategorized exception, event loss/reorder, duplicate reconnect, TLS regression, or Android/iOS build regression immediately flips the default back to legacy; no cleartext or trust-all workaround is permitted. Rollback must leave persisted profiles, sessions, and secrets untouched.

## TDD implementation sequence

Each item is a RED/GREEN/REFACTOR task with the named test added before production code:

1. **RED:** common dependency/source-set compile test and `MockEngine` request capture for health/auth/path/query; **GREEN:** add Ktor client factory, JSON plugin, and Basic auth; **REFACTOR:** centralize request construction and redaction.
2. **RED:** status matrix tests for 2xx, 400, 401, 403, 404, 409, 429, 500 plus empty success bodies; **GREEN:** typed status mapper and safe error formatting; **REFACTOR:** make all mappings exhaustive and platform independent.
3. **RED:** parse-error, timeout, refused-connection, and TLS-failure tests; **GREEN:** exception normalization; **REFACTOR:** preserve cancellation and remove sensitive causes/bodies from public messages.
4. **RED:** SSE fixtures for permission, question, tool (`message.part.updated`/tool state), idle, error, abort-related stream closure, and global envelope directory; **GREEN:** frame decoder plus existing `OpenCodeEventParser`; **REFACTOR:** keep parsing sequential and unknown events lossless.
5. **RED:** disconnect/reconnect fixtures with EOF, 429/Retry-After, 500, global-event 404 fallback, nonretryable 401, and cancellation; **GREEN:** bounded exponential reconnect state machine; **REFACTOR:** deterministic injected clock/delay and diagnostics.
6. **RED:** high-volume ordered fixture of at least 2,000 events with a deliberately slow collector; **GREEN:** 512-capacity suspending buffer and ordering assertions; **REFACTOR:** prove no drop, duplicate, reorder, or unbounded queue.
7. **RED:** parity tests run the same first-slice cases through legacy MockWebServer and Ktor MockEngine; **GREEN:** adapter equivalence; **REFACTOR:** document intentional engine differences only where Ktor/OS semantics require it.
8. **RED:** Android and iOS lifecycle fake tests; **GREEN:** platform collection owner and feature-flag routing; **REFACTOR:** diagnostics and cleanup idempotency.

Required common fixture files should live under `shared/src/commonTest/resources/transport/`: `health.json`, `sessions.json`, `session.json`, `sse-permission.sse`, `sse-question.sse`, `sse-tool.sse`, `sse-idle.sse`, `sse-error.sse`, `sse-abort.sse`, `sse-disconnect-first.sse`, `sse-high-volume.sse`, and JSON/error bodies for each status. Fixtures contain fake credentials only and tests assert they never escape redaction.

## Verification and gates

Update `docs/architecture/smacode/STATUS.md` with implementation status, test counts, exact Gradle commands, CI run links/IDs, and Android/iOS classification. Required local/CI gates are:

- `./gradlew :shared:testDebugUnitTest` including common MockEngine and Android/JVM tests.
- `./gradlew :app:testDebugUnitTest` including legacy/Ktor parity and adapter tests.
- `./gradlew :app:lintDebug`, `./gradlew detekt`, and `./gradlew spotlessCheck`.
- `./gradlew :shared:linkDebugFrameworkIosX64 :shared:linkDebugFrameworkIosArm64 :shared:linkDebugFrameworkIosSimulatorArm64`.
- `./gradlew :shared:iosSimulatorArm64Test --device "$DEVICE_UDID"` on a usable macOS/iOS Simulator, plus unsigned iOS app build and Xcode project regeneration from `.github/workflows/ios.yml`.
- Android debug APK/test gate from `.github/workflows/android.yml`; use the existing opt-in `build-apk` label workflow only when an APK artifact is needed.
- Full regression must report at least the 86 shared and 540 app baseline tests, plus the new transport tests, with no baseline reduction.
- Manual/fixture security gate: HTTPS default, explicit trusted-LAN HTTP only, normal certificate/hostname validation, optional SHA-256 pinning for HTTPS, no trust-all TLS, no authorization/secret leakage, and no secret in diagnostics.

After each vertical slice, run Android regression and iOS framework/simulator gates. Live OpenCode, physical Android, and physical iOS behavior remain explicitly classified as unverified unless tested; do not claim device coverage from simulator runs.

## Status, PR, CI, and merge workflow

1. Implement on the current `feat/smacode-ktor-client` branch and commit only source/build/test/docs changes belonging to Issue #5. Do not create another branch or worktree for this plan or implementation.
2. In the implementation PR, include the migration flag state, legacy rollback procedure, exact test counts, Android/iOS command output, security review, and the legacy-vs-Ktor parity matrix.
3. Update `STATUS.md` before requesting review, including any environment-blocked iOS simulator result rather than substituting an unverified claim.
4. Open the PR against `main`; inspect Android CI, iOS/KMP CI, commitlint, static analysis, lint, shared tests, app tests/build, Apple framework links, unsigned iOS build, and simulator tests. Wait for all required checks to pass.
5. If CI fails, fix on this branch and rerun; do not delete legacy transport to make a gate pass. Merge only after CI is green and parity/rollback evidence is recorded.
6. The next exact data/secret-store task is branch **`feat/smacode-sqldelight`**. It may replace profile secret retrieval with Android Keystore/iOS Keychain and must not be mixed into this transport PR.

## Completion checklist

- [ ] Ktor 3.0.3 dependencies are in the specified `shared` source sets and both engines compile.
- [ ] Common REST/SSE/auth/error/version/diagnostic contracts are engine independent and MockEngine tested.
- [ ] All required HTTP/network/TLS status mappings are covered.
- [ ] All required SSE fixtures, reconnect/cancellation/backpressure/order cases are covered.
- [ ] Authorization and secret redaction tests pass.
- [ ] Android OkHttp and iOS Darwin lifecycle test plans are implemented or explicitly classified by platform.
- [ ] Only health/sessions/session/create/events use Ktor in the first slice; all other endpoints remain legacy.
- [ ] Feature flag rollback keeps legacy OkHttp and persisted data intact.
- [ ] 86 shared/540 app baseline counts are preserved and new counts recorded.
- [ ] `STATUS.md`, PR evidence, CI results, and merge notes are complete.
