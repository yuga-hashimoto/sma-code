# SmaCode cross-platform migration status

## Repository

- SmaCode: `https://github.com/yuga-hashimoto/sma-code` (public)
- Upstream AndCode: `https://github.com/yuga-hashimoto/and-code`
- Inherited Git history and 49 tag names are preserved.
- `origin` points to SmaCode; `upstream` points to AndCode.
- No SmaCode migration commit has been pushed to `upstream`.

## Current branch

`feat/smacode-kmp-foundation`

## Latest commit

Latest local commit: `29fc0d2` (`docs: record SmaCode KMP foundation verification`). The latest implementation commit is `bda1391` and the branch base is merged bootstrap commit `75f6886efed978971342a573360d3a8590904255`.

## Pull requests

- PR #1: `https://github.com/yuga-hashimoto/sma-code/pull/1`
- State: merged
- Merge commit: `75f6886efed978971342a573360d3a8590904255`
- Current KMP foundation PR: not yet created at this snapshot

## Completed

- independent public repository creation with history and tags preserved;
- origin/upstream safety and isolated worktree workflow;
- bootstrap architecture, feasibility, licensing, security and App Store documents;
- compatibility-safe SmaCode branding;
- bootstrap PR #1 self-review, all CI checks and merge;
- one `shared` Kotlin Multiplatform module;
- Kotlin targets: Android, `iosX64`, `iosArm64` and `iosSimulatorArm64`;
- Compose Multiplatform runtime, Foundation, Material 3 and resources foundation;
- common Koin module and platform capability feature flags;
- `ProductIdentity` moved to `commonMain` without changing its inherited Kotlin package;
- existing Android app consumes `:shared`;
- SwiftUI iOS shell hosts the Compose `UIViewController`;
- Xcode project generated reproducibly from `iosApp/project.yml`;
- provisional unsigned build bundle identifier `com.yugahashimoto.smacode`;
- VM support remains absent and compile-time excluded from the iOS shell;
- Android CI extended with KMP structure checks and shared tests;
- macOS iOS/KMP CI added for shared tests, Apple framework links, Xcode project reproducibility, unsigned app build and Kotlin/Native simulator tests.

## Local verification

- SmaCode bootstrap integrity check: passed;
- KMP foundation structure/compatibility check: passed;
- all GitHub Actions YAML files parsed successfully;
- XcodeGen regeneration produced an identical `project.pbxproj`;
- `Info.plist` validation: passed;
- Android app JVM tests: 570 tests across 88 suites, 0 failures, 0 errors, 0 skipped;
- shared Android/JVM tests: 2 tests, 0 failures, 0 errors, 0 skipped;
- Android debug assemble: passed;
- Android release assemble: passed, unsigned;
- Android lint: passed;
- detekt: passed (`NO-SOURCE` at the root);
- Spotless: passed;
- `iosX64` debug framework link: passed;
- `iosArm64` debug framework link: passed;
- `iosSimulatorArm64` debug framework link: passed;
- unsigned generic iOS Simulator app build: passed for arm64 and x86_64;
- final Gradle gate: `BUILD SUCCESSFUL`, 208 actionable tasks.

## In progress

- final diff and security review;
- commit and push `feat/smacode-kmp-foundation`;
- create the Issue #2 pull request;
- inspect GitHub-hosted Android and macOS CI;
- repair any real CI-only failure without disabling tests;
- update this file with the final commit, PR and CI references.

## Blocked

- Android physical-device regression: no Android device is connected;
- iOS physical testing: no usable connected iPhone or iPad;
- local Kotlin/Native simulator test execution: the existing `~/Library/Developer/CoreSimulator` path is redirected to an external volume, and CoreSimulatorService cannot create device state in that redirected store;
- Apple Developer Team, Bundle ID registration and provisioning verification: no production Apple account mutation was attempted;
- Android production signing and Play upgrade decision: existing signing/store evidence is unavailable;
- iOS VM PoC: QEMU/UTM test environment and physical-device measurements are unavailable;
- Claude Code and Antigravity redistribution: authoritative redistribution permission is not established.

