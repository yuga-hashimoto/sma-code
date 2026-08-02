# KMP foundation

Recorded: 2026-08-02


## Scope

This phase adds the smallest useful Kotlin Multiplatform boundary while keeping the existing Android application and all local runtimes intact. It is not a screen migration, networking migration, database migration or iOS Remote MVP.

## Structure

- `app`: the inherited Android application;
- `shared`: one KMP library with `commonMain`, `commonTest`, `androidMain` and `iosMain`;
- `iosApp`: a small SwiftUI shell that hosts a Compose `UIViewController`;
- `iosApp/project.yml`: the canonical XcodeGen specification;
- `iosApp/SmaCode.xcodeproj`: deterministically generated and committed for XCode use.

## Targets


| Target | Purpose |
|--|--|
| Android | Let the existing app consume `commonMain` without moving screens or runtimes |
| `iosX64` | Intel Simulator and generic universal Simulator builds |
| `iosArm64` | Physical device framework compilation |
| `iosSimulatorArm64` | Apple Silicon Simulator framework and test target |

## Shared content


The foundation intentionally contains only:

- canonical `ProductIdentity`;
- platform runtime feature flags;
- a common Koin module;
- a common Compose theme and minimal shell;
- multiplatform resources;
- common tests for identity and capabilities.

The Android app now consumes `ProductIdentity` from `shared`. No production screen, backend, database or runtime controller has been moved.

## Capability boundary

Common UI must not branch on operating system names. The foundation exposes capabilities instead:

- Android: remote and local runtimes enabled, iOS VM disabled;
- iOS: remote runtime enabled, local runtime and iOS VM disabled.

iOS VM is compile-time absent from the initial app target.

## `commonMain` boundary

`commonMain` rejects Android-only imports such as `android.*`, `android.app.*\`, `android.os.*`, `java.io.File` and `android.content.Context.


`androidx.compose.*` is allowed because Compose Multiplatform uses that package name for its cross-platform API. Other `android.*` and `androidx.*` imports are rejected by `scripts/check_kmp_foundation.py`.

## iOS shell

The SwiftUI app uses a static `SmaCodeShared` framework. The Xcode project runs `:shared:embedAndSignAppleFrameworkForXcode` before Swift compilation. For unsigned Simulator verification, use:

```bash
xcodebuild \
  -project iosApp/SmaCode.xcodeproj \
  -scheme SmaCode \
  -configuration Debug \
  -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO \
  build
```

The committed Xcode project must match the generator output:

```bash
xcodegen generate --spec iosApp/project.yml --project iosApp
git diff --exit-code -- iosApp/SmaCode.xcodeproj
```

## Bundle identifier


`com.yugahashimoto.smacode` is a provisional build identifier. Apple Developer Team, registration availability and provisioning have not been verified. It is not recorded as a production App Store decision.

## Verification

Verified locally on macOS 26.4.1 / Apple Silicon / Xcode 26.4.1:

- `shared` JVM tests: 2 passed;
- existing Android JVM tests: 570 passed;
- Android debug and unsigned release assemblies: passed;
- Android lint, detekt and Spotless: passed;
- `iosX64`, `iosArm64` and `iosSimulatorArm64` debug framework links: passed;
- unsigned generic iOS Simulator app build for arm64 and x86_64: passed;
- XcodeGen regeneration: byte-identical project file;
- final Gradle gate: `BUILD SUCCESSFUL`, 208 actionable tasks.

## Known limits

- No Android physical device was tested.
- No iOS physical device was tested.
- The iOS app was compiled and linked but not launched locally.
- Kotlin/Native Simulator test execution is blocked locally because CoreSimulatorService cannot create device state in the externally redirected store.
- Kotlin 2.0.21 warns that Xcode 26.4 is newer than its maximum tested XCode 16.0.
- Debug framework and app sizes are not representative of optimized release or App Store size.
- Remote OpenCode, Keychain, Bonjour, Speech, TTS, App Intents, WidgetSit and VM functionality are not implemented in this phase.

## Rollback

Before production code moves into `shared`, the foundation can be rolled back by removing the `:shared` dependency, returning `ProductIdentity` to `app` and removing the iOS app shell. No persisted data, runtime archive, database or secret store is changed in this phase.
