# SmaCode cross-platform migration status

## Repository

- SmaCode: `https://github.com/yuga-hashimoto/sma-code` (public)
- Upstream AndCode: `https://github.com/yuga-hashimoto/and-code`
- Inherited Git history and 49 tag names are preserved.
- `origin` points to SmaCode; `upstream` points to AndCode.
- No SmaCode migration commit has been pushed to `upstream`.

## Current branch

`chore/bootstrap-smacode-repository`

## Latest commit

The inherited base is `b7d01045cf01dc9c4d1854eaaf48b4f049d97996`. Bootstrap changes are verified and awaiting their first commits at this snapshot. Update this field after each commit and push.

## Open pull requests

None at this pre-push snapshot. The bootstrap pull request will be recorded here immediately after creation.

## Completed

- local host, toolchain, authentication, device and simulator inventory;
- independent public `yuga-hashimoto/sma-code` repository creation;
- inherited `main` history and all 49 tag names pushed to `origin`;
- safe remote layout with `origin=SmaCode` and `upstream=AndCode`;
- isolated worktree created with the repository-required helper script;
- pre-change Android baseline;
- current-state architecture and compatibility audit;
- feasibility assessment using `GO`, `CONDITIONAL GO`, `NO-GO` and `UNVERIFIED`;
- target architecture and phased migration plan;
- license, security and App Store strategy documents;
- 12 architecture decision records;
- test-first canonical `SmaCode` product identity and SmaCode GitHub links;
- localized app labels, diagnostics, support copy and build artifacts changed to `SmaCode`;
- compatibility-sensitive Android package, application, storage, notification, signing and runtime identifiers retained;
- reproducible branding/link/translation/compatibility checker added to Android CI;
- post-change Android gate completed successfully;
- 570 JVM unit tests across 88 suites passed with 0 failures, 0 errors and 0 skipped;
- Android debug assemble, unsigned release assemble, lint, detekt and Spotless passed;
- GitHub Actions YAML and updated Python scripts parsed/compiled successfully;
- no secret pattern, forbidden SmaCode spelling, unresolved architecture placeholder or broken checked relative link found.

## In progress

- create the bootstrap commits;
- push `chore/bootstrap-smacode-repository`;
- create and self-review the first pull request;
- inspect and repair pull-request CI if necessary;
- create scoped next-phase issues;
- replace this pre-push snapshot with exact commit, pull request, CI and issue references.

## Blocked

- Android physical-device regression: no Android device is connected;
- iOS physical testing: no usable connected iPhone or iPad;
- iOS Simulator verification: no available simulator device/runtime was listed;
- iOS VM PoC: QEMU/UTM test environment and a physical iOS device are unavailable;
- Apple bundle ID, Team and provisioning verification: no production Apple account mutation was attempted;
- Android production signing and Play upgrade decision: existing signing/store evidence is unavailable;
- Claude Code and Antigravity redistribution: authoritative redistribution permission is not established.

## Next exact task

Commit the verified bootstrap changes, push the branch, create the bootstrap pull request, review every CI job, repair real failures without disabling tests, create the next-phase issues and update this file with exact references. After the bootstrap pull request is integrated, create `feat/smacode-kmp-foundation` from a fresh `origin/main`.

## Android verification

- pre-change debug assemble: passed;
- pre-change release assemble: passed, unsigned because production signing material was not supplied;
- pre-change unit tests, lint, detekt and Spotless: passed;
- post-change debug assemble: passed;
- post-change release assemble: passed, unsigned;
- post-change unit tests: 570 passed, 0 failed;
- post-change lint: passed;
- post-change detekt: passed (`NO-SOURCE` at the root);
- post-change Spotless: passed; an inherited non-converging diagnostic for `ClaudeCodeInstaller.kt` remains informational;
- physical device: not tested;
- OpenCode local: code review, compile and JVM tests only in this session;
- Claude Code local: code review, compile and JVM tests only in this session;
- Antigravity local: code review, compile and JVM tests only in this session.

## iOS verification

- `iosApp`: not implemented in this bootstrap pull request;
- simulator build: not implemented and no simulator runtime/device is available;
- iOS unit tests: not implemented;
- physical device: not tested;
- Remote OpenCode: architecture and migration plan only;
- Keychain, Bonjour, speech, TTS, App Intents and WidgetKit: not implemented.

## VM PoC verification

Not performed. Status: `UNVERIFIED`.

## Verification still required

- pull-request CI on GitHub-hosted runners;
- Android physical smoke and regression suite;
- KMP shared-module and iOS simulator foundation;
- iOS Remote contract, simulator and physical-device tests;
- VM Phase 0 measurements on physical iPhone/iPad;
- authoritative legal review for bundled runtimes and VM components;
- Play signing/update-path verification;
- Apple Team, Bundle ID and provisioning verification.

## Known risks

- monolithic settings repository;
- path-only workspace model;
- `OpenCodeBackend` represents multiple agent families;
- Room schema export is disabled;
- no current iOS code or baseline;
- VM and CLI redistribution are unresolved;
- App Store background execution and VM restrictions;
- inherited Android build warnings;
- physical-device regression remains outstanding.

## Decisions made

- retain Android `applicationId`, namespace, Kotlin packages and compatibility identifiers during bootstrap;
- use the exact user-visible spelling `SmaCode`;
- preserve complete Git history and tags in an independent public repository;
- migrate incrementally rather than using a big-bang rewrite;
- use Compose Multiplatform conditionally and Ktor for shared transport;
- introduce SQLDelight only with non-destructive Room migration and rollback tests;
- redesign the runtime boundary with `AgentBackend`, `RuntimeHost`, `AgentDriver`, `WorkspaceAccess` and platform services;
- deliver iOS Remote-first;
- isolate VM experiments from production KMP code;
- compile-time exclude VM code and binaries from the initial App Store target;
- use Android Keystore-backed storage and iOS Keychain for secrets;
- require a typed workspace abstraction rather than raw path strings.
