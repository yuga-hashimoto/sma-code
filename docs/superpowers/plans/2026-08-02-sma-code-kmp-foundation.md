# SmaCode KMP foundation implementation plan

## Goal

Add the smallest useful Kotlin Multiplatform and Compose Multiplatform boundary that the existing Android app can consume, plus an unsigned iOS SwiftUI shell, without moving production features or changing compatibility-sensitive Android identifiers.

## Pinned stack

- Gradle 8.9
- Kotlin 2.0.21
- AGP 8.5.2
- Compose Multiplatform 1.7.3
- Koin 4.0.1
- Xcode 26.4.1 for local build verification
- XcodeGen 2.46.0 for deterministic Xcode project generation

## Constraints

- Retain Android `applicationId`, namespace, Kotlin packages, signing identifiers, storage names, intent actions, notification channels and runtime paths.
- Do not move Room, OkHttp, PRoot, runtime controllers or production screens.
- Do not add QEMU, UTM, Linux images or local VM binaries to the iOS app target.
- Reject Android-only imports from `commonMain`. `androidx.compose.*` is allowed because it is the Compose Multiplatform API.
- All verification claims must distinguish build, unit test, Simulator execution and physical-device testing.

## Task 1 — executable foundation contract

- [x] Add `scripts/check_kmp_foundation.py`.
- [x] Run it before implementation and confirm the expected RED failure.
- [x] Validate modules, targets, common boundaries, iOS shell, CI and Android compatibility invariants.

## Task 2 — minimal `shared` module

- [x] Add `shared` with Android, `iosX64`, `iosArm64` and `iosSimulatorArm64`.
- [x] Add common Compose runtime, Foundation, Material 3, resources and Koin.
- [x] Move only pure `ProductIdentity` to `commonMain` while retaining its inherited package.
- [x] Add `RuntimeFeatureFlags` expect/actual capabilities with iOS VM disabled.
- [x] Add a minimal common theme/shell and 2 common tests.
- [x] Make the existing Android `app` consume `:shared`.

## Task 3 — reproducible iOS app shell

- [x] Add `iosApp/project.yml` as canonical XcodeGen input.
- [x] Commit the deterministically generated `SmaCode.xcodeproj`.
- [x] Add a SwiftUI `@main` shell that hosts `MainViewController` from `SmaCodeShared`.
- [x] Add an Xcode pre-build script for `:shared:embedAndSignAppleFrameworkForXcode`.
- [x] Use provisional unsigned `com.yugahashimoto.smacode` without claiming Apple registration.
- [x] Keep all VM code and binaries absent.

## Task 4 — CI

- [x] Extend Android CI with the KMP contract check and `:shared:testDebugUnitTest`.
- [x] Add a macOS workflow for common tests, three Apple framework links, XcodeGen determinism, `plutil`, an unsigned iOS Simulator build and Kotlin/Native test execution.
- [x] Create and delete a temporary Simulator in CI and pass its UDID via the Gradle `--device` option.

## Task 5 — verification and handoff

- [x] Run bootstrap and KMP contract checks.
- [x] Validate Python, workflow YAML and `Info.plist`.
- [x] Verify XcodeGen regeneration is byte-identical.
- [x] Run 570 existing Android JVM tests and 2 shared JVM tests.
- [x] Run Android debug/release assemble, lint, detekt and Spotless.
- [x] Link `iosX64`, `iosArm64` and `iosSimulatorArm64` frameworks.
- [x] Build an unsigned generic iOS Simulator app for arm64 and x86_64.
- [x] Record the local CoreSimulator store blocker without moving or deleting user data.
- [ ] Commit, push, create the Issue #2 PR, inspect Android/macOS CI, fix real failures, self-review and update `STATUS.md`.
