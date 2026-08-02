# SmaCode Issue #4: Agent Backend and Runtime Host Adapters

## Scope

This plan is for Issue #4 only, implemented on `refactor/smacode-agent-backend`, and follows
Phase 3 of `docs/architecture/smacode/migration-plan.md` and ADR 0004. It adds agent-neutral
common contracts and Android adapters without moving the existing runtime implementation.

This is an adapter migration, not an implementation rewrite. The first vertical slice covers:

- runtime and agent health;
- session listing, lookup, and creation;
- event streams;
- typed workspace references and workspace listing;
- runtime diagnostics;
- capability discovery and lifecycle state.

Prompt, transcript, provider, MCP, file, VCS, permission, question, command, skill, config,
and other `OpenCodeBackend` methods remain on the legacy interface for this issue. They are not
copied into the common contract prematurely. Existing callers continue to use the old interface
through adapters until later issues migrate them.

## Source Constraints

The implementation must preserve the behavior documented in:

- `docs/architecture/smacode/adr/0004-runtime-api.md`;
- `docs/architecture/smacode/target-architecture.md`;
- `docs/architecture/smacode/migration-plan.md`, Phase 3;
- `app/src/main/java/com/yugahashimoto/andcode/runtime/OpenCodeBackend.kt`;
- `app/src/main/java/com/yugahashimoto/andcode/runtime/RuntimeTarget.kt`;
- `app/src/main/java/com/yugahashimoto/andcode/runtime/RuntimeRegistry.kt`.

The following Android behavior is a hard compatibility requirement, not an implementation detail
that may be simplified:

- `LocalRuntimeInstaller` keeps verified HTTPS downloads, SHA-256 and size validation, staging,
  carry-over of agent homes, multi-agent component metadata, shared Alpine setup, Claude setup,
  Antigravity Debian rootfs setup, Android helper scripts, CA certificates, and PRoot tool setup.
- `LocalRuntimeManager` keeps the operation mutex, ABI checks, metadata validation, process-liveness
  protection, 2.5 second port probe, install/start/stop/reinstall/delete, update checks, automatic
  recovery, and state transitions.
- `LocalRuntimeService` keeps foreground-service refusal handling, notification state mapping,
  command actions, auto-restart, crash backoff, exit monitoring, watchdog recovery, sticky restore,
  and agent selection in `EXTRA_AGENTS`.
- `LocalRuntimeUpdater` keeps atomic binary/metadata swaps, update and rollback journals, staging,
  free-space validation, candidate version validation, activation commit, interrupted-operation
  recovery, and automatic rollback after failed start.
- `LocalRuntimeDiagnosticsCollector` keeps storage/process/log/tool diagnostics, `/proc` process-tree
  RSS calculation, not-installed behavior, log tail limits, and safe per-tool failure reporting.
- `LocalRuntimeTarget`, `ClaudeCodeTarget`, `AntigravityTarget`, and `RemoteRuntimeTarget` keep
  their current health, state, workspace, session, event, permission, question, and capability
  semantics. In particular, connected state must not flap during health refresh and event streams
  must not be restarted merely because state changes.

## Current Surface and Callers

The current `OpenCodeBackend` mixes protocol operations, process/runtime lifecycle, and paths. It
has `health`, sessions, messages, providers, permissions, questions, files, VCS, MCP, config,
commands, skills, and `events`. `RuntimeTarget` additionally exposes `type`, `state`, `agent`,
`capabilities`, `connect`, `disconnect`, and `listWorkspaces`. `RuntimeRegistry` owns target
construction, persisted selection, remote profile failures, per-agent target resolution, and
selection fallback rules.

The initial migration must account for these call sites without changing their behavior:

- `app/src/main/java/com/yugahashimoto/andcode/data/repository/RuntimeCatalogRepository.kt`:
  health, sessions, providers, agents, and workspaces for every selected target.
- `app/src/main/java/com/yugahashimoto/andcode/data/repository/RuntimeActivityRepository.kt`:
  selected-target event streams, retry behavior, state collection, session lookup, permissions,
  questions, and unread/activity state.
- `app/src/main/java/com/yugahashimoto/andcode/feature/chat/ChatViewModel.kt`:
  the legacy backend, events, session lookup, prompt/message and permission APIs.
