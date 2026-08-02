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
- Issue #4 implementation, independent-review hardening, PR #11, and initial CI are complete; merge is pending the docs-only CI rerun.
- Issue #4 title: `SmaCode Issue #4: Agent Backend and Runtime Host Adapters`.
- Issue #4 merge state: not merged; implementation and hardening commits are `106840e`, `2537fd6`, `ca7efc3`, `29fb7da`, `e9e8fd9`, `4de7317`, and `9f57a77`.
- Issue #5 transport implementation is in progress on this branch. Ktor 3.0.3 shared transport
  defaults to legacy OkHttp through `OpenCodeTransportFeature`; only health, sessions, session
  lookup/create, and events are routable through Ktor.
- Ktor 3.0.3 does not publish `io.ktor:ktor-client-sse`; the published `io.ktor:ktor-sse:3.0.3`
  framing artifact is used with common response-channel decoding.
- Latest implementation commit: `9f57a77` (`test: cover all legacy workspace locations`).
- Branch base: merged PR #10 commit `7bd2a3b`.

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
  - state: open, mergeable and clean before this status-only update
  - independent final review after hardening: Critical 0, Important 0, Minor 0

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

The 79-test shared baseline remains green; Issue #4 now has 7 contract tests for a total of 86 shared JVM tests. Android tests are 540 total, including review regression coverage.

Issue #5 adds four transport contract tests for request/auth capture, HTTP status mapping, SSE
framing, and global-event fallback. The expected local totals are 90 shared and 540 app tests;
the historical baseline remains 86 shared and 540 app tests.

## Local verification

- `scripts/check_shared_common_bounds.py` boundary guard exists and passes.
- `scripts/check_agent_backend_boundaries.py` boundary guard exists and passes.
- Android debug build passes.
- Android lint passes.
- Spotless passes.
- detekt passes.
- App JVM tests: 540 passed (531 baseline + 9 Issue #4 review tests).
- Shared JVM tests: 86 passed (79 baseline + 7 Issue #4 tests).
- `iosX64` debug framework link passes.
- `iosArm64` debug framework link passes.
- `iosSimulatorArm64` debug framework link passes.
- Kotlin/Native test sources compile and the test binary links locally.
- `:shared:iosSimulatorArm64Test` was attempted but is environment-blocked: Xcode 26.4 reports that
  simulator tests for `ios_simulator_arm64` are unsupported because the requested SDK is unavailable.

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
- This status-only update requires its CI rerun before merge.

## Unverified runtime and device behavior

- OpenCode local runtime: compiled and JVM tests passed; live chat, permission, question and persistence lifecycle behavior is unverified.
- Claude Code local runtime: compiled and JVM tests passed; live runtime behavior is unverified.
- Antigravity local runtime: compiled and JVM tests passed; live runtime behavior is unverified.
- Android physical-device behavior: not tested.
- Android local PRoot install/start/update/rollback/recovery and foreground-service smoke behavior: not physically tested; the Issue #4 facade is function-injected and delegates to existing owners.
- Android UI behavior: not physically tested.
- iOS app UI launch and interaction: not tested.
- iOS physical-device behavior: not tested.
- No claim is made here about live runtime or UI behavior on OpenCode, Claude Code, Antigravity, Android or iOS.

## Verification still required

- Confirm the status-only PR #11 CI rerun remains green and merge PR #11.
- Android physical smoke and regression testing.
- iOS app launch and interaction on a usable Simulator.
- iOS physical-device build, signing and launch.
- iOS Remote contract and end-to-end tests.
- VM Phase 0 measurements on physical iPhone/iPad.
- Authoritative legal review for bundled runtimes and VM components.
- Play signing/update-path verification.
- Apple Team, Bundle ID and provisioning verification.
- Issue #5 full transport/app gates, lifecycle tests, parity matrix, and CI run IDs.

## Next exact task

Confirm the status-only PR #11 CI rerun, merge PR #11, update `origin/main`, then create fresh `feat/smacode-ktor-client` for Issue #5.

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
