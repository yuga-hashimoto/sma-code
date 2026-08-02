# Current-state audit

## Scope and evidence

This audit is based on the inherited `main` tree at `b7d0104`, local source inspection, Gradle configuration, Android manifests/resources, tests, CI workflows, and the successful Android baseline build on 2026-08-02.

## Project shape

- Gradle modules: `app`, `benchmark`
- Main Android Kotlin files: 209
- Unit-test source files: 86
- Android source files under `app/src`: 372
- UI: Jetpack Compose
- DI: Koin Android
- Network: OkHttp + kotlinx.serialization
- persistence: Room plus several `SharedPreferences` repositories, including encrypted preferences
- local execution: PRoot-based Alpine and Debian environments
- agents: OpenCode, Claude Code, Google Antigravity
- runtime model: `RuntimeTarget : OpenCodeBackend`, with local and remote implementations
- no KMP source sets or iOS application currently exist

## Build and identity

| Property | Current value | Bootstrap decision |
|---|---|---|
| `rootProject.name` | inherited `AndCode` | change to `SmaCode` |
| Android namespace | `com.yugahashimoto.andcode` | retain |
| Android applicationId | `com.yugahashimoto.andcode` | retain pending store/signing decision |
| App label | localized `AndCode` | change to `SmaCode` |
| Theme/class/resource identifiers | many contain `AndCode` | retain as internal names |
| GitHub product links | `yuga-hashimoto/and-code` | change user-facing/support links to `yuga-hashimoto/sma-code` |
| runtime paths | include `and-code` | retain for data/runtime compatibility |
| release signing env names | `AND_CODE_*` | retain until a dedicated compatible migration |

## Subsystem audit

### API and protocol

`OpenCodeApiModels.kt` is predominantly serializable data classes and sealed events with no Android imports. It is the strongest first extraction candidate. `OpenCodeEventParser` is also pure Kotlin/kotlinx.serialization.

`OpenCodeApiClient` is coupled to OkHttp and therefore cannot move directly to `commonMain`. The API surface, request/response models, authentication rules, error taxonomy, and SSE event contract can be extracted before transport replacement.

### Runtime abstraction

`OpenCodeBackend` has grown beyond OpenCode. Claude Code and Antigravity adapters implement an API named after a different agent. It also mixes:

- high-level chat/session operations
- provider authentication
- files and search
- Git/VCS
- MCP
- config and commands
- transport/runtime concerns

`RuntimeTarget` combines backend behavior, connection state, runtime selection, capabilities, and workspace discovery. `WorkspaceRef` is currently only a normalized path string and is insufficient for Android SAF, iOS security-scoped bookmarks, VM paths, or remote workspaces.

The staged replacement is `AgentBackend`, `RuntimeHost`, `AgentDriver`, `WorkspaceAccess`, and platform services. Existing interfaces must be adapted, not deleted in one pull request.

### OpenCode local runtime

The local runtime is deeply Android-specific:

- `Context`, services, notifications, APK assets and JNI
- `java.io.File`
- Android ABI and private app directories
- PRoot process setup and lifecycle
- Android foreground service integration
- runtime download/install/update/rollback

This remains under `androidMain`/Android application code. Protocol and state models can be shared.

### Claude Code

The runtime, installer, process control, authentication, and Linux filesystem operations stay Android-specific initially. `ClaudeStreamJsonParser` is close to common Kotlin but currently imports `java.util.UUID` and uses JVM time. Replace those with injected `IdGenerator` and `Clock` or KMP-compatible implementations before extraction.

### Antigravity

The installer, Debian rootfs, PTY launcher, OAuth/process coordination, and filesystem integration are Android/Linux-specific. `AntigravityStreamJsonParser` is commonizable after removing `java.util.UUID` and injecting platform-neutral identity/time services.

### Data

`SessionDatabase`, entities, and DAO are Room/JVM. The database is schema version 1 and has `exportSchema = false`, which increases migration risk. Before SQLDelight migration:

1. locate and freeze the actual database filename;
2. enable/export Room schemas;
3. create fixture databases;
4. implement read/convert/verify/rollback tests;
5. retain the old database until migration is confirmed.

`SecureSettingsRepository` is a large encrypted-preferences class serving connection, unread state, ADB, TTS, assistant, model preference, workspace, GitHub, runtime, and UI concerns. It must be split by responsibility while preserving the encrypted preference file and all keys.

Several runtime credentials are files inside the private Linux rootfs (`auth.json`, `~/.gemini`, Git credentials). They are sandboxed by Android app storage but not equivalent to Android Keystore-backed field encryption. The security model must account for backup, export, diagnostics, and root/compromised-device threat boundaries.

### UI

The Compose UI is Android Compose today. Theme primitives and many pure UI components are suitable for Compose Multiplatform. Android-specific surfaces must remain platform-specific:

- default assistant
- wake word service
- foreground service
- exact alarms/schedule execution
- ADB
- Android widgets
- SAF permission flows
- battery optimization and notification permission screens