- `app/src/main/java/com/yugahashimoto/andcode/feature/workspace/WorkspaceExplorerViewModel.kt`
  and `CodeViewerViewModel.kt`: legacy file/workspace operations.
- `app/src/main/java/com/yugahashimoto/andcode/feature/schedule/ScheduleExecutionService.kt`:
  legacy runtime target execution.
- `app/src/main/java/com/yugahashimoto/andcode/runtime/RuntimeRegistry.kt`, settings screens,
  runtime pickers, and navigation: target identity, type, state, agent, and selection.
- Existing fakes in `RuntimeRegistryTest`, `RuntimeCatalogRepositoryTest`,
  `RuntimeActivityRepositoryTest`, `ChatViewModelTest`, `ChatViewModelQuestionTest`,
  `WorkspaceExplorerViewModelTest`, `CodeViewerViewModelTest`, and `McpViewModelTest`.

## Common Contract Location

Add the contracts and their pure models under one package in the existing module:

`shared/src/commonMain/kotlin/com/yugahashimoto/andcode/agent/`

Do not create another Gradle module. Keep protocol-neutral contracts in `commonMain`; keep
OpenCode-specific models and parsers in their current shared package until a later migration. The
common API may import coroutines `Flow`/`StateFlow` and existing pure shared models, but it must not
import app classes.

### Identity and capabilities

Add `AgentBackend.kt`:

```kotlin
package com.yugahashimoto.andcode.agent

enum class BackendKind { LOCAL, REMOTE }

data class AgentDescriptor(
    val id: String,
    val displayName: String,
    val kind: BackendKind,
    val agentId: String? = null,
)

data class AgentCapabilities(
    val sessions: Boolean = true,
    val events: Boolean = true,
    val workspaces: Boolean = true,
    val diagnostics: Boolean = false,
    val prompt: Boolean = false,
    val permissions: Boolean = false,
    val questions: Boolean = false,
    val providerModelList: Boolean = false,
    val toolEvents: Boolean = false,
    val resume: Boolean = false,
    val forcesQueue: Boolean = false,
)
```

`prompt` is intentionally false by default in this slice. The existing runtime capability
values (`RuntimeCapabilities`) must be mapped without loss, including `forcesQueue`; missing
future operations must be represented as unavailable capabilities rather than guessed from a
class name.

### Health and runtime state

Add `RuntimeHealth.kt`:

```kotlin
data class AgentHealth(
    val healthy: Boolean,
    val version: String,
    val detail: String? = null,
)

sealed interface HostState {
    data object Disconnected : HostState
    data object Connecting : HostState
    data class Connected(val version: String) : HostState
    data class Unavailable(val reason: String) : HostState
    data class Failed(val message: String) : HostState
}

data class RuntimeHealth(
    val health: AgentHealth,
    val state: HostState,
)
```

`HostState` is the platform-neutral replacement for `RuntimeState`. The adapter mapping is exact:

- `RuntimeState.Disconnected` -> `HostState.Disconnected`;
- `RuntimeState.Connecting` -> `HostState.Connecting`;
- `RuntimeState.Connected(version)` -> `HostState.Connected(version)`;
- `RuntimeState.Unavailable(reason)` -> `HostState.Unavailable(reason)`;
- `RuntimeState.Failed(message)` -> `HostState.Failed(message)`.

`AgentHealth` maps `OpenCodeHealth.healthy` and `.version` directly. A failed call remains a
failed `Result` at the adapter boundary; it must not be converted to a successful unhealthy value
unless the legacy target already does so, as `AntigravityTarget.health()` currently does.

### Sessions and events

Add `AgentSession.kt`:

```kotlin
data class AgentSession(
    val id: String,
    val workspaceId: String?,
    val title: String,
    val parentId: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long? = null,
)

data class CreateSessionRequest(
    val title: String? = null,
    val workspaceId: String? = null,
)
```

The adapter maps `OpenCodeSession.id`, `.directory`, `.title`, `.parentId`,
`.time.created`, and `.time.updated` directly. The legacy directory string is represented by the
workspace id during this issue; no path normalization or implicit `/` workspace is added by the
common contract.

Add `AgentEvent.kt`:

```kotlin
import com.yugahashimoto.andcode.core.api.OpenCodeEvent

sealed interface AgentEvent {
    data class Protocol(val event: OpenCodeEvent) : AgentEvent
}
```

