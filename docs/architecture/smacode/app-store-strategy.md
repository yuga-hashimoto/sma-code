# App Store and distribution strategy

## Product configurations

### Android

- local runtimes: enabled
- remote runtime: enabled
- inherited applicationId retained for bootstrap
- release signing requires existing private configuration

### iOS App Store

- remote runtime: enabled
- local VM runtime: compile-time disabled
- no QEMU/UTM/Linux image/guest agent binary linked or copied
- standard Keychain, local network, speech, camera and privacy declarations
- Remote OpenCode functionality is sufficient for initial product value

### iOS Experimental/TestFlight

- remote runtime: enabled
- VM feature optional only after legal and technical gates
- runtime versions pinned
- automatic runtime self-update disabled
- separate scheme/target and artifact inspection

### Sideload

- separate target/bundle identifier if required;
- no assumption that sideloading removes license, privacy or security obligations.

## Initial release decision

The initial App Store candidate is Remote-only. This is a product architecture decision, not a UI feature flag. VM source, frameworks, executable code, rootfs images and guest binaries must be absent from the App Store target's link/copy phases and final archive.

## Required before TestFlight/App Store

- Apple Developer Team is identified;
- bundle ID `com.yugahashimoto.smacode` availability is checked;
- provisioning and entitlements are created without exposing credentials;
- simulator and physical-device tests pass;
- privacy manifest and policy are complete;
- local network/microphone/speech/camera usage descriptions are accurate;
- ATS exceptions are minimal;
- App lifecycle reconnection and offline errors are tested;
- export-compliance/encryption questionnaire is reviewed;
- dependency license/SBOM report exists;
- no secrets in archive/config/logs;
- TestFlight display name is exactly `SmaCode`.

## VM promotion gate

An embedded VM may be considered only after:

- physical-device cold boot and sustained-use measurements;
- memory/thermal/battery stability;
- disk corruption/recovery tests;
- realistic application/image size;
- component-level license approval;
- OpenCode/Claude/Antigravity distribution terms;
- current App Review guideline analysis;
- authentication and external-code behavior review;
- compile-time exclusion from App Store variant is proven.

App Store acceptance is never guaranteed.

## Alternatives when VM is NO-GO

- Remote-only iOS;
- connect to OpenCode inside external UTM SE;
- connect to a Mac/PC/Mac mini;
- Tailscale;
- cloud VM;
- GitHub Actions execution host for scheduled jobs;
- sideload-only VM;
- iPad-only experimental VM;
- separate App Store and Experimental products.

The Android product and iOS Remote product remain successful deliverables regardless of VM outcome.
