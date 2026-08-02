# SmaCode Repository Bootstrap Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Create the independent public `yuga-hashimoto/sma-code` repository with preserved AndCode history and tags, establish an evidence-backed cross-platform migration baseline, and safely change only user-visible product naming to `SmaCode` without changing compatibility-sensitive Android identifiers.

**Architecture:** The first pull request is intentionally limited to repository bootstrap, baseline verification, documentation, and compatibility-safe branding. The existing Android application remains a single working module; KMP modules, iOS sources, network migration, database migration, package renames, and runtime refactors are deferred to separate buildable pull requests after this baseline is accepted.

**Tech Stack:** Git/GitHub CLI, Android Gradle Plugin 8.5.2, Kotlin 2.0.21, Jetpack Compose, Room, OkHttp, Koin, JUnit 4, detekt, Spotless, Markdown ADRs.

## Global Constraints

- Product display name is exactly `SmaCode`.
- Repository is `yuga-hashimoto/sma-code`, public, with `origin` pointing to SmaCode and `upstream` pointing to AndCode.
- Preserve the complete Git history and all tags.
- Do not push changes to `yuga-hashimoto/and-code`.
- Do not commit implementation changes directly to `main`.
- Keep Android `applicationId`, Kotlin packages, persisted storage names, notification channel IDs, deep links, intent actions, database names, aliases, and migration identifiers unchanged in this pull request.
- Do not remove or disable Android features or tests.
- Do not add KMP/iOS/VM implementation to this pull request.
- Report only evidence actually obtained from builds, tests, source inspection, official documentation, and connected devices.

---

### Task 1: Verify repository and environment baseline

**Files:**
- Create: `docs/architecture/smacode/baseline.md`
- Create: `docs/architecture/smacode/STATUS.md`

**Interfaces:**
- Consumes: `origin/main` at commit `b7d0104`, existing Gradle wrapper, local Android SDK/Xcode toolchains.
- Produces: reproducible environment and verification record used by every later migration pull request.

- [ ] **Step 1: Capture repository identity**

Run:

```bash
git remote -v
git branch --show-current
git log -1 --oneline
git tag --list | wc -l
gh repo view yuga-hashimoto/sma-code
```

Expected: `origin` is `sma-code`, `upstream` is `and-code`, branch is `chore/bootstrap-smacode-repository`, latest inherited commit is `b7d0104`, and 49 tags exist.

- [ ] **Step 2: Run the clean Android baseline**

