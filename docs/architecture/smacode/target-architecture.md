# Target architecture

## Principles

- preserve the working Android product throughout migration;
- extract contracts before moving implementations;
- depend on capabilities, not operating-system checks;
- isolate local execution from agent protocols;
- keep the iOS Remote product independent from VM experiments;
- do not create excessive Gradle modules before dependency boundaries are proven.

## Transitional repository layout

```text
sma-code/
├── app/                         # inherited Android app; remains operational
├── shared/                      # first KMP module, initially a small number of packages
│   ├── commonMain/
│   ├── commonTest/
│   ├── androidMain/
│   └── iosMain/
├── iosApp/                      # iOS Remote-first app shell
├── runtimes/
│   ├── remote/
│   ├── android-proot/
│   └── ios-vm/                 # feature-gated, not linked into App Store target
├── guest/
│   └── smacode-guestd/
├── experiments/
│   └── ios-vm-poc/
└── docs/architecture/smacode/
```

The first KMP pull request should add one `shared` module rather than immediately creating `shared-model`, `shared-domain`, `shared-ui`, and other modules. Package boundaries inside `shared` will be measured first. Split Gradle modules only when independent compilation/API ownership provides value.

## Target dependency direction

```text
androidApp / iosApp
        ↓
shared-ui
        ↓
shared-domain
        ↓
shared-runtime-api
        ↓
shared-protocol / shared-data / shared-model
```

During transition, the inherited `app` module depends on `shared`; `shared` never depends on `app`.

## Core contracts

### AgentBackend

High-level product operations: health, sessions, messages, prompt, abort, permission, question, and events. Agent-neutral models must replace OpenCode-prefixed domain concepts where they represent all agents.

### AgentDriver

Agent-specific protocol translators:

- `OpenCodeHttpDriver`
- `ClaudeJsonDriver`
- `AntigravityStreamJsonDriver`

Drivers do not own OS process lifecycle.

### RuntimeHost

Execution environment lifecycle:

- `RemoteRuntimeHost`
- `AndroidProotRuntimeHost`
- `IosVmRuntimeHost` (experimental)

A host exposes state, installation/start/stop/restart, diagnostics, and capabilities.

### WorkspaceAccess

A workspace is not a path string.

```kotlin
data class WorkspaceRef(
    val id: String,
    val runtimeId: String,
    val displayName: String,
    val location: WorkspaceLocation,
)
```

`WorkspaceLocation` variants cover remote identifiers, Android app storage, SAF documents, Android PRoot, iOS Application Support, security-scoped bookmarks, and VM guest locations.

### PlatformServices

Platform boundaries:

- `SecretStore`
- `Preferences`
- file/folder picker
- folder bookmark
- clipboard/share sheet
- notification
- speech recognition/TTS
- application lifecycle
- background execution
- deep links/QR scanner
- local network/Bonjour
- secure random/device information

## Network

Ktor client:

- Android engine: OkHttp
- iOS engine: Darwin
- common serialization, authentication, timeout, retry policy, error mapping and SSE event decoding
- explicit platform lifecycle adapter for background/foreground reconnection

The current OkHttp client remains until the same contract suite passes for both implementations.

## Data

- common database: SQLDelight
- Android: Android driver
- iOS: native driver
- Room remains authoritative until migration verification succeeds
- secret payloads never enter SQLDelight
- connection metadata and secret references are separated

## UI

Compose Multiplatform migration order:

1. theme/tokens/resources
2. primitive components
3. model/provider/agent pickers
4. session list
5. common settings sections
6. file/code/diff
7. chat
8. workspace and MCP
9. schedule domain UI

Android-only and iOS-only screens remain native platform surfaces. A narrow SwiftUI/UIKit wrapper is preferred for iOS components that expose Compose input/accessibility defects.

## Feature flags and product targets

- Android: local + remote
- iOS App Store: remote only, VM code/binaries not linked
- iOS Experimental/Sideload: remote + optional VM, pinned versions and no self-update
- no runtime binary is added until its license/terms and checksum policy are approved

## Dependency rules

- no `android.*`, `androidx.*`, `Context`, `Uri`, `java.io.File`, or `java.nio.file` in `commonMain`;
- no OS-name branching in common UI;
- no circular dependencies;
- drivers cannot depend on UI;
- platform services cannot expose raw platform types to common code;
- secrets use opaque references outside secret stores.