This deliberately wraps the existing shared event hierarchy instead of duplicating all event
variants in Issue #4. `Protocol` is a lossless transitional envelope. The legacy adapter unwraps
it, and a future Claude/Antigravity-neutral event model can be introduced behind the same stream
without changing runtime lifecycle contracts. Event ordering, cancellation, retry ownership, and
unknown event preservation remain unchanged.

### Diagnostics

Add `RuntimeDiagnostics.kt`:

```kotlin
data class ProcessDiagnostics(
    val pid: Long?,
    val rssBytes: Long?,
    val uptimeMillis: Long,
    val restartCount: Int,
    val lastExitCode: Int?,
    val lastExitAtMillis: Long?,
)

data class ToolDiagnostic(
    val id: String,
    val label: String,
    val available: Boolean,
    val detail: String,
)

data class RuntimeDiagnostics(
    val state: HostState,
    val version: String?,
    val abi: String?,
    val port: Int?,
    val runtimeBytes: Long?,
    val freeBytes: Long?,
    val process: ProcessDiagnostics?,
    val tools: List<ToolDiagnostic>,
    val logTail: String,
    val collectedAtMillis: Long,
)
```

`LocalRuntimeDiagnostics` maps field-for-field. `LocalRuntimeStatus` maps through the same
`HostState` table, with `NotInstalled` and `UnsupportedAbi` becoming `Unavailable`, `Installing`,
`Starting`, and `Updating` becoming `Connecting`, `Stopped` becoming `Disconnected`, `Ready`
becoming `Connected`, and `Broken` becoming `Failed`. `abi`, port, byte counts, process values,
tool checks, log tail, timestamp, restart count, and exit records must not be dropped. Generic
remote hosts may return null platform metrics and an empty tool list, but must still return a
timestamp and current state.

### Workspace locations

Add `WorkspaceLocation.kt`:

```kotlin
sealed interface WorkspaceLocation {
    data class Remote(val runtimeWorkspaceId: String) : WorkspaceLocation
    data class AndroidAppStorage(val relativePath: String) : WorkspaceLocation
    data class AndroidSafDocument(val documentId: String) : WorkspaceLocation
    data class AndroidProot(val guestPath: String) : WorkspaceLocation
    data class IosApplicationSupport(val relativePath: String) : WorkspaceLocation
    data class IosSecurityScopedBookmark(val bookmarkId: String) : WorkspaceLocation
    data class VmGuest(val guestId: String, val guestPath: String) : WorkspaceLocation
}

data class WorkspaceRef(
    val id: String,
    val runtimeId: String,
    val displayName: String,
    val location: WorkspaceLocation,
)
```

This is the canonical Phase 3 workspace model. Do not put `File`, `Uri`, `Path`, SAF objects,
security-scoped bookmark data, or raw guest handles in it. The current shared
`com.yugahashimoto.andcode.runtime.WorkspaceRef(id, name, path)` remains as a legacy model until
all Android callers have migrated. The adapter maps `id` and `name` directly, sets `runtimeId`
from the target id, and selects a location as follows:

- `RemoteRuntimeTarget`: `WorkspaceLocation.Remote(path)`;
- `LocalRuntimeTarget`: `WorkspaceLocation.AndroidProot(path)`;
- `ClaudeCodeTarget` and `AntigravityTarget`: `WorkspaceLocation.AndroidProot(path)`.

The original `path` is retained as the location payload, including `/workspace` and other guest
paths. Do not convert it to an Android host path in common code.

### Runtime host

Add `RuntimeHost.kt`:

```kotlin
interface RuntimeHost {
    val descriptor: AgentDescriptor
    val capabilities: AgentCapabilities
    val state: StateFlow<HostState>

    suspend fun health(): Result<RuntimeHealth>
    suspend fun start(): Result<HostState>
    suspend fun stop(): Result<HostState>
    suspend fun restart(): Result<HostState>
    suspend fun diagnostics(): Result<RuntimeDiagnostics>
}
```

The host owns execution environment lifecycle only. It does not know prompt protocol details,
UI, or `OpenCodeBackend` methods. `RemoteRuntimeTarget` maps `start`/`stop`/`restart` to its
current connect/disconnect semantics for the first slice. `LocalRuntimeTarget` maps these methods
to the existing manager/service boundary without moving manager code. Installation, update,
rollback, and delete stay Android-specific operations of the legacy service/controller in this
issue; their host adapter may expose them through an Android-only extension, but `RuntimeHost`
must not invent a platform-neutral installer API before those semantics have a common owner.