Run:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease detekt spotlessCheck --stacktrace
```

Expected: record each task as passed or failed without suppressing failures. A release APK may be unsigned when release secrets are unavailable.

- [ ] **Step 3: Record platform environment**

Record macOS version, CPU architecture, RAM, free disk, Git/GitHub CLI auth state, Java, Android SDK/adb, Xcode/Swift, CocoaPods, Node/npm, Go, Rust, Docker, QEMU, simulators, and physically connected devices. Mark missing tools and the exact phases they block.

- [ ] **Step 4: Write baseline and status documents**

Document the commands, timestamps, outputs, artifact paths, missing signing/device prerequisites, current branch, completed work, blocked work, next exact task, and verification categories.

- [ ] **Step 5: Commit the evidence-only baseline**

```bash
git add docs/architecture/smacode/baseline.md docs/architecture/smacode/STATUS.md
git commit -m "docs: record SmaCode migration baseline"
```

### Task 2: Audit current Android architecture and compatibility boundaries

**Files:**
- Create: `docs/architecture/smacode/current-state-audit.md`
- Create: `docs/architecture/smacode/adr/0005-android-application-id.md`
- Create: `docs/architecture/smacode/adr/0010-room-migration.md`
- Create: `docs/architecture/smacode/adr/0012-workspace-abstraction.md`

**Interfaces:**
- Consumes: existing `app`, `benchmark`, Gradle, Manifest, Room, runtime, API, UI, schedule, assistant, widget, and test sources.
- Produces: classified migration inventory and explicit compatibility constraints.

- [ ] **Step 1: Inventory requested symbols and dependency boundaries**

Inspect `OpenCodeApiModels`, `OpenCodeApiClient`, `OpenCodeBackend`, runtime targets/registry/capabilities, local and remote backends, runtime installers/processes/services/managers, Claude and Antigravity implementations/parsers, Room database/DAO/entities, Koin modules, scheduling, ViewModels, Compose screens, voice/TTS/wake word, ADB, GitHub, MCP, Git/file operations, widget, and tests.

- [ ] **Step 2: Classify code into ten migration categories**

For every major subsystem, assign one or more of:

1. pure Kotlin movable to `commonMain`
2. commonizable with minor changes
3. commonizable after Ktor migration
4. commonizable after file/workspace abstraction
5. Android-specific
6. new iOS implementation required
7. deprecate or redesign
8. data migration required
9. security redesign required
10. license review required

- [ ] **Step 3: Classify remaining AndCode identifiers**

Separate user-visible strings to rename now from compatibility-sensitive identifiers to retain, internal names to migrate later, and external protocol/storage identifiers that must remain unchanged.

- [ ] **Step 4: Decide Android identity for the bootstrap phase**

Record `com.yugahashimoto.andcode` as retained pending verified Play Store/signing/user migration evidence. Explicitly prohibit changing `applicationId`, namespace, Kotlin packages, intent actions, database identifiers, or secret aliases in this pull request.

- [ ] **Step 5: Commit the audit**

```bash
git add docs/architecture/smacode/current-state-audit.md docs/architecture/smacode/adr/0005-android-application-id.md docs/architecture/smacode/adr/0010-room-migration.md docs/architecture/smacode/adr/0012-workspace-abstraction.md
git commit -m "docs: audit AndCode migration boundaries"
```

### Task 3: Establish feasibility, target architecture, licensing, security, and release strategy

**Files:**
- Create: `docs/architecture/smacode/feasibility.md`
- Create: `docs/architecture/smacode/target-architecture.md`
- Create: `docs/architecture/smacode/migration-plan.md`
- Create: `docs/architecture/smacode/license-review.md`
- Create: `docs/architecture/smacode/security-model.md`
- Create: `docs/architecture/smacode/app-store-strategy.md`
- Create: `docs/architecture/smacode/adr/0001-compose-multiplatform.md`
- Create: `docs/architecture/smacode/adr/0002-ktor-client.md`
- Create: `docs/architecture/smacode/adr/0003-sqldelight.md`
- Create: `docs/architecture/smacode/adr/0004-runtime-api.md`
- Create: `docs/architecture/smacode/adr/0006-ios-bundle-id.md`
- Create: `docs/architecture/smacode/adr/0007-ios-remote-first.md`
- Create: `docs/architecture/smacode/adr/0008-ios-vm-isolation.md`
- Create: `docs/architecture/smacode/adr/0009-app-store-experimental-split.md`
- Create: `docs/architecture/smacode/adr/0011-secret-store.md`

**Interfaces:**
- Consumes: audit evidence, current dependency graph, official platform constraints, and declared product requirements.
- Produces: phased architecture decisions usable by the KMP foundation pull request.

- [ ] **Step 1: Rate every requested feasibility item**

Use only `GO`, `CONDITIONAL GO`, `NO-GO`, or `UNVERIFIED`; include evidence type and explicit validation still required. Do not mark iOS local agents or VM distribution as verified without physical-device measurements and legal review.

- [ ] **Step 2: Define target dependency direction**

Specify `androidApp/iosApp -> shared-ui -> shared-domain -> shared-runtime-api -> shared-protocol/shared-data/shared-model`, transitional mapping from the existing `app` module, capability-based UI, and adapters around existing Android implementations.

- [ ] **Step 3: Define staged migration pull requests**

Split repository bootstrap, KMP foundation, shared models/parsers, runtime API, Ktor, SQLDelight/migration, UI migration, iOS Remote MVP, isolated VM PoC, and productization decision into independently buildable pull requests.

- [ ] **Step 4: Record license findings conservatively**

Distinguish confirmed repository licenses from terms that still require authoritative verification. Block bundling Claude Code, Antigravity, QEMU/UTM-derived code, or Linux/runtime binaries until redistribution and App Store obligations are resolved.

- [ ] **Step 5: Define security boundaries**

Specify platform secret stores, redaction, TLS/LAN trust, workspace confinement, process/guestd isolation, checksums, privacy declarations, deletion, and diagnostics requirements.

- [ ] **Step 6: Define App Store build separation**

Require VM code and binaries to be compile-time excluded from the App Store target; define separate experimental/sideload schemes and list evidence required before any VM integration.

- [ ] **Step 7: Commit architecture decisions**

```bash
git add docs/architecture/smacode
git commit -m "docs: define SmaCode cross-platform architecture"
```

### Task 4: Apply compatibility-safe SmaCode branding

**Files:**
- Modify: `settings.gradle.kts`
- Modify: `README.md`
- Modify: `README.ja.md`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/res/values-ja/strings.xml`
- Modify: `app/src/main/res/values-zh-rCN/strings.xml`
- Modify: `app/src/main/res/values-ru/strings.xml`
- Modify: `app/src/main/res/values-es/strings.xml`
- Modify: `app/src/main/res/values-fr/strings.xml`
- Modify: `app/src/main/res/values-pt-rBR/strings.xml`
- Modify: `app/src/main/res/values-ar/strings.xml`
- Modify only additional files proven to contain user-visible product labels.

