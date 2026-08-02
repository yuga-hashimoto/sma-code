# SmaCode iOS shell

This directory contains the initial SwiftUI shell for SmaCode. It hosts the Compose Multiplatform controller exported by `:shared`. It does not yet contain Remote OpenCode, Keychain, Bonjour, Speech, TTS, App Intents, WidgetKit or VM functionality.

## Generate the Xcode project

```bash
brew install xcodegen
xcodegen generate --spec iosApp/project.yml --project iosApp
```

The generated `iosApp/SmaCode.xcodeproj` is committed. CI regenerates it and fails if the output differs.

## Build without signing

```bash
xcodebuild \
  -project iosApp/SmaCode.xcodeproj \
  -scheme SmaCode \
  -configuration Debug \
  -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO \
  build
```

The Xcode build phase runs `./gradlew :shared:embedAndSignAppleFrameworkForXcode` and links the static `SmaCodeShared` framework.

## Bundle ID

`com.yugahashimoto.smacode` is a provisional unsigned build identifier. It must not be treated as registered or available until the Apple Developer Team and provisioning settings are verified.

## VM policy

The initial app target contains no QEMU, UTM, Linux image or local VM bridge. VM experiments remain separate and must not be linked into the App Store target without the documented Go/No-Go review.

## Local Simulator limit

The current machine's `~/Library/Developer/CoreSimulator` is redirected to an external volume. CoreSimulatorService cannot create a test device there, so local simulator launch and Kotlin/Native test execution are not claimed. The macOS CI workflow creates a temporary Simulator device for execution.
