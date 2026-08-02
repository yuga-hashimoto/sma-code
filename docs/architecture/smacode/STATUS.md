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

- Latest implementation commit: `bda139191bf0d771b65f6ad91372b1b3b73f5909` (`feat: add SmaCode iOS shell and KMP CI`).
- Latest pre-status commit: `8dd8f89cfab89338d8d39e4d3e6ecfab69528ebf` (`docs: correct KMP foundation commit status`).
- Branch base: merged bootstrap commit `75f6886efed978971342a573360d3a8590904255`.

## Pull requests

- PR #1: `https://github.com/yuga-hashimoto/sma-code/pull/1`
  - state: merged
  - merge commit: `75f6886efed978971342a573360d3a8590904255`
- PR #9: `https://github.com/yuga-hashimoto/sma-code/pull/9`
  - title: `feat: establish SmaCode KMP foundation`
  - issue: closes #2
  - state: open and mergeable
  - initial Android and macOS checks: all passed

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
- macOS iOS/KMP CI added for shared tests, Apple framework links, Xcode project reproducibility, unsigned app build and Kotlin/Native Simulator tests;
- PR #9 initial CI passed:
  - commitlint;
  - Android static analysis;
  - Android lint;
  - Android test and build;
  - macOS KMP/iOS workflow;
- GitHub-hosted macOS verification passed:
  - 3 Apple framework links;
  - XcodeGen regeneration;
  - `Info.plist` validation;
  - unsigned generic iOS Simulator app build;
  - temporary Simulator creation;
  - Kotlin/Native `iosSimulatorArm64Test` execution.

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

## GitHub CI verification

- Android CI run: `https://github.com/yuga-hashimoto/sma-code/actions/runs/30736430872`
  - static analysis: passed;
  - lint: passed;
  - test and build: passed.
- Commit lint run: `https://github.com/yuga-hashimoto/sma-code/actions/runs/30736430861` — passed.
- iOS and KMP CI run: `https://github.com/yuga-hashimoto/sma-code/actions/runs/30736430886`
  - status: passed;
  - duration: 17m57s;
  - shared JVM tests: passed;
  - Apple frameworks: passed;
  - Xcode project reproducibility: passed;
  - unsigned iOS Simulator build: passed;
  - Kotlin/Native Simulator test execution: passed.

## In progress

- commit and push this final PR/CI status update;
- verify the resulting docs-only CI rerun;
- add the final self-review comment;
- merge PR #9 only while all checks remain green;
- create `refactor/smacode-shared-api-models` from fresh `origin/main` for Issue #3.

## Blocked

- Android physical-device regression: no Android device is connected;
- iOS physical testing: no usable connected iPhone or iPad;
- local Simulator execution: the existing `~/Library/Developer/CoreSimulator` path is redirected to an external volume, and CoreSimulatorService cannot create device state in that redirected store;
- Apple Developer Team, Bundle ID registration and provisioning verification: no production Apple account mutation was attempted;
- Android production signing and Play upgrade decision: existing signing/store evidence is unavailable;
- iOS VM PoC: QEMU/UTM test environment and physical-device measurements are unavailable;
- Claude Code and Antigravity redistribution: authoritative redistribution permission is not established.

## Next exact task

Commit and push this final status update, confirm the docs-only CI rerun is green, add the self-review result, and merge PR #9. After merge, update `origin/main` and create `refactor/smacode-shared-api-models` with `scripts/new-worktree.sh` for Issue #3.

## Android verification

- debug build: build verified locally and in GitHub CI;
- release build: build verified locally and in GitHub CI, unsigned;
- app JVM tests: unit-test verified locally and in GitHub CI, 570 passed locally;
- shared JVM tests: unit-test verified locally and in Android/macOS CI, 2 passed locally;
- lint/static analysis/format: verified locally and in GitHub CI;
- physical device: not tested;
- OpenCode local: existing code compiled and JVM tests passed; runtime behavior not physically tested in this phase;
- Claude Code local: existing code compiled and JVM tests passed; runtime behavior not physically tested in this phase;
- Antigravity local: existing code compiled and JVM tests passed; runtime behavior not physically tested in this phase.

## iOS verification

- SwiftUI app shell: build verified locally and in GitHub-hosted macOS CI;
- Compose shared framework, `iosX64`: link verified locally and in CI;
- Compose shared framework, `iosArm64`: link verified locally and in CI;
- Compose shared framework, `iosSimulatorArm64`: link verified locally and in CI;
- generic iOS Simulator app, arm64 + x86_64: build verified locally and in CI;
- Xcode project reproducibility: verified locally and in CI;
- Kotlin/Native Simulator test binary: compiled and linked locally;
- Kotlin/Native Simulator test execution: passed on a temporary GitHub-hosted Simulator;
- iOS app UI launch and interaction: not tested;
- physical device: not tested;
- Remote OpenCode features: not implemented in this foundation phase;
- Keychain, Bonjour, speech, TTS, App Intents and WidgetKit: not implemented.

## VM PoC verification

Not performed. Status: `UNVERIFIED`.

## Verification still required

- final docs-only PR #9 CI rerun;
- Android physical smoke and regression suite;
- iOS app launch and interaction on Simulator;
- iOS physical-device build, signing and launch;
- iOS Remote contract and end-to-end tests;
- VM Phase 0 measurements on physical iPhone/iPad;
- authoritative legal review for bundled runtimes and VM components;
- Play signing/update-path verification;
- Apple Team, Bundle ID and provisioning verification.

## Known risks

- Kotlin 2.0.21 reports local Xcode 26.4 as newer than its maximum tested Xcode 16.0;
- the local CoreSimulator data-directory redirection prevents Simulator creation by CoreSimulatorService;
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
- use GitHub-hosted macOS CI for Simulator creation and Kotlin/Native execution while the local redirected Simulator store is unusable;
- proceed next with shared models and parsers only after PR #9 is merged.