**Interfaces:**
- Consumes: Android `@string/app_name` and documentation links.
- Produces: user-visible product identity `SmaCode` while retaining compatibility-sensitive identifiers.

- [ ] **Step 1: Establish the pre-change branding assertions**

Run:

```bash
rg -n '<string name="app_name">AndCode</string>' app/src/main/res
rg -n '^# AndCode$|github.com/yuga-hashimoto/and-code' README.md README.ja.md
```

Expected: assertions match the current old branding and therefore fail the desired SmaCode state.

- [ ] **Step 2: Change only compatibility-safe labels**

Set `rootProject.name = "SmaCode"`, set every localized `app_name` to `SmaCode`, and rewrite README product/repository references to SmaCode while retaining historical architecture-document titles where they describe inherited AndCode designs.

- [ ] **Step 3: Verify forbidden variants and preserved identifiers**

Run:

```bash
rg -n 'Smacode|Sma Code|SMACODE|Sma-Code' README.md README.ja.md app/src/main/res docs/architecture/smacode || true
rg -n 'applicationId = "com.yugahashimoto.andcode"|namespace = "com.yugahashimoto.andcode"' app/build.gradle.kts
rg -n 'com\.yugahashimoto\.andcode\.(PERMISSION_RESPONSE|RUN_SCHEDULE)' app/src/main/AndroidManifest.xml
```

Expected: no forbidden display variants; existing application identity and intent actions remain unchanged.

- [ ] **Step 4: Verify translations remain structurally complete**

Run the same key comparison as `.github/workflows/i18n-check.yml` and confirm no locale loses keys.

- [ ] **Step 5: Commit branding**

```bash
git add settings.gradle.kts README.md README.ja.md app/src/main/res
git commit -m "chore: introduce SmaCode product branding"
```

### Task 5: Verify, publish, review, and hand off the bootstrap pull request

**Files:**
- Modify: `docs/architecture/smacode/baseline.md`
- Modify: `docs/architecture/smacode/STATUS.md`

**Interfaces:**
- Consumes: all bootstrap changes.
- Produces: pushed branch, pull request, CI evidence, self-review, and next-phase issues.

- [ ] **Step 1: Run full post-change verification**

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease detekt spotlessCheck --stacktrace
```

Record debug/release APK paths and unsigned-signing status.

- [ ] **Step 2: Review the complete diff**

```bash
git diff origin/main...HEAD --check
git diff --stat origin/main...HEAD
git diff origin/main...HEAD
```

Check for broad package renames, storage/protocol identifier changes, secrets, disabled tests, unsupported claims, placeholders, and accidental generated files.

- [ ] **Step 3: Update final status and commit**

Record latest commit, exact verification results, environment gaps, current risks, and next exact task: KMP foundation in `feat/smacode-kmp-foundation`.

```bash
git add docs/architecture/smacode/baseline.md docs/architecture/smacode/STATUS.md
git commit -m "docs: finalize SmaCode bootstrap status"
```

- [ ] **Step 4: Push and create the pull request**

```bash
git push -u origin chore/bootstrap-smacode-repository
gh pr create --repo yuga-hashimoto/sma-code --base main --head chore/bootstrap-smacode-repository --title "chore: bootstrap SmaCode repository and cross-platform migration baseline" --body-file /tmp/smacode-bootstrap-pr.md
```

- [ ] **Step 5: Inspect CI and self-review**

Use `gh pr checks --watch`, inspect failed job logs, fix actual failures without disabling tests, push corrections, then review changed files and PR metadata.

- [ ] **Step 6: Create next-phase issues**

Create scoped issues for KMP foundation, shared models/parsers, runtime API adapters, Ktor client, SQLDelight migration, iOS Remote MVP, and isolated iOS VM PoC. Each issue must link to the migration docs and contain measurable completion criteria.

- [ ] **Step 7: Leave main unmodified and preserve upstream safety**

Final verification:

```bash
git remote -v
git status --short --branch
git log -1 --oneline
gh pr view --repo yuga-hashimoto/sma-code
```

Expected: branch is clean and pushed to SmaCode; no write was made to AndCode.