## Next exact task

Commit and push the locally verified KMP foundation, create the Issue #2 pull request, wait for Android and macOS CI, fix any CI-only defects, self-review and merge only while all checks are green. After merge, create `refactor/smacode-shared-api-models` from a fresh `origin/main` worktree for Issue #3.

## Android verification

- debug build: build verified locally;
- release build: build verified locally, unsigned;
- app JVM tests: unit-test verified locally, 570 passed;
- shared JVM tests: unit-test verified locally, 2 passed;
- lint/static analysis/format: tool verified locally;
- physical device: not tested;
- OpenCode local: existing code compiled and JVM tests passed; runtime behavior not physically tested in this phase;
- Claude Code local: existing code compiled and JVM tests passed; runtime behavior not physically tested in this phase;
- Antigravity local: existing code compiled and JVM tests passed; runtime behavior not physically tested in this phase.

## iOS verification

- SwiftUI app shell: build verified locally;
- Compose shared framework, `iosX64`: link verified locally;
- Compose shared framework, `iosArm64`: link verified locally;
- Compose shared framework, `iosSimulatorArm64`: link verified locally;
- generic iOS Simulator app, arm64 + x86_64: build verified locally;
- Xcode project reproducibility: verified locally;
- Kotlin/Native simulator test binary: compiled and linked locally;
- Kotlin/Native simulator test execution: not run locally because CoreSimulator cannot create device state in the redirected store;
- physical device: not tested;
- Remote OpenCode features: not implemented in this foundation phase;
- Keychain, Bonjour, speech, TTS, App Intents and WidgetKit: not implemented.

## VM PoC verification

Not performed. Status: `UNVERIFIED`.

## Verification still required

- GitHub-hosted macOS KMP/iOS CI;
- Kotlin/Native test execution on a working simulator;
- Android physical smoke and regression suite;
- iOS app launch and interaction on Simulator;
- iOS physical-device build, signing and launch;
- iOS Remote contract and end-to-end tests;
- VM Phase 0 measurements on physical iPhone/iPad;
- authoritative legal review for bundled runtimes and VM components;
- Play signing/update-path verification;
- Apple Team, Bundle ID and provisioning verification.

## Known risks

- Kotlin 2.0.21 reports Xcode 26.4 as newer than its maximum tested Xcode 16.0;
- the local CoreSimulator data directory redirection prevents simulator creation by CoreSimulatorService;
- debug Compose frameworks are large and are not representative of optimized release/App Store size;
- monolithic settings repository;
- path-only workspace model;
- `OpenCodeBackend` represents multiple agent families;
- Room schema export is disabled;
- VM and CLI redistribution are unresolved;
- App Store background execution and VM restrictions;
- inherited Android build warnings;
- physical-device regression remains outstanding.

## Decisions made

- retain Android `applicationId`, namespace, Kotlin packages and compatibility identifiers;
- use one minimally sized `shared` module rather than early module proliferation;
- allow `androidx.compose.*` in `commonMain` because it is the Compose Multiplatform API, while rejecting Android-only imports;
- keep existing Android UI and runtime behavior unchanged in the foundation PR;
- expose capabilities rather than branching shared UI on OS names;
- use a static `SmaCodeShared` framework for the iOS shell;
- generate the Xcode project from XcodeGen and verify deterministic output;
- treat `com.yugahashimoto.smacode` as a provisional unsigned build identifier until Apple availability and Team configuration are verified;
- keep iOS VM code and binaries absent from the initial app target;
- run simulator creation and Kotlin/Native execution tests on GitHub-hosted macOS CI because the local CoreSimulator store is unusable;
- proceed next with shared models and parsers only after the foundation PR is merged.