Add `AgentDriver.kt`:

```kotlin
interface AgentDriver {
    val descriptor: AgentDescriptor
    val capabilities: AgentCapabilities

    suspend fun health(): AgentHealth
    suspend fun listSessions(workspaceId: String? = null): List<AgentSession>
    suspend fun getSession(sessionId: String): AgentSession
    suspend fun createSession(request: CreateSessionRequest): AgentSession
    fun events(): Flow<AgentEvent>
}
```

`AgentDriver` translates an agent protocol and owns no process lifecycle. The first implementation
is `OpenCodeAgentDriver`, which delegates to `OpenCodeBackend` and maps the vertical slice. Claude
and Antigravity remain Android-local drivers behind their existing targets; they must not be
forced into an HTTP/OpenCode abstraction.

Add `AgentBackend.kt` with composition rather than inheritance:

```kotlin
interface AgentBackend {
    val descriptor: AgentDescriptor
    val capabilities: AgentCapabilities
    val host: RuntimeHost
    val driver: AgentDriver
    val workspaceAccess: WorkspaceAccess

    suspend fun health(): Result<RuntimeHealth>
    suspend fun listSessions(workspaceId: String? = null): List<AgentSession>
    suspend fun getSession(sessionId: String): AgentSession
    suspend fun createSession(request: CreateSessionRequest): AgentSession
    fun events(): Flow<AgentEvent>
    suspend fun listWorkspaces(): List<WorkspaceRef>
    suspend fun diagnostics(): Result<RuntimeDiagnostics>
}
```

`AgentBackend` is intentionally the smallest useful composition root. It does not repeat all
legacy operations and does not extend `OpenCodeBackend` or `RuntimeTarget`.

### Workspace access

Add `WorkspaceAccess.kt`:

```kotlin
interface WorkspaceAccess {
    suspend fun listWorkspaces(runtimeId: String): List<WorkspaceRef>
    suspend fun resolve(workspace: WorkspaceRef): WorkspaceRef
}
```

The Android implementation delegates to the existing target's `listWorkspaces` and maps paths.
`resolve` must validate ownership by `runtimeId` and preserve the opaque location. It must not
construct `File` or `Uri` in common code. File listing, reads, search, VCS, and diffs remain on
the legacy backend for this issue.

### Platform service boundaries

Add `PlatformServices.kt` in `commonMain` with opaque, suspendable boundaries only:

```kotlin
interface SecretStore {
    suspend fun read(reference: String): String?
    suspend fun write(reference: String, value: String)
    suspend fun delete(reference: String)
}

interface Preferences {
    fun get(key: String): String?
    fun put(key: String, value: String?)
}

interface WorkspacePicker {
    suspend fun pick(): WorkspaceLocation?
}

interface FolderBookmarkStore {
    suspend fun save(location: WorkspaceLocation): String
    suspend fun resolve(bookmarkId: String): WorkspaceLocation?
    suspend fun remove(bookmarkId: String)
}

interface ClipboardShare {
    suspend fun copy(text: String)
    suspend fun share(text: String, title: String? = null)
}

interface NotificationSink {
    fun show(id: String, title: String, body: String, ongoing: Boolean = false)
    fun dismiss(id: String)
}

interface SpeechServices {
    suspend fun recognize(): String?
    suspend fun speak(text: String)
}

interface ApplicationLifecycle {
    val foreground: Flow<Boolean>
}

interface BackgroundExecution {
    fun request(tag: String, block: suspend () -> Unit)
    fun cancel(tag: String)
}

interface DeepLinksAndQr {
    fun observe(): Flow<String>
    suspend fun scanQr(): String?
}

interface LocalNetworkDiscovery {
    fun discover(): Flow<String>
}

interface SecureDeviceInfo {
    fun randomBytes(size: Int): ByteArray
    fun value(name: String): String?
}

data class PlatformServices(
    val secrets: SecretStore,
    val preferences: Preferences,
    val workspacePicker: WorkspacePicker,
    val bookmarks: FolderBookmarkStore,
    val clipboardShare: ClipboardShare,
    val notifications: NotificationSink,
    val speech: SpeechServices,
    val lifecycle: ApplicationLifecycle,
    val background: BackgroundExecution,
    val deepLinksAndQr: DeepLinksAndQr,
    val localNetwork: LocalNetworkDiscovery,
    val device: SecureDeviceInfo,
)
```

