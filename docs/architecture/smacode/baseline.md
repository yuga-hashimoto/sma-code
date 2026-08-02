# SmaCode migration baseline

Recorded: 2026-08-02 (Asia/Tokyo)

## Repository

- New repository: `https://github.com/yuga-hashimoto/sma-code`
- Upstream repository: `https://github.com/yuga-hashimoto/and-code`
- Visibility: public
- Default branch: `main`
- Bootstrap branch: `chore/bootstrap-smacode-repository`
- Inherited head: `b7d0104 fix(ci): comment debug APK only on explicit build request (#178)`
- Inherited tags: 49
- Remote policy:
  - `origin` is the writable SmaCode repository.
  - `upstream` is the read-only-by-policy AndCode repository.
  - No SmaCode migration change may be pushed to `upstream`.

## Host environment

| Item | Observed |
|---|---|
| OS | macOS 26.4.1 (25E253) |
| CPU | Apple Silicon arm64 |
| Physical memory | 16 GiB |
| Free project volume | approximately 189 GiB |
| Git | 2.52.0 |
| GitHub CLI | 2.87.2, authenticated as `yuga-hashimoto` |
| JDK used for verification | Homebrew OpenJDK 17 |
| Android Studio JBR | Java 21.0.8, not used for the recorded baseline |
| Gradle | wrapper 8.9 |
| Android SDK | `/Users/yu-ga/Library/Android/sdk`, build-tools 36.0.0/36.0.2 available |
| adb | 1.0.41 / 36.0.2 |
| Xcode | 26.4.1 (17E202) |
| Swift | 6.3.1 |
| CocoaPods | 1.16.2 |
| Ruby | 2.6.10 |
| Node / npm | 26.0.0 / 11.12.1 |
| Go | 1.26.0 |
| Docker | 29.6.0 |
| Rust / Cargo | missing; blocks a Rust guest daemon implementation, but Go is available |
| QEMU | missing; blocks local embedded-VM experiments |
| Bun | missing; no bootstrap-phase impact |
| Global Gradle / Kotlin CLI | missing; no impact because the Gradle wrapper and Kotlin Gradle plugin are used |
| Android physical device | none connected |
| iPhone/iPad physical device | none connected; one iPhone was listed offline |
| iOS Simulator runtime/device | no available simulator device listed |

## Initial baseline command

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME=/Users/yu-ga/Library/Android/sdk
export ANDROID_SDK_ROOT="$ANDROID_HOME"

./gradlew \
  :app:testDebugUnitTest \
  :app:lintDebug \
  :app:assembleDebug \
  :app:assembleRelease \
  detekt \
  spotlessCheck \
  --stacktrace
```

The first invocation failed before task graph execution because the worktree did not contain `local.properties` and `ANDROID_HOME` was unset. No source defect was involved. The command was rerun with environment variables instead of committing a machine-specific SDK path.

## Baseline result

The corrected command completed successfully:

- Gradle result: `BUILD SUCCESSFUL`
- Executed/cached task summary: 114 actionable tasks, 101 executed, 13 from cache
- Android debug assemble: passed
- Android release assemble: passed
- Android unit tests: passed
- Android lint: passed
- detekt: passed (`NO-SOURCE` at the root; module compilation warnings remain)
- Spotless check: passed
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`, approximately 34 MiB, debug-signed
- Release APK: `app/build/outputs/apk/release/app-release-unsigned.apk`, approximately 13 MiB, intentionally unsigned because production signing secrets were not supplied

`apksigner` confirmed the debug APK uses the Android debug certificate and the release APK is unsigned. This is an environment/signing prerequisite, not a compile failure.

## Post-change bootstrap verification

The final bootstrap diff was verified with the repository integrity checker, Python syntax checks, GitHub Actions YAML parsing, and the complete Android gate:

```bash
python3 scripts/check_smacode_bootstrap.py
python3 -m py_compile \
  scripts/check_smacode_bootstrap.py \
  scripts/prepare_android_runtime_assets.py \
  scripts/prepare_android_runtime_native_libs.py \
  scripts/sign_wakeword_pack.py
ruby -e 'require "yaml"; Dir[".github/workflows/*.yml"].each { |file| YAML.load_file(file) }'
./gradlew \
  :app:testDebugUnitTest \
  :app:lintDebug \
  :app:assembleDebug \
  :app:assembleRelease \
  detekt \
  spotlessCheck \
  --stacktrace
```

Observed result:

- repository resource/link/spelling/compatibility check: passed
- Python syntax check: passed
- GitHub Actions YAML parse: passed
- Gradle result: `BUILD SUCCESSFUL in 1m 17s`
- task summary: 114 actionable tasks, 30 executed, 84 up-to-date
- unit tests: 570 tests across 88 suites, 0 failures, 0 errors, 0 skipped
- Android debug assemble: passed
- Android release assemble: passed
- Android lint: passed
- detekt: passed (`NO-SOURCE` at the root)
- Spotless: passed; the inherited non-converging diagnostic for `ClaudeCodeInstaller.kt` remains informational
- post-verification documentation-only checklist update: repository integrity check and `git diff --check` passed

## Existing warnings to retain as technical debt

- TensorFlow Lite support artifacts use a duplicate namespace.
- Two startup initializer removal entries have no matching manifest declaration.
- Several Material icon APIs and Android system bar APIs are deprecated.
- Some tests emit nullable receiver and temporary-directory deprecation warnings.
- `AntigravityTranscriptAdapter` creates a redundant `Json` instance.
- `RuntimeArchive` uses a deprecated archive iterator API.
- Spotless reports an inherited non-converging format warning for `ClaudeCodeInstaller.kt`, although `spotlessCheck` exits successfully.

No warning was suppressed or converted to an ignored test.

## Verification classification

| Area | Classification |
|---|---|
| Android compile | Build verified locally |
| Android unit tests | Unit-test verified locally |
| Android lint/format | Tool verified locally |
| Android runtime behavior | Not physically verified in this session |
| Android OpenCode local | Code review and compile only in this session |
| Android Claude Code local | Code review and compile only in this session |
| Android Antigravity local | Code review and compile only in this session |
| iOS build | Not implemented in baseline |
| iOS simulator | Environment unavailable and app not yet implemented |
| iOS physical device | Environment unavailable |
| iOS VM | Environment unavailable; QEMU/UTM and physical device validation not performed |

## Compatibility baseline

The bootstrap pull request intentionally retains:

- Android `applicationId` and namespace: `com.yugahashimoto.andcode`
- Kotlin package hierarchy
- Android intent actions and service classes
- notification channel IDs, including `andcode_schedule_runs`
- encrypted preferences file names and keys
- Room database identity once its creation site is located and migration tests exist
- runtime directory layout and legacy `and-code` context file paths
- `Pictures/AndCode` as an existing persisted output location
- existing deep links and QR payload compatibility
- existing signing configuration variable names (`AND_CODE_*`)

Only user-visible product identity and SmaCode repository links are changed in the bootstrap pull request.