iOS-specific surfaces require native integrations for local network permission, Bonjour, security-scoped folders, Keychain, speech, App Intents, and WidgetKit. Problematic text input or lifecycle integrations may use SwiftUI/UIKit wrappers without rewriting the whole app.

### Scheduling and background work

`ScheduleManager` and `ScheduleExecutionService` are Android platform functionality. The schedule domain model and list/edit UI can be shared later. Android exact execution semantics cannot be promised on iOS. iOS must use supported notification/BGTask mechanisms and clearly communicate that execution is opportunistic.

### Voice, TTS, wake word, ADB, assistant and widgets

These are platform implementations. Common interfaces and capability flags are appropriate; code movement is not.

## Migration classification

| Subsystem | Classification | Rationale / prerequisite |
|---|---:|---|
| OpenCode API data models | 1 | pure kotlinx.serialization Kotlin |
| OpenCode event parser | 1 | pure Kotlin/serialization |
| session merge helpers | 1 | pure collections/data |
| RuntimeCapabilities | 1 | pure data; expand semantics first |
| provider/permission/question/MCP models | 1–2 | pure or lightly coupled |
| Claude stream parser | 2 | replace UUID/JVM time |
| Antigravity stream parser | 2 | replace UUID/JVM time |
| OpenCode API client | 3 | OkHttp to Ktor contract migration |
| SSE transport/reconnect | 3 | transport abstraction and contract tests |
| remote backend | 3 | Ktor, shared errors/auth, lifecycle abstraction |
| file viewer models | 2 | pure display models |
| file access implementations | 4 | WorkspaceAccess/Okio abstraction |
| Git status/diff display | 2–4 | models can move; process/files stay platform/remote |
| current `WorkspaceRef` | 7 | path-only design must be replaced |
| Android PRoot runtime | 5 | Android/Linux process and file APIs |
| local runtime installer/updater/rollback | 5, 9, 10 | Android, integrity and redistribution requirements |
| foreground service/notifications | 5 | Android platform |
| ADB/default assistant/wake word | 5 | Android platform |
| Android widget | 5 | Android platform |
| iOS Keychain/Bonjour/speech/TTS | 6 | new native implementations |
| iOS App Intents/WidgetKit | 6 | new native targets/extensions |
| iOS VM host | 6, 9, 10 | separate experimental track |
| Room DB/DAO/entities | 8 | SQLDelight migration with fixtures |
| SecureSettingsRepository | 8, 9 | responsibility split + encrypted migration |
| runtime auth/rootfs files | 9 | secrets and backup/export policy |
| bundled CLI/rootfs/native libraries | 10 | component-level licenses/terms |
| Compose theme/primitives | 2 | KMP resource and API adjustments |
| major ViewModels | 2–5 | separate domain state from Android services |
| schedule domain/UI | 2 | execution remains platform-specific |
| schedule execution service | 5 | Android-only semantics |

Classification key:

1. directly movable to `commonMain`
2. commonizable with small changes
3. commonizable after network-library change
4. commonizable after file/workspace abstraction
5. keep in Android-specific layer
6. new iOS implementation required
7. deprecate/redesign
8. data migration required
9. security redesign required
10. license review required

## Old-name classification

### 1. User-visible; change to SmaCode now

- launcher/application label
- logo content description
- onboarding/default-assistant copy
- GitHub Star/support copy
- visible Compose brand text
- diagnostics and crash report product heading
- README and repository links
- public user agent where it identifies the new product

### 2. Retain for existing data compatibility

- `com.yugahashimoto.andcode` applicationId/namespace
- encrypted preferences names and keys
- Room database name once confirmed
- notification channel IDs
- `andcode_schedule_runs`
- existing deep links and intent actions
- runtime directories and `and-code` context paths
- `Pictures/AndCode` persisted media location
- signing variable names
- migration and update journal names

### 3. Internal names; migrate incrementally

- `AndCodeApplication`
- `AndCodeVoiceSession`
- `AndCodeComponents`
- `Theme.AndCode`
- internal color/token identifiers
- test fixture names and historical design titles

These do not change user data or product presentation. Rename only in dedicated mechanical pull requests without simultaneous behavior changes.

### 4. External/storage/protocol compatibility; do not change without migration

- OpenCode server event and route names
- Claude/Antigravity output fields
- runtime config filenames expected by external CLIs
- QR/deep-link payloads already distributed
- old repository URLs embedded in historical messages/test parser fixtures
- legacy runtime paths, config filenames and external protocol fields

## Immediate risks

1. The current runtime abstraction names OpenCode while representing three agents.
2. Workspace identity is a path string.
3. `SecureSettingsRepository` has too many responsibilities.
4. Room schema export is disabled.
5. remote transport and event lifecycle are OkHttp/JVM-specific.
6. local agent binary redistribution terms require confirmation.
7. no iOS source, simulator baseline, signing team, or bundle identifier validation exists.
8. no physical device was available for regression testing in this session.