These interfaces define ownership and data shape only. Android implementations may use `Context`,
Keystore, SAF, foreground services, notifications, or `Uri` in `androidMain`/`app`; iOS
implementations may use Keychain, security-scoped bookmarks, SwiftUI/UIKit, and Bonjour in
`iosMain`/`iosApp`. None of those types cross the common boundary. Secret values never enter
`WorkspaceRef`, runtime diagnostics, preferences, or SQLDelight models.

## Adapter Design

Keep pure contract models and any mapping helpers that accept only shared models under
`shared/src/commonMain/kotlin/com/yugahashimoto/andcode/agent/`. All adapters that reference the
legacy Android interfaces live under
`app/src/main/java/com/yugahashimoto/andcode/runtime/agent/`; they are not commonMain code.
This distinction is required by the dependency-cycle guard.

### `app/.../runtime/agent/LegacyOpenCodeBackendAdapter.kt`

```kotlin
class LegacyOpenCodeBackendAdapter(
    private val legacy: com.yugahashimoto.andcode.runtime.OpenCodeBackend,
    private val host: RuntimeHost,
    private val workspaceAccess: WorkspaceAccess,
) : AgentBackend
```

It maps health, sessions, creation, events, workspaces, and diagnostics only. The adapter may
expose an explicit `legacyBackend` property to migrated Android callers, but common callers must
not cast back to it. Every non-slice legacy method remains available by retaining the original
object at existing call sites.

### `app/.../runtime/agent/OpenCodeAgentDriver.kt`

```kotlin
class OpenCodeAgentDriver(
    private val legacy: com.yugahashimoto.andcode.runtime.OpenCodeBackend,
) : AgentDriver
```

Map `BackendKind`, id, display name, health, session directory, title, parent and timestamps,
and wrap each `OpenCodeEvent` in `AgentEvent.Protocol`. `getSession` must preserve the existing
`Session not found` failure. `events()` must return a cold flow that delegates to the legacy flow,
not a new retrying or buffering flow.

### `app/.../runtime/agent/LegacyRuntimeTargetHostAdapter.kt`

```kotlin
class LegacyRuntimeTargetHostAdapter(
    private val legacy: com.yugahashimoto.andcode.runtime.RuntimeTarget,
    private val diagnosticsProvider: (suspend () -> RuntimeDiagnostics)? = null,
) : RuntimeHost
```

Map target identity, `RuntimeType`, `BackendKind`, `LocalAgent`, `RuntimeCapabilities`, and
`StateFlow<RuntimeState>`. `health()` calls `legacy.connect()` and maps the result while preserving
the target's no-flap behavior. `start`, `stop`, and `restart` delegate to Android service/controller
commands where available; they must not call `LocalRuntimeManager` directly from common code.
For a remote target, `start` maps to `connect` and `stop` maps to `disconnect`; `restart` is
stop-then-start. A missing diagnostics provider returns a typed unsupported failure, never fake
metrics.

### `app/.../runtime/agent/LegacyWorkspaceAccessAdapter.kt`

```kotlin
class LegacyWorkspaceAccessAdapter(
    private val target: com.yugahashimoto.andcode.runtime.RuntimeTarget,
) : WorkspaceAccess
```

Map the target's legacy `WorkspaceRef` list using the location rules above. Reject a workspace
whose `runtimeId` does not equal the target id in `resolve`; do not silently retarget it.

### `app/.../runtime/agent/LegacyRuntimeTargetBackendAdapter.kt`

```kotlin
class LegacyRuntimeTargetBackendAdapter(
    private val target: com.yugahashimoto.andcode.runtime.RuntimeTarget,
    private val host: RuntimeHost = LegacyRuntimeTargetHostAdapter(target),
    private val workspaceAccess: WorkspaceAccess = LegacyWorkspaceAccessAdapter(target),
) : AgentBackend
```

This is the bridge used by the registry and the first migrated repositories. It composes the
driver and host adapters but does not make `RuntimeTarget` extend `AgentBackend`. Existing target
methods remain callable on `target` by legacy UI and feature code.

## Registry and Migration Sequence

1. Add the common models and interfaces with no app call-site changes.
2. Add pure common contract tests for session, health, state, capability, workspace-location, and
   event mappings.
3. Add Android adapter tests against fakes before wiring production targets.
4. Add adapter construction at the existing `RuntimeRegistry` boundary. Preserve target ordering,
   selected-id persistence, `unusableProfileIds`, `targetFor(LocalAgent)`, and all fallback rules.
   The registry may expose a parallel `StateFlow<List<AgentBackend>>`/selected backend, but its
   existing `RuntimeTarget` flows remain until all current callers move.
5. Migrate `RuntimeCatalogRepository` health, sessions, and workspaces to `AgentBackend` behind a
   constructor overload or a small repository boundary. Keep provider and agent loading on the
   legacy target in this issue.
6. Migrate `RuntimeActivityRepository` event subscription and session lookup to `AgentBackend`.
   Preserve eager stream opening, retry backoff, no state-churn restart, active-session retention
   across target switches, permission/question handling through the legacy target, and unread
   markers. `AgentEvent.Protocol` must be unwrapped before existing event handling.
7. Migrate diagnostics UI/provider reads to `RuntimeHost.diagnostics()` while retaining the
   existing `LocalRuntimeDiagnostics` screen model until a later UI migration. Map back only at
   the UI boundary if required.
8. Leave `ChatViewModel`, workspace file/code view models, schedule execution, MCP/settings, and
   all provider/message/prompt code on legacy interfaces. Add explicit TODO markers for later
   slices rather than widening `AgentBackend`.
9. After the vertical slice is green, update adapter ownership documentation and only then consider
   removing duplicate target-to-common mapping helpers. No old interface is removed in Issue #4.

## Android Local Runtime Boundary

The Android implementation must add a narrow host facade, for example under
`app/src/main/java/com/yugahashimoto/andcode/runtime/local/AndroidProotRuntimeHost.kt`, that
delegates to existing objects. It may depend on `LocalRuntimeManager`,
`LocalRuntimeServiceController`, and `LocalRuntimeDiagnosticsCollector`, but those classes remain
the owners of behavior.

Required mappings and commands:

- health reads the current target/backend health and current `LocalRuntimeStatus`;
- diagnostics calls `LocalRuntimeDiagnosticsCollector.collect()` and maps every field;
- start uses the existing service `ACTION_START`/manager start path;
- stop uses `ACTION_STOP`/manager stop path;
- restart uses `ACTION_RESTART` or the existing stop/start operation, never a second process;
- install-and-start continues carrying the selected `Set<LocalAgent>` via `EXTRA_AGENTS`;
- update, rollback, reinstall, delete, restore, foreground promotion, auto-restart, watchdog,
  and notification behavior stay on the Android service/controller APIs;
- no host adapter may call `LocalRuntimeInstaller`, `LocalRuntimeUpdater`, or
  `VerifiedRuntimeDownloader` with a new lifecycle sequence or bypass their mutex/recovery logic.

The host facade must be testable with function dependencies so adapter tests do not start a service,
process, socket, downloader, PRoot command, or real notification.

## TDD Plan

Every step is strict RED then GREEN. Do not write the implementation first and retrofit tests.

### RED: common contracts

- Add `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/agent/AgentContractMappingTest.kt`.
- Add failing tests for all `RuntimeState` to `HostState` mappings, including unavailable and
  failed states.
- Add failing tests for `OpenCodeHealth` to `AgentHealth`, session field mapping, create-session
  request mapping, and `AgentEvent.Protocol` ordering/losslessness.
- Add failing tests for capability mapping, including `forcesQueue`, `toolEvents`, permissions,
  questions, provider/model list, and resume.
- Add failing tests for each `WorkspaceLocation` variant and typed workspace identity.
- Add failing tests that common contracts do not accept host paths, `File`, `Uri`, or platform
  objects in public signatures.

### GREEN: common models and pure adapters

- Implement only the common models, interfaces, and pure mapping functions needed by the RED tests.
- Run `./gradlew :shared:jvmTest` and `./gradlew :shared:compileKotlinIosX64` after each contract
  group.
- Keep the existing 79 shared tests green; no existing parser or event fixture behavior may change.

### RED: Android legacy bridges

- Add `app/src/test/java/com/yugahashimoto/andcode/runtime/agent/LegacyAgentAdapterTest.kt`.
- Test `LegacyOpenCodeBackendAdapter` with a fake backend for health, session lookup/create,
  event identity/order, and unsupported diagnostics.
- Test `LegacyRuntimeTargetHostAdapter` with state transitions, no-flap health refresh, capability
  mapping, connect failure propagation, and disconnect mapping.
- Test `LegacyWorkspaceAccessAdapter` for local PRoot, remote, Claude, and Antigravity locations,
  and cross-runtime `resolve` rejection.

### GREEN: Android bridges

- Implement the adapters with fakes only; do not alter local runtime behavior.
- Run the targeted adapter tests and the existing `RuntimeRegistryTest`.

### RED: diagnostics mapping

- Extend `app/src/test/java/com/yugahashimoto/andcode/runtime/local/LocalRuntimeDiagnosticsTest.kt`
  with field-by-field mapping assertions for ready, stopped, not-installed, unsupported ABI,
  updating, and broken statuses.
- Add `AndroidProotRuntimeHostTest.kt` with injected manager/service/diagnostics functions proving
  no direct process, socket, file, installer, or downloader access in the facade.

### GREEN: diagnostics and host wiring

- Implement the Android host facade and diagnostics mapper.
- Keep `LocalRuntimeDiagnosticsCollectorTest`'s existing storage, RSS, log-tail, tool-check, and
  not-installed assertions unchanged.
- Run the local runtime manager/installer/updater/service test suites unchanged.

### RED: repository vertical slice

- Update `RuntimeCatalogRepositoryTest` with a common-backend fake covering health, sessions,
  workspace locations, and selected-runtime replacement.
- Update `RuntimeActivityRepositoryTest` with `AgentEvent.Protocol` events covering eager stream
  subscription, retry, session idle, permission/question preservation through the legacy bridge,
  and state churn.
- Add a regression test proving provider/model loading still uses the legacy target while the
  common catalog slice is active.

### GREEN: one-caller-at-a-time migration

- Wire the catalog repository first, then activity repository, then diagnostics provider.
- Keep each legacy constructor overload until the next caller is green.
- Run the full Android JVM baseline after each caller: 531 app tests must pass.
- Do not migrate chat prompt/message or workspace file APIs in this issue.

## Dependency-Cycle Guard

Enforce this direction:

`app feature/UI -> AgentBackend -> RuntimeHost/AgentDriver/WorkspaceAccess -> platform adapters`

and:

`AgentBackend -> shared common models only`.

The following are prohibited:

- `shared` importing `app` packages, `OpenCodeBackend`, `RuntimeTarget`, `Context`, or Android
  runtime classes;
- `AgentDriver` importing `RuntimeHost`, service/controller classes, UI, or `RuntimeRegistry`;
- `RuntimeHost` importing agent protocol request/response types;
- `WorkspaceAccess` exposing `File`, `Uri`, `Path`, raw bookmarks, or guest process handles;
- platform services importing feature/UI classes;
- legacy adapters calling each other through a cycle rather than depending on injected interfaces;
- common code branching on `android`, `ios`, or OS name strings.

Add `scripts/check_agent_backend_boundaries.py` and run it in CI. It must fail on `android.*`,
`androidx.*`, `Context`, `Uri`, `java.io.File`, `java.nio.file`, `OpenCodeBackend`, or
`RuntimeTarget` imports under `shared/src/commonMain`, and fail if `shared` source references an
`app/src` path or package. Keep `scripts/check_shared_common_bounds.py` enabled as a second guard.

## Verification Gates

The implementation PR must provide command output and classify device-dependent checks:

- `./gradlew :shared:jvmTest` passes with the existing 79 shared tests plus new contract tests;
- `./gradlew test` or the repository's app test task passes with the existing 531 Android tests;
- `./gradlew :app:assembleDebug` passes;
- `./gradlew :app:lintDebug` passes;
- `./gradlew spotlessCheck` passes;
- `./gradlew detekt` passes;
- `python3 scripts/check_shared_common_bounds.py` passes;
- `python3 scripts/check_agent_backend_boundaries.py` passes;
- `./gradlew :shared:linkDebugFrameworkIosX64`, `:shared:linkDebugFrameworkIosArm64`, and
  `:shared:linkDebugFrameworkIosSimulatorArm64` pass;
- Kotlin/Native shared tests compile and execute in GitHub macOS CI on a temporary Simulator;
- Android physical smoke test verifies install/start, OpenCode health, event stream, session
  creation/listing, workspace selection, diagnostics, service restart, update, rollback, and
  recovery behavior;
- Android local runtime remains tested for OpenCode-only, Claude-only, Antigravity-only, and
  multi-agent provisioning where applicable;
- no iOS VM binary or Android-only service dependency is linked into the iOS App Store target.

The baseline is non-negotiable: retain the 531 Android test and 79 shared test counts as the
starting point, then report the new test counts separately. Existing local caveats from
`docs/architecture/smacode/STATUS.md` remain explicit if the local Simulator cannot run; CI must
provide the Apple execution evidence.

## STATUS Update After Implementation

Do not update status while preparing this plan. After Issue #4 implementation is merged, update
`docs/architecture/smacode/STATUS.md` in the implementation PR or its required status follow-up:

- set `Current branch` to `refactor/smacode-agent-backend` while the PR is open, then document the
  merge commit after merge;
- mark Issue #3 as merged only after its actual merge state is confirmed;
- add the Issue #4 PR URL, title, merge state, and implementation commit;
- record the common contracts, legacy adapters, typed workspace locations, and migrated callers;
- report Android test count, shared test count, Android build/lint/static-analysis results, all
  Apple framework link results, and Simulator execution status;
- preserve the list of unverified physical-device/runtime behavior rather than claiming live
  installer, service, update, rollback, or UI coverage without evidence;
- replace `Next exact task` with the exact Issue #5 branch below only after Issue #4 is merged.

## PR, CI, Self-Review, and Merge

For the future implementation PR:

1. Start a fresh worktree from current `origin/main` on `refactor/smacode-agent-backend` after
   Issue #3 is actually merged. Do not build from stale local HEAD.
2. Keep commits limited to Issue #4's contracts, adapters, tests, boundary guard, and required
   status update. No Ktor transport, SQLDelight, UI rewrite, runtime binary changes, or old
   interface removal belongs in this PR.
3. Run the complete verification gates locally where possible and attach exact output, including
   the 531 Android and 79 shared baselines.
4. Inspect the complete diff and all changed public signatures. Self-review specifically for
   commonMain forbidden APIs, dependency cycles, lost event variants, changed workspace paths,
   altered state/no-flap behavior, and bypassed PRoot/service/update/rollback paths.
5. Open a PR against `main` with migration and rollback notes, Android device/simulator
   classification, and a statement that legacy APIs remain intact.
6. Inspect every CI job, including Android static analysis/lint/tests, shared tests, Apple links,
   Xcode/iOS validation, boundary scripts, and commit checks. Do not merge on a partial green.
7. If CI finds a defect, add a focused RED test, fix it, rerun the affected and full gates, and
   update the PR evidence.
8. Merge only after CI is green and self-review is complete. Immediately remove the merged
   worktree and delete its local branch according to `AGENTS.md`.

## Issue #5 Branch

After Issue #4 is merged, create Issue #5 from the resulting `origin/main` in a fresh worktree on
the exact branch:

`feat/smacode-ktor-client`

Issue #5 is Phase 4: common REST/SSE/auth/error contracts, Android OkHttp and iOS Darwin engines,
identical contract tests, incremental endpoint switching, and a rollback feature flag until
equivalence is demonstrated. Do not start that work from the Issue #4 branch or before its PR is
merged.

## Definition of Done

- Agent-neutral common contracts exist with the exact vertical-slice signatures above.
- Runtime lifecycle, protocol translation, workspace access, and platform services have separate
  boundaries.
- Legacy `OpenCodeBackend`, `RuntimeTarget`, `RuntimeRegistry`, and all four concrete targets are
  retained and behaviorally compatible.
- Android local runtime installation, PRoot setup, service/watchdog, update, rollback, recovery,
  and diagnostics behavior is delegated rather than rewritten.
- Health, sessions, events, workspaces, diagnostics, state, and capabilities have tested mappings.
- CommonMain forbidden APIs and dependency cycles are guarded in CI.
- 531 Android tests and 79 shared tests remain green, with new tests reported separately.
- Android and iOS compilation gates pass, with Simulator execution evidence in CI.
- The implementation PR includes status, rollback, self-review, CI, and merge evidence.
- Issue #5 is explicitly handed off to `feat/smacode-ktor-client` only after merge.
