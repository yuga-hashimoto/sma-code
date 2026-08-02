# SmaCode Shared API Models Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Move pure OpenCode API/domain models, events, runtime capabilities, error types, pure merge/mapping logic, event parsing, Claude stream-JSON parsing, and Antigravity stream-JSON parsing from the Android `app` module into the `shared` KMP module `commonMain`. Inject platform-neutral `Clock` and `IdGenerator` abstractions so the parsers carry no JVM-only time or UUID calls. Preserve every serialized field name and every event parsing behavior. Retain all Android adapters and all Android-local OpenCode, Claude Code, and Antigravity runtimes. Keep existing Android tests green by replacing moved parser/model tests with equivalent `commonTest` contract tests.

**Architecture:** The `shared` module already hosts `ProductIdentity` under `com.yugahashimoto.andcode.core` and `RuntimeFeatureFlags` under `com.yugahashimoto.smacode.runtime`. This PR extends the same pattern: pure types move into `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/...` keeping their inherited Kotlin packages so every existing Android import resolves against the shared artifact without import-line edits. New `Clock` and `IdGenerator` interfaces live in `commonMain`; `androidMain` and `iosMain` provide concrete platform objects backed by `System.currentTimeMillis()`/`UUID.randomUUID()` and `NSDate`/`NSUUID` respectively. The two stream-JSON parsers accept injected `Clock` and `IdGenerator` via required constructor parameters. Android runtime call sites (`ClaudeCodeRuntime`, `AntigravityRuntime`) pass `SystemEpochClock` and `UuidIdGenerator` from `androidMain`. The Android `OpenCodeApiClient`, `OpenCodeBackend`, `RuntimeTarget` interface, and all local-runtime controllers stay in `app` because they depend on OkHttp, `java.io.File`, `StateFlow`, or `ConnectionProfile` — those are Phase 3/4 surface.

**Tech Stack:** Kotlin 2.0.21, Kotlin Multiplatform, `kotlinx-serialization-json` 1.7.3, JUnit 4 (Android `app` tests), `kotlin.test` (`shared` `commonTest`), Gradle 8.9, AGP 8.5.2, Compose Multiplatform 1.7.3, Koin 4.0.1.

## Global Constraints

- commonMain must contain no `android.*`, `androidx.*`, `Context`, `Uri`, `java.io.File`, or `java.nio.file` imports. A guard script scans every `commonMain` `.kt` file and fails the build on any forbidden import.
- `androidx.compose.*` is already allowed in `commonMain` (Compose Multiplatform API) but is not needed by any file moved in this PR.
- Serialized field names and `@SerialName` annotations must remain byte-identical so wire compatibility is unchanged.
- Event parsing behavior — envelope unwrapping, unknown-event fallback, malformed-JSON fallback, question-prompt coercion, error description — must remain identical to the current Android `OpenCodeEventParser`.
- Claude and Antigravity parser output (`OpenCodeEvent`, `OpenCodeMessage`, `OpenCodePart`, `OpenCodeMessageInfo`, `OpenCodeTime`, `OpenCodeTodo`) must match the current Android output for every existing fixture.
- Do not delete old APIs until every known call site is migrated. For pure models and the event parser, moving the file migrates all call sites at once because the package is unchanged. For the two stream-JSON parsers, the constructor signature changes, so both call sites (`ClaudeCodeRuntime.kt:284`, `AntigravityRuntime.kt:226`) are updated in the same task.
- Retain all Android adapters: `OpenCodeApiClient`, `OpenCodeBackend`, `RuntimeTarget`, `RuntimeType`, `RuntimeState`, `RuntimeConnectionStore`, `LocalAgent`, all local-runtime controllers, `RemoteOpenCodeBackend`, `RemoteRuntimeTarget`, and all UI/feature/data classes stay in `app`.
- `commonTest` must cover valid, malformed, partial, and unknown event payloads for the event parser, and valid, malformed, partial, and unknown stream-JSON lines for both stream parsers.
- Existing Android tests that do not target moved code must remain green. Tests that target moved code (`OpenCodeEventParserTest`, `ClaudeStreamJsonParserTest`, `AntigravityStreamJsonParserTest`, `SessionAggregationTest`, `WorkspaceDiscoveryTest`) are deleted from `app/src/test` and replaced by equivalent `commonTest` suites using `kotlin.test` assertions.
- `STATUS.md` must identify code moved to `commonMain`, adapters retained in `app`, and unverified runtime behavior.
- Each task is independently testable and ends with a Conventional Commits message. Run Spotless and detekt before the final gate.
- The worktree `refactor/smacode-shared-api-models` already exists and is based on `origin/main`; do not create a new one.

---

### Task 1: Add kotlinx-serialization to the shared module

**Files:**
- Modify: `shared/build.gradle.kts`

**Interfaces:**
- Consumes:
  - `org.jetbrains.kotlin.plugin.serialization` version `2.0.21` declared in root `build.gradle.kts` (`apply false`). ✓ already present.
  - `org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3` — same version `app` uses.
- Produces: `shared` compiles `@Serializable` classes and `Json` usage from `commonMain`.

- [ ] **Step 1: Add the serialization plugin and dependency**

Patch `shared/build.gradle.kts`:

```kotlin
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}
```

In `commonMain.dependencies`, add after the Koin line:

```kotlin
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.components.resources)
            implementation("io.insert-koin:koin-core:4.0.1")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
        }
```

- [ ] **Step 2: Verify the build still passes**

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: `BUILD SUCCESSFUL` with the existing 2 `KmpFoundationTest` tests passing; no new tests yet.

- [ ] **Step 3: Commit**

```bash
git add shared/build.gradle.kts
git commit -m "build: add kotlinx-serialization-json to shared commonMain"
```

---

### Task 2: Move pure OpenCode API domain models to commonMain

**Files:**
- Move: `app/src/main/java/com/yugahashimoto/andcode/core/api/OpenCodeApiModels.kt` → `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/core/api/OpenCodeApiModels.kt`
- Move: `app/src/main/java/com/yugahashimoto/andcode/core/api/OpenCodeProviderAuthModels.kt` → `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/core/api/OpenCodeProviderAuthModels.kt`
- Create: `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/core/api/OpenCodeApiModelsTest.kt`

**Interfaces:**
- Consumes: `kotlinx.serialization.SerialName`, `kotlinx.serialization.Serializable`, `kotlinx.serialization.json.JsonElement` — all available in `commonMain`.
- Produces: all types currently exported by `OpenCodeApiModels.kt` — `OpenCodeHealth`, `OpenCodeTime`, `OpenCodeSession`, `OpenCodeSessionShare`, `OpenCodeSessionTokens`, `OpenCodeCacheTokens`, `OpenCodeModelReference`, `OpenCodeMessageInfo`, `OpenCodePart`, `OpenCodeMessage`, `OpenCodeModel`, `OpenCodeModelLimit`, `OpenCodeProvider`, `ProviderCatalog`, `OpenCodeAgent`, `OpenCodeProject`, `OpenCodePathInfo`, `OpenCodeFileNode`, `OpenCodePatchHunk`, `OpenCodeFilePatch`, `OpenCodeFileContent`, `OpenCodeSearchText`, `OpenCodeSearchSubmatch`, `OpenCodeSearchMatch`, `OpenCodeFileChange`, `OpenCodeTodo`, `OpenCodeVcsInfo`, `PromptRequest`, `PromptAttachment`, `PermissionRequest`, `QuestionOption`, `QuestionPrompt`, `QuestionRequest`, the `OpenCodeEvent` sealed interface hierarchy, `McpServer`, `McpAuthStart`, `McpAuthStatus`, `McpAuthRemoval`, `OpenCodeConfig`, `ConfiguredProvider`, `OpenCodeCommand`, `OpenCodeSkill`, `OpenCodeApiException` — from `commonMain` under package `com.yugahashimoto.andcode.core.api`.
- Produces: `ProviderAuthWhen`, `ProviderAuthOption`, `ProviderAuthPrompt`, `ProviderAuthMethod`, `ProviderAuthAuthorization` from `OpenCodeProviderAuthModels.kt` under the same package.

- [ ] **Step 1: Write failing serialization tests first**

Create `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/core/api/OpenCodeApiModelsTest.kt`:

```kotlin
package com.yugahashimoto.andcode.core.api

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OpenCodeApiModelsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `session preserves projectID and parentID serial names`() {
        val session =
            json.decodeFromString<OpenCodeSession>(
                """{"id":"s1","projectID":"p1","parentID":"p2","title":"T","time":{"created":5}}""",
            )
        assertEquals("s1", session.id)
        assertEquals("p1", session.projectId)
        assertEquals("p2", session.parentId)
        assertEquals(5L, session.time.created)
    }

    @Test
    fun `model reference preserves providerID and modelID serial names`() {
        val ref =
            json.decodeFromString<OpenCodeModelReference>(
                """{"providerID":"opencode","modelID":"deepseek-v4"}""",
            )
        assertEquals("opencode", ref.providerId)
        assertEquals("deepseek-v4", ref.modelId)
    }

    @Test
    fun `message text property concatenates only text parts`() {
        val message =
            OpenCodeMessage(
                info = OpenCodeMessageInfo(id = "m1", sessionId = "s1", role = "user"),
                parts =
                    listOf(
                        OpenCodePart(type = "text", text = "Hello "),
                        OpenCodePart(type = "tool", tool = "bash"),
                        OpenCodePart(type = "text", text = "world"),
                    ),
            )
        assertEquals("Hello world", message.text)
    }

    @Test
    fun `session tokens contextUsed sums input and cache read`() {
        val tokens =
            OpenCodeSessionTokens(input = 100, output = 50, cache = OpenCodeCacheTokens(read = 30, write = 10))
        assertEquals(130L, tokens.contextUsed)
    }

    @Test
    fun `file change displayPath falls back to path when file is null`() {
        val change = OpenCodeFileChange(path = "/repo/src/Main.kt")
        assertEquals("/repo/src/Main.kt", change.displayPath)
    }

    @Test
    fun `api exception carries status code and message`() {
        val error = OpenCodeApiException(404, "not found")
        assertEquals(404, error.statusCode)
        assertEquals("not found", error.message)
    }

    @Test
    fun `provider auth when condition evaluates eq and neq`() {
        val whenCond = ProviderAuthWhen(key = "region", op = "eq", value = "us")
        assertEquals(true, whenCond.matches(mapOf("region" to "us")))
        assertEquals(false, whenCond.matches(mapOf("region" to "jp")))
        val neq = ProviderAuthWhen(key = "region", op = "neq", value = "us")
        assertEquals(true, neq.matches(mapOf("region" to "jp")))
        assertEquals(false, neq.matches(mapOf("region" to "us")))
    }

    @Test
    fun `search match preserves line_number and absolute_offset serial names`() {
        val match =
            json.decodeFromString<OpenCodeSearchMatch>(
                """{"path":{"text":"/a.kt"},"lines":{"text":"val x"},"line_number":3,"absolute_offset":42}""",
            )
        assertEquals(3, match.lineNumber)
        assertEquals(42, match.absoluteOffset)
        assertEquals("/a.kt", match.path.text)
    }

    @Test
    fun `part state map round-trips through serialization`() {
        val part =
            OpenCodePart(
                id = "p1",
                sessionId = "s1",
                messageId = "m1",
                type = "tool",
                state = mapOf("status" to kotlinx.serialization.json.JsonPrimitive("running")),
            )
        val encoded = json.encodeToString(OpenCodePart.serializer(), part)
        val decoded = json.decodeFromString(OpenCodePart.serializer(), encoded)
        assertEquals("running", decoded.state?.get("status")?.let { (it as kotlinx.serialization.json.JsonPrimitive).content })
    }

    @Test
    fun `mcp auth start round-trips authorization url and oauth state`() {
        val start = McpAuthStart(authorizationUrl = "https://auth/x", oauthState = "st")
        val encoded = json.encodeToString(McpAuthStart.serializer(), start)
        val decoded = json.decodeFromString(McpAuthStart.serializer(), encoded)
        assertEquals("https://auth/x", decoded.authorizationUrl)
        assertEquals("st", decoded.oauthState)
    }

    @Test
    fun `nullable optional fields decode to their defaults when absent`() {
        val session = json.decodeFromString<OpenCodeSession>("""{"id":"s1"}""")
        assertEquals("", session.title)
        assertNull(session.parentId)
        assertEquals(0L, session.time.created)
    }
}
```

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: RED — compilation fails because `OpenCodeSession`, `OpenCodeModelReference`, `OpenCodeMessage`, and the other moved model types are not yet in `commonMain` (they still live only in `app`).

- [ ] **Step 2: Move the model files**

```bash
git mv app/src/main/java/com/yugahashimoto/andcode/core/api/OpenCodeApiModels.kt \
       shared/src/commonMain/kotlin/com/yugahashimoto/andcode/core/api/OpenCodeApiModels.kt
git mv app/src/main/java/com/yugahashimoto/andcode/core/api/OpenCodeProviderAuthModels.kt \
       shared/src/commonMain/kotlin/com/yugahashimoto/andcode/core/api/OpenCodeProviderAuthModels.kt
```

Both files move unchanged — identical package, imports, and class bodies. `OpenCodeApiModels.kt` has no `android.*`, `androidx.*`, `Context`, `Uri`, `java.io.File`, or `java.nio.file` imports. Same for `OpenCodeProviderAuthModels.kt`.

- [ ] **Step 3: Verify shared tests pass**

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: GREEN — `OpenCodeApiModelsTest` 11 tests pass plus existing 2 `KmpFoundationTest` tests, 13 total.

- [ ] **Step 4: Verify Android still compiles and tests pass**

Run:

```bash
./gradlew :app:compileDebugKotlin --stacktrace && ./gradlew :app:testDebugUnitTest --stacktrace
```

Expected: GREEN — Android `app` resolves all model imports against `:shared`; all remaining Android tests pass because the package is unchanged. (The `OpenCodeEventParserTest` still in `app` may fail if Task 3 has not moved it yet — it depends on `OpenCodeEventParser` which still lives in `app` at this point. If that test is still present and compiling, it passes; it is not deleted until Task 3.)

- [ ] **Step 5: Run iOS framework link to confirm commonMain compiles for Native**

Run:

```bash
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64 --stacktrace
```

Expected: GREEN — the model file compiles for Kotlin/Native; `kotlinx.serialization` works cross-platform.

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "refactor: move OpenCode API domain models to shared commonMain"
```

---

### Task 3: Move OpenCode event parsing to commonMain

**Files:**
- Move: `app/src/main/java/com/yugahashimoto/andcode/core/api/OpenCodeEventParser.kt` → `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/core/api/OpenCodeEventParser.kt`
- Create: `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/core/api/OpenCodeEventParserTest.kt`
- Delete: `app/src/test/java/com/yugahashimoto/andcode/core/api/OpenCodeEventParserTest.kt`

**Interfaces:**
- Consumes: `kotlinx.serialization.json.Json`, `JsonArray`, `JsonObject`, `JsonPrimitive`, `booleanOrNull`, `jsonObject`, `jsonPrimitive` — all available in `commonMain`.
- Consumes from commonMain (Task 2): `OpenCodeEvent`, `OpenCodeMessageInfo`, `OpenCodePart`, `PermissionRequest`, `QuestionRequest`, `QuestionPrompt`, `QuestionOption`.
- Produces: `class OpenCodeEventParser(private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true })` with `fun parse(raw: String): OpenCodeEvent` — identical signature and behavior to the Android original.

- [ ] **Step 1: Write failing common contract tests first**

Create `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/core/api/OpenCodeEventParserTest.kt`. This replaces the Android test and covers all four payload categories:

```kotlin
package com.yugahashimoto.andcode.core.api

import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenCodeEventParserTest {
    private val parser = OpenCodeEventParser()

    // ---- valid payloads ----

    @Test
    fun `parses server connected event`() {
        val event = parser.parse("""{"type":"server.connected","properties":{}}""")
        assertIs<OpenCodeEvent.ServerConnected>(event)
    }

    @Test
    fun `parses streamed text part update`() {
        val event =
            parser.parse(
                """{"type":"message.part.updated","properties":{"part":{"id":"p1","sessionID":"s1","messageID":"m1","type":"text","text":"Hello"}}}""",
            ) as OpenCodeEvent.MessagePartUpdated
        assertEquals("s1", event.part.sessionId)
        assertEquals("Hello", event.part.text)
    }

    @Test
    fun `parses tool part update preserving state map`() {
        val event =
            parser.parse(
                """{"type":"message.part.updated","properties":{"part":{"id":"p1","sessionID":"s1","messageID":"m1","type":"tool","tool":"bash","callID":"call-1","state":{"status":"running","input":{"command":"ls -la"}}}}}""",
            ) as OpenCodeEvent.MessagePartUpdated
        assertEquals("tool", event.part.type)
        assertEquals("bash", event.part.tool)
        assertEquals("call-1", event.part.callID)
        assertEquals(JsonPrimitive("running"), event.part.state?.get("status"))
    }

    @Test
    fun `parses streamed text delta`() {
        val event =
            parser.parse(
                """{"type":"message.part.delta","properties":{"sessionID":"s1","messageID":"m1","partID":"p1","field":"text","delta":"Hello"}}""",
            ) as OpenCodeEvent.MessagePartDelta
        assertEquals("s1", event.sessionId)
        assertEquals("m1", event.messageId)
        assertEquals("p1", event.partId)
        assertEquals("text", event.field)
        assertEquals("Hello", event.delta)
    }

    @Test
    fun `parses permission request`() {
        val event =
            parser.parse(
                """{"type":"permission.asked","properties":{"id":"perm1","sessionID":"s1","permission":"bash","patterns":["git status"]}}""",
            ) as OpenCodeEvent.PermissionAsked
        assertEquals("perm1", event.request.id)
        assertEquals("bash", event.request.permission)
        assertEquals(listOf("git status"), event.request.patterns)
    }

    @Test
    fun `parses session idle event`() {
        val event = parser.parse("""{"type":"session.idle","properties":{"sessionID":"s1"}}""") as OpenCodeEvent.SessionIdle
        assertEquals("s1", event.sessionId)
    }

    @Test
    fun `parses message updated event`() {
        val event =
            parser.parse(
                """{"type":"message.updated","properties":{"sessionID":"s1","info":{"id":"m1","sessionID":"s1","role":"user","time":{"created":1}}}}""",
            ) as OpenCodeEvent.MessageUpdated
        assertEquals("m1", event.info.id)
        assertEquals("user", event.info.role)
    }

    @Test
    fun `parses permission replied event`() {
        val event =
            parser.parse(
                """{"type":"permission.replied","properties":{"sessionID":"s1","requestID":"perm1","reply":"once"}}""",
            ) as OpenCodeEvent.PermissionReplied
        assertEquals("s1", event.sessionId)
        assertEquals("perm1", event.requestId)
    }

    @Test
    fun `parses session status event`() {
        val event =
            parser.parse(
                """{"type":"session.status","properties":{"sessionID":"s1","status":{"type":"busy"}}}""",
            ) as OpenCodeEvent.SessionStatusChanged
        assertEquals("s1", event.sessionId)
        assertEquals("busy", event.status)
    }

    @Test
    fun `parses question asked with options carrying directory envelope`() {
        val event =
            parser.parse(
                """{"directory":"/workspace/repo","project":"global","payload":{"type":"question.asked","properties":{"id":"q-1","sessionID":"s1","questions":[{"question":"Pick a folder","header":"Folder","options":[{"label":"src","description":"Source code"},{"label":"docs"}],"placeholder":"Type a path","multiple":true}]}}}""",
            ) as OpenCodeEvent.QuestionAsked
        assertEquals("q-1", event.request.id)
        assertEquals("s1", event.request.sessionId)
        assertEquals("/workspace/repo", event.request.directory)
        val prompt = event.request.questions.single()
        assertEquals("Pick a folder", prompt.question)
        assertEquals("Folder", prompt.header)
        assertEquals("Type a path", prompt.placeholder)
        assertTrue(prompt.multiple)
        assertEquals(listOf("src", "docs"), prompt.options.map { it.label })
        assertEquals("Source code", prompt.options.first().description)
    }

    @Test
    fun `question prompts default to single choice and a typed answer`() {
        val event =
            parser.parse(
                """{"type":"question.asked","properties":{"id":"q-4","sessionID":"s1","questions":[{"question":"Run it?","options":[{"label":"Yes"}]},{"question":"Which one?","options":[{"label":"A"}],"custom":false}]}}""",
            ) as OpenCodeEvent.QuestionAsked
        val prompts = event.request.questions
        assertTrue(!prompts.first().multiple)
        assertTrue(prompts.first().custom)
        assertTrue(!prompts.last().custom)
        assertNull(event.request.directory)
    }

    @Test
    fun `parses question asked with primitive string prompts`() {
        val event =
            parser.parse(
                """{"type":"question.asked","properties":{"id":"q-2","sessionID":"s1","questions":["Continue?"]}}""",
            ) as OpenCodeEvent.QuestionAsked
        assertEquals("Continue?", event.request.questions.single().question)
        assertTrue(event.request.questions.single().options.isEmpty())
        assertTrue(!event.request.questions.single().multiple)
    }

    @Test
    fun `unwraps the global event stream envelope`() {
        val event =
            parser.parse(
                """{"directory":"/workspace/project","project":"prj","payload":{"id":"evt_1","type":"message.part.delta","properties":{"sessionID":"s1","messageID":"m1","partID":"p1","field":"text","delta":"Hi"}}}""",
            ) as OpenCodeEvent.MessagePartDelta
        assertEquals("s1", event.sessionId)
        assertEquals("Hi", event.delta)
    }

    @Test
    fun `unwraps a permission request from the global event stream`() {
        val event =
            parser.parse(
                """{"directory":"/workspace/project","payload":{"id":"evt_2","type":"permission.asked","properties":{"id":"perm1","sessionID":"s1","permission":"bash","patterns":["git status"],"metadata":{}}}}""",
            ) as OpenCodeEvent.PermissionAsked
        assertEquals("perm1", event.request.id)
        assertEquals("s1", event.request.sessionId)
    }

    @Test
    fun `session error reports the readable message instead of raw json`() {
        val event =
            parser.parse(
                """{"type":"session.error","properties":{"sessionID":"s1","error":{"name":"ProviderAuthError","data":{"message":"missing api key"}}}}""",
            ) as OpenCodeEvent.SessionError
        assertEquals("s1", event.sessionId)
        assertEquals("ProviderAuthError: missing api key", event.message)
    }

    // ---- malformed payloads ----

    @Test
    fun `not-json input becomes unknown with type invalid`() {
        val event = parser.parse("not json at all")
        assertIs<OpenCodeEvent.Unknown>(event)
        assertEquals("invalid", event.type)
    }

    @Test
    fun `missing type field becomes unknown with type missing-type`() {
        val event = parser.parse("""{"properties":{"value":1}}""")
        assertIs<OpenCodeEvent.Unknown>(event)
        assertEquals("missing-type", event.type)
    }

    // ---- partial payloads ----

    @Test
    fun `malformed question event becomes unknown instead of throwing`() {
        val event = parser.parse("""{"type":"question.asked","properties":{}}""")
        assertIs<OpenCodeEvent.Unknown>(event)
        assertEquals("question.asked", event.type)
    }

    @Test
    fun `question event with no valid nested prompts becomes unknown`() {
        val event =
            parser.parse(
                """{"type":"question.asked","properties":{"id":"q-3","sessionID":"s1","questions":[{},{"options":[{"description":"Missing label"}]},42]}}""",
            )
        assertIs<OpenCodeEvent.Unknown>(event)
        assertEquals("question.asked", event.type)
    }

    @Test
    fun `session error with null sessionID does not crash`() {
        val event = parser.parse("""{"type":"session.error","properties":{}}""") as OpenCodeEvent.SessionError
        assertNull(event.sessionId)
        assertNull(event.message)
    }

    // ---- unknown payloads ----

    @Test
    fun `keeps unknown event without crashing`() {
        val event = parser.parse("""{"type":"future.event","properties":{"value":1}}""")
        assertIs<OpenCodeEvent.Unknown>(event)
        assertEquals("future.event", event.type)
    }

    @Test
    fun `unknown event preserves the raw json`() {
        val raw = """{"type":"unknown.event","properties":{"x":1}}"""
        val event = parser.parse(raw) as OpenCodeEvent.Unknown
        assertEquals("unknown.event", event.type)
        assertEquals(raw, event.rawJson)
    }
}
```

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: RED — `OpenCodeEventParser` and `OpenCodeEvent` are not yet in `commonMain` together (`OpenCodeEvent` was moved in Task 2, but `OpenCodeEventParser` is still in `app`).

- [ ] **Step 2: Move the event parser**

```bash
git mv app/src/main/java/com/yugahashimoto/andcode/core/api/OpenCodeEventParser.kt \
       shared/src/commonMain/kotlin/com/yugahashimoto/andcode/core/api/OpenCodeEventParser.kt
```

The file moves unchanged — identical package, imports, and body. It imports only `kotlinx.serialization.json.*`, no Android/JVM-platform types.

- [ ] **Step 3: Delete the old Android test**

```bash
git rm app/src/test/java/com/yugahashimoto/andcode/core/api/OpenCodeEventParserTest.kt
```

The Android `OpenCodeApiClientTest` and `ChatStreamDecodingTest` still reference `OpenCodeEventParser` and `OpenCodeEvent` — those imports resolve against `:shared` now, unchanged.

- [ ] **Step 4: Verify shared tests pass**

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: GREEN — `OpenCodeEventParserTest` 22 tests pass, plus `OpenCodeApiModelsTest` 11 and `KmpFoundationTest` 2, 35 total in `:shared`.

- [ ] **Step 5: Verify Android compiles and remaining tests pass**

Run:

```bash
./gradlew :app:compileDebugKotlin --stacktrace && ./gradlew :app:testDebugUnitTest --stacktrace
```

Expected: GREEN — `OpenCodeApiClientTest` and `ChatStreamDecodingTest` resolve `OpenCodeEventParser` from `:shared` and pass; the deleted `OpenCodeEventParserTest` is no longer compiled.

- [ ] **Step 6: Verify iOS Native compilation**

Run:

```bash
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64 --stacktrace
```

Expected: GREEN.

- [ ] **Step 7: Commit**

```bash
git add -A
git commit -m "refactor: move OpenCode event parsing to shared commonMain"
```

---

### Task 4: Define platform-neutral Clock and IdGenerator abstractions

**Files:**
- Create: `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/core/api/Clock.kt`
- Create: `shared/src/androidMain/kotlin/com/yugahashimoto/andcode/core/api/SystemEpochClock.kt`
- Create: `shared/src/androidMain/kotlin/com/yugahashimoto/andcode/core/api/UuidIdGenerator.kt`
- Create: `shared/src/iosMain/kotlin/com/yugahashimoto/andcode/core/api/SystemEpochClock.kt`
- Create: `shared/src/iosMain/kotlin/com/yugahashimoto/andcode/core/api/UuidIdGenerator.kt`

**Interfaces:**
- Produces (commonMain):

```kotlin
package com.yugahashimoto.andcode.core.api

/** Platform-neutral wall-clock used by stream parsers to timestamp message info. */
interface Clock {
    fun nowEpochMillis(): Long
}

/** Platform-neutral unique id generator used by stream parsers for synthetic message/part ids. */
interface IdGenerator {
    fun newId(): String
}
```

- Produces (androidMain):

```kotlin
package com.yugahashimoto.andcode.core.api

import java.util.UUID

object SystemEpochClock : Clock {
    override fun nowEpochMillis(): Long = System.currentTimeMillis()
}

object UuidIdGenerator : IdGenerator {
    override fun newId(): String = UUID.randomUUID().toString()
}
```

- Produces (iosMain):

```kotlin
package com.yugahashimoto.andcode.core.api

import platform.Foundation.NSDate
import platform.Foundation.NSUUID
import platform.Foundation.timeIntervalSince1970

object SystemEpochClock : Clock {
    override fun nowEpochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()
}

object UuidIdGenerator : IdGenerator {
    override fun newId(): String = NSUUID().UUIDString
}
```

- Consumes: `java.util.UUID` (androidMain), `platform.Foundation.NSDate`/`NSUUID` (iosMain). Both are platform-specific and never imported by `commonMain`.

- [ ] **Step 1: Write failing test that the abstractions exist and a fixed clock/id work**

Create `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/core/api/ClockAndIdGeneratorTest.kt`:

```kotlin
package com.yugahashimoto.andcode.core.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClockAndIdGeneratorTest {
    @Test
    fun `fixed clock reports the configured millis`() {
        val clock = object : Clock { override fun nowEpochMillis() = 1234567890L }
        assertEquals(1234567890L, clock.nowEpochMillis())
    }

    @Test
    fun `fixed id generator reports the configured id`() {
        val ids = object : IdGenerator { override fun newId() = "fixed-id" }
        assertEquals("fixed-id", ids.newId())
    }

    @Test
    fun `clock and id generator are referentially stable as interfaces`() {
        val clock: Clock = object : Clock { override fun nowEpochMillis() = 0L }
        val ids: IdGenerator = object : IdGenerator { override fun newId() = "x" }
        assertTrue(clock is Clock)
        assertTrue(ids is IdGenerator)
    }
}
```

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: RED — `Clock` and `IdGenerator` do not exist yet.

- [ ] **Step 2: Create the commonMain interfaces**

Create `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/core/api/Clock.kt` with the two interfaces above.

- [ ] **Step 3: Create androidMain platform objects**

Create `shared/src/androidMain/kotlin/com/yugahashimoto/andcode/core/api/SystemEpochClock.kt` and `UuidIdGenerator.kt` with the bodies above.

- [ ] **Step 4: Create iosMain platform objects**

Create `shared/src/iosMain/kotlin/com/yugahashimoto/andcode/core/api/SystemEpochClock.kt` and `UuidIdGenerator.kt` with the bodies above.

- [ ] **Step 5: Verify tests pass on Android JVM**

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: GREEN — `ClockAndIdGeneratorTest` 3 tests pass; 38 total in `:shared`.

- [ ] **Step 6: Verify iOS Native links**

Run:

```bash
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64 --stacktrace
```

Expected: GREEN — `NSDate`/`NSUUID` resolve on Kotlin/Native.

- [ ] **Step 7: Commit**

```bash
git add -A
git commit -m "feat: add platform-neutral Clock and IdGenerator abstractions"
```

---

### Task 5: Move Claude stream-JSON parsing to commonMain with injected Clock and IdGenerator

**Files:**
- Move: `app/src/main/java/com/yugahashimoto/andcode/runtime/local/ClaudeStreamJsonParser.kt` → `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/runtime/local/ClaudeStreamJsonParser.kt`
- Create: `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/runtime/local/ClaudeStreamJsonParserTest.kt`
- Delete: `app/src/test/java/com/yugahashimoto/andcode/runtime/local/ClaudeStreamJsonParserTest.kt`

**Interfaces:**
- Consumes from commonMain: `OpenCodeEvent`, `OpenCodeMessage`, `OpenCodeMessageInfo`, `OpenCodePart`, `OpenCodeTime`, `OpenCodeTodo`, `Clock`, `IdGenerator`, `kotlinx.serialization.json.Json`.
- Produces: `class ClaudeStreamJsonParser(private val sessionId: String, private val json: Json, private val clock: Clock, private val idGenerator: IdGenerator)` with `fun parse(line: String): Parsed` where `data class Parsed(...)` is identical to the current Android version. The OLD constructor signature `ClaudeStreamJsonParser(sessionId, json)` is replaced; its only production call site is migrated in this task.

**Constructor changes from the current Android file:**

- Add constructor parameters `clock: Clock` and `idGenerator: IdGenerator` after `json: Json`.
- Replace `System.currentTimeMillis()` (line 181 area, `now()` function) with `clock.nowEpochMillis()`.
- Replace `UUID.randomUUID()` in `newMessageId()` with `idGenerator.newId()` → `"claude-${idGenerator.newId()}"`.
- Replace `UUID.randomUUID()` in `parseContentBlock` fallback `partId` with `idGenerator.newId()`.
- Remove `import java.util.UUID`.
- All other logic (type dispatch, content block parsing, TodoWrite parsing, partial delta, result parsing, error/idle emission) is byte-identical.

The moved `now()` becomes:

```kotlin
private fun now(): OpenCodeTime {
    val timestamp = clock.nowEpochMillis()
    return OpenCodeTime(timestamp, timestamp)
}
```

The moved `newMessageId()` becomes:

```kotlin
private fun newMessageId(): String = "claude-${idGenerator.newId()}"
```

The moved `parseContentBlock` `partId` fallback becomes:

```kotlin
val partId = block.string("id") ?: "$messageId-${block.string("tool_use_id") ?: idGenerator.newId()}"
```

- [ ] **Step 1: Write failing common contract tests first**

Create `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/runtime/local/ClaudeStreamJsonParserTest.kt`:

```kotlin
package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.core.api.Clock
import com.yugahashimoto.andcode.core.api.IdGenerator
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test assertNull
import kotlin.test.assertTrue

class ClaudeStreamJsonParserTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val clock = object : Clock { override fun nowEpochMillis() = 1_700_000_000_000L }
    private val ids = object : IdGenerator { override fun newId() = "generated-id" }

    private fun parser() = ClaudeStreamJsonParser("session-1", json, clock, ids)

    // ---- valid line types ----

    @Test
    fun `reads the session id, model and catalogue from the init line`() {
        val parsed =
            parser().parse(
                """{"type":"system","subtype":"init","session_id":"abc","model":"claude-sonnet-5","slash_commands":["/review","/ship"],"skills":["pdf"]}""",
            )
        assertEquals("abc", parsed.claudeSessionId)
        assertEquals("claude-sonnet-5", parsed.resolvedModel)
        assertEquals(listOf("/review", "/ship"), parsed.slashCommands)
        assertEquals(listOf("pdf"), parsed.skills)
    }

    @Test
    fun `turns assistant text into a message part`() {
        val parsed =
            parser().parse(
                """{"type":"assistant","message":{"id":"m1","model":"claude-opus-5","content":[{"type":"text","text":"hi"}]}}""",
            )
        assertEquals("claude-opus-5", parsed.resolvedModel)
        assertEquals(1, parsed.messages.size)
        assertEquals("assistant", parsed.messages[0].info.role)
        assertEquals("hi", parsed.messages[0].parts[0].text)
    }

    @Test
    fun `assistant message info carries the injected clock timestamp`() {
        val parsed =
            parser().parse(
                """{"type":"assistant","message":{"id":"m1","content":[{"type":"text","text":"hi"}]}}""",
            )
        assertEquals(1_700_000_000_000L, parsed.messages[0].info.time.created)
        assertEquals(1_700_000_000_000L, parsed.messages[0].info.time.updated)
    }

    @Test
    fun `reports tool results as assistant activity rather than a user turn`() {
        val parsed =
            parser().parse(
                """{"type":"user","message":{"id":"m2","content":[{"type":"tool_result","tool_use_id":"t1","content":"done"}]}}""",
            )
        assertEquals("assistant", parsed.messages.single().info.role)
        assertEquals("t1", parsed.messages.single().parts.single().callID)
    }

    @Test
    fun `takes the todo list from a TodoWrite call`() {
        val parsed =
            parser().parse(
                """{"type":"assistant","message":{"id":"m3","content":[{"type":"tool_use","id":"t2","name":"TodoWrite","input":{"todos":[{"content":"Write tests","status":"in_progress","priority":"high"},{"content":"Ship","status":"pending"}]}}]}}""",
            )
        val todos = requireNotNull(parsed.todos)
        assertEquals(listOf("Write tests", "Ship"), todos.map { it.content })
        assertEquals(listOf("in_progress", "pending"), todos.map { it.status })
        assertEquals("medium", todos[1].priority)
    }

    @Test
    fun `leaves the todo list untouched for other tools`() {
        val parsed = parser().parse("""{"type":"assistant","message":{"id":"m4","content":[{"type":"tool_use","id":"t3","name":"Read"}]}}""")
        assertNull(parsed.todos)
    }

    @Test
    fun `streams partial text against the message being written`() {
        val parser = parser()
        parser.parse("""{"type":"assistant","message":{"id":"m5","content":[{"type":"text","text":""}]}}""")
        val parsed = parser.parse("""{"type":"stream_event","event":{"delta":{"type":"text_delta","text":"chunk"}}}""")
        val delta = parsed.events.single() as OpenCodeEvent.MessagePartDelta
        assertEquals("m5", delta.messageId)
        assertEquals("chunk", delta.delta)
        assertEquals("text", delta.field)
    }

    @Test
    fun `finishes the turn on a successful result`() {
        val parsed = parser().parse("""{"type":"result","subtype":"success","session_id":"abc"}""")
        assertTrue(parsed.turnFinished)
        assertNull(parsed.errorMessage)
        assertTrue(parsed.events.single() is OpenCodeEvent.SessionIdle)
    }

    @Test
    fun `successful result carrying response text idles without error`() {
        val parsed =
            parser().parse(
                """{"type":"result","subtype":"success","result":"Done","session_id":"abc"}""",
            )
        assertTrue(parsed.turnFinished)
        assertNull(parsed.errorMessage)
        assertTrue(parsed.events.single() is OpenCodeEvent.SessionIdle)
    }

    @Test
    fun `surfaces a failed result as an error and then idles`() {
        val parsed = parser().parse("""{"type":"result","subtype":"error_during_execution","result":"boom"}""")
        assertEquals("boom", parsed.errorMessage)
        assertTrue(parsed.events.first() is OpenCodeEvent.SessionError)
        assertTrue(parsed.events.last() is OpenCodeEvent.SessionIdle)
    }

    @Test
    fun `tool_use block produces a running tool part with callID equal to partId`() {
        val parsed =
            parser().parse(
                """{"type":"assistant","message":{"id":"m6","content":[{"type":"tool_use","id":"t6","name":"bash","input":{"cmd":"ls"}}]}}""",
            )
        val part = parsed.messages[0].parts[0]
        assertEquals("tool", part.type)
        assertEquals("bash", part.tool)
        assertEquals("t6", part.callID)
        assertEquals("t6", part.id)
    }

    // ---- malformed lines ----

    @Test
    fun `ignores a line that is not JSON`() {
        val parsed = parser().parse("not json at all")
        assertTrue(parsed.events.isEmpty())
        assertTrue(parsed.messages.isEmpty())
    }

    @Test
    fun `ignores a line that is a JSON array rather than an object`() {
        val parsed = parser().parse("""[1,2,3]""")
        assertTrue(parsed.events.isEmpty())
        assertTrue(parsed.messages.isEmpty())
    }

    // ---- partial lines ----

    @Test
    fun `assistant message with no content blocks produces no parts`() {
        val parsed =
            parser().parse("""{"type":"assistant","message":{"id":"m7","content":[]}}""")
        assertTrue(parsed.messages.isEmpty())
    }

    @Test
    fun `tool_use block with no name defaults to tool`() {
        val parsed =
            parser().parse(
                """{"type":"assistant","message":{"id":"m8","content":[{"type":"tool_use","id":"t8"}]}}""",
            )
        assertEquals("tool", parsed.messages[0].parts[0].tool)
    }

    @Test
    fun `stream_event without a delta produces no events`() {
        val parsed = parser().parse("""{"type":"stream_event","event":{"delta":null}}""")
        assertTrue(parsed.events.isEmpty())
    }

    @Test
    fun `result with unknown subtype remains an error and then idles`() {
        val parsed = parser().parse("""{"type":"result","subtype":"weird","session_id":"abc"}""")
        assertTrue(parsed.turnFinished)
        assertEquals("weird", parsed.errorMessage)
        assertTrue(parsed.events.first() is OpenCodeEvent.SessionError)
        assertTrue(parsed.events.last() is OpenCodeEvent.SessionIdle)
    }

    // ---- unknown line types ----

    @Test
    fun `unknown top-level type produces an empty parsed result`() {
        val parsed = parser().parse("""{"type":"something_else","data":{}}""")
        assertTrue(parsed.events.isEmpty())
        assertTrue(parsed.messages.isEmpty())
        assertNull(parsed.claudeSessionId)
    }
}
```

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: RED — `ClaudeStreamJsonParser` is not yet in `commonMain` and does not accept `clock`/`idGenerator`.

- [ ] **Step 2: Move and adapt the parser**

```bash
git mv app/src/main/java/com/yugahashimoto/andcode/runtime/local/ClaudeStreamJsonParser.kt \
       shared/src/commonMain/kotlin/com/yugahashimoto/andcode/runtime/local/ClaudeStreamJsonParser.kt
```

Then edit the moved file:
- Add `import com.yugahashimoto.andcode.core.api.Clock` and `import com.yugahashimoto.andcode.core.api.IdGenerator`.
- Remove `import java.util.UUID`.
- Add constructor params `private val clock: Clock,` and `private val idGenerator: IdGenerator,` after `private val json: Json,`.
- Update `now()`, `newMessageId()`, and `parseContentBlock` as specified above.
- Preserve result classification exactly: `subtype == "success"` remains successful even when `result` contains response text; explicit errors and non-success subtypes emit `SessionError`. The only additional robustness change allowed is treating a non-object or `null` stream `delta` as an empty parsed result instead of throwing.

- [ ] **Step 3: Delete the old Android test**

```bash
git rm app/src/test/java/com/yugahashimoto/andcode/runtime/local/ClaudeStreamJsonParserTest.kt
```

- [ ] **Step 4: Migrate the Android call site in the same task**

Edit `app/src/main/java/com/yugahashimoto/andcode/runtime/local/ClaudeCodeRuntime.kt`:
- Add imports:
  ```kotlin
  import com.yugahashimoto.andcode.core.api.Clock
  import com.yugahashimoto.andcode.core.api.IdGenerator
  import com.yugahashimoto.andcode.core.api.SystemEpochClock
  import com.yugahashimoto.andcode.core.api.UuidIdGenerator
  ```
- Change line 284 from:
  ```kotlin
  val parser = ClaudeStreamJsonParser(sessionId, json)
  ```
  to:
  ```kotlin
  val parser = ClaudeStreamJsonParser(sessionId, json, SystemEpochClock, UuidIdGenerator)
  ```

This is the only call site for `ClaudeStreamJsonParser`; updating it in the same task satisfies the "do not delete old APIs until every known call site is migrated" contract.

- [ ] **Step 5: Verify shared tests pass**

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: GREEN — `ClaudeStreamJsonParserTest` 18 tests pass; running total in `:shared` 56.

- [ ] **Step 6: Verify Android compiles and tests pass**

Run:

```bash
./gradlew :app:compileDebugKotlin --stacktrace
```

Expected: GREEN — `ClaudeCodeRuntime.kt` now passes `SystemEpochClock` and `UuidIdGenerator` to the 4-arg constructor; both resolve from `:shared` `androidMain`.

- [ ] **Step 7: Verify iOS Native links**

Run:

```bash
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64 --stacktrace
```

Expected: GREEN — the parser uses only `commonMain` types and `Clock`/`IdGenerator` interfaces; no JVM imports remain.

- [ ] **Step 8: Commit**

```bash
git add -A
git commit -m "refactor: move Claude stream-JSON parser to commonMain with injected Clock and IdGenerator"
```

---

### Task 6: Move Antigravity stream-JSON parsing to commonMain with injected Clock and IdGenerator

**Files:**
- Move: `app/src/main/java/com/yugahashimoto/andcode/runtime/local/AntigravityStreamJsonParser.kt` → `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/runtime/local/AntigravityStreamJsonParser.kt`
- Create: `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/runtime/local/AntigravityStreamJsonParserTest.kt`
- Delete: `app/src/test/java/com/yugahashimoto/andcode/runtime/local/AntigravityStreamJsonParserTest.kt`

**Interfaces:**
- Consumes from commonMain: `OpenCodeEvent`, `OpenCodeMessage`, `OpenCodeMessageInfo`, `OpenCodePart`, `OpenCodeTime`, `Clock`, `IdGenerator`, `kotlinx.serialization.json.Json`.
- Produces: `class AntigravityStreamJsonParser(private val sessionId: String, private val json: Json, private val clock: Clock, private val idGenerator: IdGenerator)` with `fun parse(line: String): Parsed`. The OLD `AntigravityStreamJsonParser(sessionId, json)` signature is replaced; its only production call site is migrated in this task.

**Constructor changes from the current Android file:**

- Add constructor params `clock: Clock` and `idGenerator: IdGenerator` after `json: Json`.
- Replace `System.currentTimeMillis()` in `parseResult()` with `clock.nowEpochMillis()`.
- Replace `UUID.randomUUID()` in `stableMessageId()` with `idGenerator.newId()` → `"agy-${idGenerator.newId()}"`.
- Remove `import java.util.UUID`.
- All other logic (event dispatch, agent_response delta accumulation, tool step parsing, result finalize, error/idle emission, UTF-8 boundary handling comment) is byte-identical.

The moved `stableMessageId()` becomes:

```kotlin
private fun stableMessageId(): String = messageId ?: "agy-${idGenerator.newId()}".also { messageId = it }
```

The moved `parseResult` timestamp becomes:

```kotlin
val now = clock.nowEpochMillis()
```

- [ ] **Step 1: Write failing common contract tests first**

Create `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/runtime/local/AntigravityStreamJsonParserTest.kt`:

```kotlin
package com.yugahashimoto.andcode.runtime.local

import com.yugahashimoto.andcode.core.api.Clock
import com.yugahashimoto.andcode.core.api.IdGenerator
import com.yugahashimoto.andcode.core.api.OpenCodeEvent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AntigravityStreamJsonParserTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val clock = object : Clock { override fun nowEpochMillis() = 1_700_000_000_000L }
    private val ids = object : IdGenerator { override fun newId() = "generated-id" }

    private fun parser() = AntigravityStreamJsonParser("session-1", json, clock, ids)

    // ---- valid line types ----

    @Test
    fun `reads the conversation id from init and a model only when one was requested`() {
        val parsed =
            parser().parse(
                """{"event":"init","conversation_id":"68c58873-b6c1-4191-be74-2f31f198a604","init":{"cwd":"/tmp/agy-lab","tools":["list_dir"],"permission_mode":"request-review"}}""",
            )
        assertEquals("68c58873-b6c1-4191-be74-2f31f198a604", parsed.conversationId)
        assertNull(parsed.resolvedModel)

        val withModel =
            parser().parse(
                """{"event":"init","conversation_id":"c1","init":{"cwd":"/w","tools":[],"permission_mode":"always-proceed","model":"gemini-3.6-flash-low"}}""",
            )
        assertEquals("gemini-3.6-flash-low", withModel.resolvedModel)
    }

    @Test
    fun `streams an agent_response delta as a text part delta`() {
        val parser = parser()
        parser.parse("""{"event":"init","conversation_id":"c1","init":{"cwd":"/w","tools":[],"permission_mode":"always-proceed"}}""")

        val parsed =
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response","text_delta":"4"}}""",
            )

        val delta = parsed.events.single() as OpenCodeEvent.MessagePartDelta
        assertEquals("4", delta.delta)
        assertEquals("text", delta.field)
        assertTrue(delta.partId.endsWith("-text"))
    }

    @Test
    fun `accumulates the DONE delta so the final text equals the result response`() {
        val parser = parser()
        parser.parse("""{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response","text_delta":"4"}}""")
        parser.parse("""{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"DONE","step_type":"agent_response","text_delta":"\n","duration_seconds":3.3,"usage":{"thinking_tokens":296}}}""")

        val parsed =
            parser().parse("""{"event":"result","result":{"conversation_id":"c1","status":"SUCCESS","response":"4\n","duration_seconds":5.5,"num_turns":1,"usage":{}}}""")

        assertTrue(parsed.turnFinished)
        assertEquals("4\n", parsed.finalText)
        val message = parsed.messages.single()
        assertEquals("4\n", message.parts.single { it.type == "text" }.text)
        assertTrue(message.parts.none { it.type == "reasoning" })
    }

    @Test
    fun `turns a tool step into a running then completed tool part with a stable id`() {
        val parser = parser()
        val active =
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":3,"state":"ACTIVE","step_type":"tool","tool_name":"list_dir","tool_info":{"name":"list_dir","parameters":{"DirectoryPath":"/root"}}}}""",
            )

        val running = active.events.single() as OpenCodeEvent.MessagePartUpdated
        assertEquals("tool", running.part.type)
        assertEquals("list_dir", running.part.tool)
        assertEquals(JsonPrimitive("running"), running.part.state?.get("status"))
        assertEquals(
            JsonPrimitive("/root"),
            (running.part.state?.get("input") as? kotlinx.serialization.json.JsonObject)?.get("DirectoryPath"),
        )

        val done =
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":3,"state":"DONE","step_type":"tool","tool_name":"list_dir","duration_seconds":0.05,"tool_info":{"name":"list_dir","parameters":{"DirectoryPath":"/root"},"output":"a\nb"}}}""",
            )

        val completed = done.events.single() as OpenCodeEvent.MessagePartUpdated
        assertEquals(running.part.id, completed.part.id)
        assertEquals(JsonPrimitive("completed"), completed.part.state?.get("status"))
        assertEquals(JsonPrimitive("a\nb"), completed.part.state?.get("output"))
    }

    @Test
    fun `marks a failed tool step as an error part`() {
        val parsed =
            parser().parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":3,"state":"DONE","step_type":"tool","tool_name":"run_command","tool_info":{"name":"run_command","parameters":{},"error":{"type":"command_failed","message":"exit 1"}}}}""",
            )

        val part = (parsed.events.single() as OpenCodeEvent.MessagePartUpdated).part
        assertEquals(JsonPrimitive("error"), part.state?.get("status"))
        assertEquals(JsonPrimitive("exit 1"), part.state?.get("error"))
    }

    @Test
    fun `builds one assistant message whose parts share the streamed message id`() {
        val parser = parser()
        parser.parse("""{"event":"init","conversation_id":"c1","init":{"cwd":"/w","tools":[],"permission_mode":"always-proceed"}}""")
        val delta =
            parser.parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response","text_delta":"hello"}}""",
            )
        parser.parse(
            """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":3,"state":"DONE","step_type":"tool","tool_name":"list_dir","tool_info":{"name":"list_dir","parameters":{},"output":"x"}}}""",
        )

        val result =
            parser().parse("""{"event":"result","result":{"conversation_id":"c1","status":"SUCCESS","response":"hello","duration_seconds":1,"num_turns":1,"usage":{}}}""")

        val message = result.messages.single()
        val streamedMessageId = (delta.events.single() as OpenCodeEvent.MessagePartDelta).messageId
        assertEquals(streamedMessageId, message.info.id)
        assertEquals(listOf("text", "tool"), message.parts.map { it.type })
        assertEquals("hello", message.text)
        assertTrue(result.events.last() is OpenCodeEvent.SessionIdle)
    }

    @Test
    fun `prefers the clean result response over the garbled accumulated deltas`() {
        val parser = parser()
        parser.parse("""{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response","text_delta":"新規サービスの創"}}""")
        parser.parse("""{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response","text_delta":"が進む"}}""")

        val parsed =
            parser().parse("""{"event":"result","result":{"conversation_id":"c1","status":"SUCCESS","response":"新規サービスの創出が進む","duration_seconds":1,"num_turns":1,"usage":{}}}""")

        assertEquals("新規サービスの創出が進む", parsed.finalText)
        assertEquals("新規サービスの創出が進む", parsed.messages.single().text)
        assertTrue(parsed.messages.single().text.none { it == '\uFFFD' })
    }

    @Test
    fun `surfaces a failed result as an error and then idles without a message`() {
        val parsed =
            parser().parse(
                """{"event":"result","result":{"conversation_id":"","status":"ERROR","response":"","error":"Error: empty prompt. Usage: agy --print \"your prompt here\"","duration_seconds":0,"num_turns":0,"usage":{}}}""",
            )

        assertEquals("Error: empty prompt. Usage: agy --print \"your prompt here\"", parsed.errorMessage)
        assertTrue(parsed.turnFinished)
        assertTrue(parsed.events.first() is OpenCodeEvent.SessionError)
        assertTrue(parsed.events.last() is OpenCodeEvent.SessionIdle)
        assertTrue(parsed.messages.isEmpty())
    }

    @Test
    fun `assistant message on success carries the injected clock timestamp`() {
        val parser = parser()
        parser.parse("""{"event":"init","conversation_id":"c1","init":{"cwd":"/w","tools":[],"permission_mode":"always-proceed"}}""")
        val parsed =
            parser().parse("""{"event":"result","result":{"conversation_id":"c1","status":"SUCCESS","response":"hi","duration_seconds":1,"num_turns":1,"usage":{}}}""")
        assertEquals(1_700_000_000_000L, parsed.messages.single().info.time.created)
    }

    // ---- malformed / partial / unknown lines ----

    @Test
    fun `ignores a line that is not JSON`() {
        val parsed = parser().parse("not json at all")
        assertTrue(parsed.events.isEmpty())
        assertTrue(parsed.messages.isEmpty())
    }

    @Test
    fun `ignores checkpoint, unknown and user_input steps`() {
        val parser = parser()
        assertTrue(
            parser.parse("""{"event":"step_update","step_update":{"conversation_id":"c1","step_index":0,"state":"DONE","step_type":"user_input"}}""").events.isEmpty(),
        )
        assertTrue(
            parser.parse("""{"event":"step_update","step_update":{"conversation_id":"c1","step_index":1,"state":"DONE","step_type":"unknown","duration_seconds":0.0003}}""").events.isEmpty(),
        )
        assertTrue(
            parser.parse("""{"event":"step_update","step_update":{"conversation_id":"c1","step_index":4,"state":"DONE","step_type":"checkpoint","duration_seconds":2.1,"usage":{}}}""").events.isEmpty(),
        )
    }

    @Test
    fun `unknown top-level event produces an empty parsed result carrying the conversation id`() {
        val parser = parser()
        parser.parse("""{"event":"init","conversation_id":"c9","init":{"cwd":"/w","tools":[],"permission_mode":"always-proceed"}}""")
        val parsed = parser().parse("""{"event":"something_else","data":{}}""")
        assertEquals("c9", parsed.conversationId)
        assertTrue(parsed.events.isEmpty())
    }

    @Test
    fun `step_update with missing step_update object produces no events`() {
        val parser = parser()
        val parsed = parser().parse("""{"event":"step_update"}""")
        assertTrue(parsed.events.isEmpty())
    }

    @Test
    fun `result with missing result object finishes without a message`() {
        val parser = parser()
        val parsed = parser().parse("""{"event":"result"}""")
        assertTrue(parsed.turnFinished)
        assertTrue(parsed.messages.isEmpty())
    }

    @Test
    fun `agent_response step with empty text_delta produces no events`() {
        val parser = parser()
        parser.parse("""{"event":"init","conversation_id":"c1","init":{"cwd":"/w","tools":[],"permission_mode":"always-proceed"}}""")
        val parsed =
            parser().parse(
                """{"event":"step_update","step_update":{"conversation_id":"c1","step_index":2,"state":"ACTIVE","step_type":"agent_response"}}""",
            )
        assertTrue(parsed.events.isEmpty())
    }
}
```

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: RED — `AntigravityStreamJsonParser` is not yet in `commonMain` with the new constructor.

- [ ] **Step 2: Move and adapt the parser**

```bash
git mv app/src/main/java/com/yugahashimoto/andcode/runtime/local/AntigravityStreamJsonParser.kt \
       shared/src/commonMain/kotlin/com/yugahashimoto/andcode/runtime/local/AntigravityStreamJsonParser.kt
```

Then edit the moved file:
- Add `import com.yugahashimoto.andcode.core.api.Clock` and `import com.yugahashimoto.andcode.core.api.IdGenerator`.
- Remove `import java.util.UUID`.
- Add constructor params `private val clock: Clock,` and `private val idGenerator: IdGenerator,` after `private val json: Json,`.
- Update `stableMessageId()` and `parseResult()` timestamp as specified above.
- Keep every other line unchanged.

- [ ] **Step 3: Delete the old Android test**

```bash
git rm app/src/test/java/com/yugahashimoto/andcode/runtime/local/AntigravityStreamJsonParserTest.kt
```

- [ ] **Step 4: Migrate the Android call site in the same task**

Edit `app/src/main/java/com/yugahashimoto/andcode/runtime/local/AntigravityRuntime.kt`:
- Add imports:
  ```kotlin
  import com.yugahashimoto.andcode.core.api.Clock
  import com.yugahashimoto.andcode.core.api.IdGenerator
  import com.yugahashimoto.andcode.core.api.SystemEpochClock
  import com.yugahashimoto.andcode.core.api.UuidIdGenerator
  ```
- Change line 226 from:
  ```kotlin
  val parser = AntigravityStreamJsonParser(sessionId, json)
  ```
  to:
  ```kotlin
  val parser = AntigravityStreamJsonParser(sessionId, json, SystemEpochClock, UuidIdGenerator)
  ```

This is the only call site for `AntigravityStreamJsonParser`; updating it in the same task satisfies the "do not delete old APIs until every known call site is migrated" contract.

- [ ] **Step 5: Verify shared tests pass**

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: GREEN — `AntigravityStreamJsonParserTest` 15 tests pass; running total in `:shared` 71.

- [ ] **Step 6: Verify Android compiles and tests pass**

Run:

```bash
./gradlew :app:compileDebugKotlin --stacktrace
```

Expected: GREEN — `AntigravityRuntime.kt` now passes `SystemEpochClock` and `UuidIdGenerator` to the 4-arg constructor.

- [ ] **Step 7: Verify iOS Native links**

Run:

```bash
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64 --stacktrace
```

Expected: GREEN.

- [ ] **Step 8: Commit**

```bash
git add -A
git commit -m "refactor: move Antigravity stream-JSON parser to commonMain with injected Clock and IdGenerator"
```

---

### Task 7: Move pure merge logic, WorkspaceRef, and RuntimeCapabilities to commonMain

**Files:**
- Create: `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/runtime/SessionAggregation.kt` (`mergeSessionLists` + `mergeWorkspaceRefs` + `WorkspaceRef`)
- Move: `app/src/main/java/com/yugahashimoto/andcode/runtime/RuntimeCapabilities.kt` → `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/runtime/RuntimeCapabilities.kt`
- Modify: `app/src/main/java/com/yugahashimoto/andcode/runtime/RuntimeTarget.kt` — remove `WorkspaceRef`, `mergeWorkspaceRefs`, `mergeSessionLists` definitions (now in shared).
- Create: `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/runtime/SessionAggregationTest.kt`
- Create: `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/runtime/WorkspaceDiscoveryTest.kt`
- Delete: `app/src/test/java/com/yugahashimoto/andcode/runtime/SessionAggregationTest.kt`
- Delete: `app/src/test/java/com/yugahashimoto/andcode/runtime/WorkspaceDiscoveryTest.kt`

**Interfaces:**
- Consumes from commonMain: `OpenCodeSession`, `OpenCodeProject`, `OpenCodeTime`.
- Produces (commonMain, package `com.yugahashimoto.andcode.runtime`):

```kotlin
data class WorkspaceRef(
    val id: String,
    val name: String,
    val path: String,
)

fun mergeWorkspaceRefs(
    currentDirectory: String?,
    sessions: List<OpenCodeSession>,
    projects: List<OpenCodeProject>,
): List<WorkspaceRef>

fun mergeSessionLists(sessionLists: List<List<OpenCodeSession>>): List<OpenCodeSession>

data class RuntimeCapabilities(
    val permissions: Boolean = false,
    val questions: Boolean = false,
    val toolEvents: Boolean = false,
    val providerModelList: Boolean = false,
    val resume: Boolean = false,
    val forcesQueue: Boolean = false,
)
```

The two `merge*` functions change visibility from `internal` to `public` — this widens access and is non-breaking; all existing call sites (`LocalRuntimeTarget.kt`, `RemoteRuntimeTarget.kt`) import them by the same package name and continue to resolve against `:shared`. `WorkspaceRef` and `RuntimeCapabilities` were already `public`.

- [ ] **Step 1: Write failing common contract tests first**

Create `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/runtime/SessionAggregationTest.kt`:

```kotlin
package com.yugahashimoto.andcode.runtime

import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import kotlin.test.Test
import kotlin.test.assertEquals

class SessionAggregationTest {
    @Test
    fun `merges directory scoped sessions by id and newest update first`() {
        val root =
            OpenCodeSession(
                id = "root",
                title = "Root",
                directory = "/root",
                time = OpenCodeTime(created = 10, updated = 15),
            )
        val demoOld =
            OpenCodeSession(
                id = "demo",
                title = "Demo old",
                directory = "/root/demo",
                time = OpenCodeTime(created = 20, updated = 21),
            )
        val demoNew = demoOld.copy(title = "Demo new", time = OpenCodeTime(created = 20, updated = 30))

        val result = mergeSessionLists(listOf(listOf(root, demoOld), listOf(demoNew)))

        assertEquals(listOf("demo", "root"), result.map { it.id })
        assertEquals("Demo new", result.first().title)
    }

    @Test
    fun `empty session lists produce an empty result`() {
        assertEquals(emptyList(), mergeSessionLists(emptyList()))
    }

    @Test
    fun `session with no updated time sorts by created time`() {
        val a = OpenCodeSession(id = "a", time = OpenCodeTime(created = 5))
        val b = OpenCodeSession(id = "b", time = OpenCodeTime(created = 10))
        val result = mergeSessionLists(listOf(listOf(a, b)))
        assertEquals(listOf("b", "a"), result.map { it.id })
    }

    @Test
    fun `later list entry wins on equal timestamps`() {
        val first = OpenCodeSession(id = "x", title = "First", time = OpenCodeTime(created = 1, updated = 5))
        val second = OpenCodeSession(id = "x", title = "Second", time = OpenCodeTime(created = 1, updated = 5))

        val result = mergeSessionLists(listOf(listOf(first), listOf(second)))
        assertEquals("Second", result.single().title)
    }
}
```

Create `shared/src/commonTest/kotlin/com/yugahashimoto/andcode/runtime/WorkspaceDiscoveryTest.kt`:

```kotlin
package com.yugahashimoto.andcode.runtime

import com.yugahashimoto.andcode.core.api.OpenCodeProject
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.OpenCodeTime
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkspaceDiscoveryTest {
    @Test
    fun `merges current sessions and project worktrees without global root or duplicates`() {
        val result =
            mergeWorkspaceRefs(
                currentDirectory = "/root",
                sessions =
                    listOf(
                        OpenCodeSession(id = "s1", title = "Root", directory = "/root", time = OpenCodeTime(created = 1)),
                        OpenCodeSession(id = "s2", title = "App", directory = "/workspace/app", time = OpenCodeTime(created = 2)),
                    ),
                projects =
                    listOf(
                        OpenCodeProject(id = "global", worktree = "/"),
                        OpenCodeProject(id = "demo", worktree = "/root/demo", name = "Demo project"),
                        OpenCodeProject(id = "duplicate", worktree = "/workspace/app"),
                    ),
            )

        assertEquals(
            listOf(
                WorkspaceRef("/root", "root", "/root"),
                WorkspaceRef("/workspace/app", "app", "/workspace/app"),
                WorkspaceRef("/root/demo", "Demo project", "/root/demo"),
            ),
            result,
        )
    }

    @Test
    fun `null current directory and empty inputs produce an empty list`() {
        assertEquals(emptyList(), mergeWorkspaceRefs(null, emptyList(), emptyList()))
    }

    @Test
    fun `global project with slash worktree is ignored`() {
        val result =
            mergeWorkspaceRefs(
                currentDirectory = null,
                sessions = emptyList(),
                projects = listOf(OpenCodeProject(id = "global", worktree = "/", name = "Global")),
            )
        assertEquals(emptyList(), result)
    }

    @Test
    fun `session directory name is preferred over session title for workspace name`() {
        val result =
            mergeWorkspaceRefs(
                currentDirectory = null,
                sessions =
                    listOf(
                        OpenCodeSession(id = "s1", title = "Custom Title", directory = "/proj/src", time = OpenCodeTime(created = 1)),
                    ),
                projects = emptyList(),
            )
        assertEquals(listOf(WorkspaceRef("/proj/src", "src", "/proj/src")), result)
    }
}
```

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: RED — `mergeSessionLists` and `mergeWorkspaceRefs` are not yet in `commonMain`.

- [ ] **Step 2: Create the commonMain SessionAggregation file**

Create `shared/src/commonMain/kotlin/com/yugahashimoto/andcode/runtime/SessionAggregation.kt`:

```kotlin
package com.yugahashimoto.andcode.runtime

import com.yugahashimoto.andcode.core.api.OpenCodeProject
import com.yugahashimoto.andcode.core.api.OpenCodeSession

data class WorkspaceRef(
    val id: String,
    val name: String,
    val path: String,
)

fun mergeWorkspaceRefs(
    currentDirectory: String?,
    sessions: List<OpenCodeSession>,
    projects: List<OpenCodeProject>,
): List<WorkspaceRef> {
    val workspaces = linkedMapOf<String, WorkspaceRef>()

    fun add(
        path: String?,
        preferredName: String? = null,
    ) {
        val normalized = path?.trim()?.takeIf { it.isNotEmpty() && it != "/" } ?: return
        val fallbackName =
            normalized
                .trimEnd('/', '\\')
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .ifBlank { normalized }
        val existing = workspaces[normalized]
        val name =
            preferredName?.trim()?.takeIf(String::isNotEmpty)
                ?: existing?.name
                ?: fallbackName
        workspaces[normalized] =
            WorkspaceRef(
                id = normalized,
                name = name,
                path = normalized,
            )
    }

    add(currentDirectory)
    sessions.forEach { add(it.directory) }
    projects
        .asSequence()
        .filterNot { it.id == "global" }
        .forEach { add(it.worktree, it.name) }

    return workspaces.values.toList()
}

fun mergeSessionLists(sessionLists: List<List<OpenCodeSession>>): List<OpenCodeSession> {
    val byId = linkedMapOf<String, OpenCodeSession>()
    sessionLists.flatten().forEach { session ->
        val existing = byId[session.id]
        val sessionUpdatedAt = session.time.updated ?: session.time.created
        val existingUpdatedAt = existing?.let { it.time.updated ?: it.time.created } ?: Long.MIN_VALUE
        if (existing == null || sessionUpdatedAt >= existingUpdatedAt) {
            byId[session.id] = session
        }
    }
    return byId.values.sortedByDescending { it.time.updated ?: it.time.created }
}
```

This is the exact body extracted from `RuntimeTarget.kt`, with `internal` removed (now `public`).

- [ ] **Step 3: Move RuntimeCapabilities**

```bash
git mv app/src/main/java/com/yugahashimoto/andcode/runtime/RuntimeCapabilities.kt \
       shared/src/commonMain/kotlin/com/yugahashimoto/andcode/runtime/RuntimeCapabilities.kt
```

The file moves unchanged — pure data class, no Android/JVM-platform imports.

- [ ] **Step 4: Remove moved declarations from Android RuntimeTarget.kt**

Edit `app/src/main/java/com/yugahashimoto/andcode/runtime/RuntimeTarget.kt`:
- Delete the `data class WorkspaceRef(...)` definition.
- Delete the `internal fun mergeWorkspaceRefs(...)` function body.
- Delete the `internal fun mergeSessionLists(...)` function body.
- Keep `RuntimeType`, `RuntimeState`, `RuntimeTarget`, `RuntimeConnectionStore` unchanged.
- Remove any now-unused imports (`OpenCodeProject`, `OpenCodeSession` may still be needed by `RuntimeTarget` if referenced; verify with compile).

The `import com.yugahashimoto.andcode.runtime.mergeSessionLists` and `import com.yugahashimoto.andcode.runtime.mergeWorkspaceRefs` lines in `LocalRuntimeTarget.kt` and `RemoteRuntimeTarget.kt` remain valid — they resolve against `:shared` now since the package is unchanged and the functions are public.

- [ ] **Step 5: Delete the old Android tests**

```bash
git rm app/src/test/java/com/yugahashimoto/andcode/runtime/SessionAggregationTest.kt
git rm app/src/test/java/com/yugahashimoto/andcode/runtime/WorkspaceDiscoveryTest.kt
```

- [ ] **Step 6: Verify shared tests pass**

Run:

```bash
./gradlew :shared:testDebugUnitTest --stacktrace
```

Expected: GREEN — `SessionAggregationTest` 4 tests and `WorkspaceDiscoveryTest` 4 tests pass; running total in `:shared` 79.

- [ ] **Step 7: Verify Android compiles and remaining tests pass**

Run:

```bash
./gradlew :app:compileDebugKotlin --stacktrace && ./gradlew :app:testDebugUnitTest --stacktrace
```

Expected: GREEN — `RuntimeTarget.kt`, `LocalRuntimeTarget.kt`, and `RemoteRuntimeTarget.kt` reference `WorkspaceRef`, `RuntimeCapabilities`, `mergeSessionLists`, and `mergeWorkspaceRefs` from `:shared`. The parser call sites were already migrated in Tasks 5 and 6, so the full Android build and remaining tests pass at this checkpoint.

- [ ] **Step 8: Verify iOS Native links**

Run:

```bash
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64 --stacktrace
```

Expected: GREEN.

- [ ] **Step 9: Commit**

```bash
git add -A
git commit -m "refactor: move pure merge logic, WorkspaceRef and RuntimeCapabilities to commonMain"
```

---

### Task 8: Full Android and shared regression gate

**Files:** none — verification-only gate after Tasks 1–7.

- [ ] **Step 1: Run the full Android unit-test regression**

Run:

```bash
./gradlew :app:testDebugUnitTest --stacktrace
```

Expected: GREEN — all remaining Android tests pass. The deleted tests (`OpenCodeEventParserTest`, `ClaudeStreamJsonParserTest`, `AntigravityStreamJsonParserTest`, `SessionAggregationTest`, `WorkspaceDiscoveryTest`) are no longer compiled; their logic is covered by `commonTest`. The remaining Android tests (`OpenCodeApiClientTest`, `ChatStreamDecodingTest`, and all other suites) resolve shared types and pass.

- [ ] **Step 2: Run shared tests and iOS link together**

Run:

```bash
./gradlew :shared:testDebugUnitTest :shared:linkDebugFrameworkIosSimulatorArm64 --stacktrace
```

Expected: GREEN — 79 common tests pass on Android JVM; iOS framework links.

- [ ] **Step 3: Run Android debug build and lint**

Run:

```bash
./gradlew :app:assembleDebug :app:lint --stacktrace
```

Expected: GREEN.

- [ ] **Step 4: Run Spotless and detekt**

Run:

```bash
./gradlew spotlessCheck detekt --stacktrace
```

If Spotless reports formatting issues, run `./gradlew spotlessApply` and re-check. Expected: GREEN.

- [ ] **Step 5: Commit (if any spotlessApply fixes were needed)**

```bash
git add -A
git commit -m "style: apply spotless formatting to shared API models migration"
```

If no file changes are needed, skip this step.

---

### Task 9: Add commonMain forbidden-import guard and run all gates

**Files:**
- Create: `scripts/check_shared_common_bounds.py`

**Interfaces:**
- Produces: a Python script that scans every `shared/src/commonMain/**/*.kt` file and fails if any line contains an import or fully-qualified reference to `android.`, `androidx.`, `android.Context`, `android.Uri`, `java.io.File`, `java.nio.file`, `java.util.UUID`, or `System.currentTimeMillis`. Exits 0 on success, 1 on any violation.

- [ ] **Step 1: Create the guard script**

Create `scripts/check_shared_common_bounds.py`:

```python
#!/usr/bin/env python3
"""Ensure shared commonMain contains no platform-specific imports."""

from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
COMMON = ROOT / "shared" / "src" / "commonMain"

FORBIDDEN = [
    "android.",
    "androidx.",
    "Context",
    "Uri",
    "java.io.File",
    "java.nio.file",
    "java.util.UUID",
    "System.currentTimeMillis",
]

ALLOWED = {"androidx.compose."}  # Compose Multiplatform API, not present in moved files

errors: list[str] = []

for kt in COMMON.rglob("*.kt"):
    for lineno, line in enumerate(kt.read_text(encoding="utf-8").splitlines(), 1):
        for token in FORBIDDEN:
            if token in line:
                if any(allowed in line for allowed in ALLOWED):
                    continue
                errors.append(f"{kt.relative_to(ROOT)}:{lineno}: forbidden {token!r}: {line.strip()}")

if errors:
    for e in errors:
        print(e)
    print(f"\n{len(errors)} forbidden import(s) in commonMain")
    sys.exit(1)

print("commonMain boundary check passed")
sys.exit(0)
```

- [ ] **Step 2: Run the guard**

Run:

```bash
python3 scripts/check_shared_common_bounds.py
```

Expected: GREEN — `commonMain boundary check passed`. No moved file contains a forbidden token.

- [ ] **Step 3: Run the full shared gate**

Run:

```bash
./gradlew :shared:testDebugUnitTest :shared:linkDebugFrameworkIosSimulatorArm64 --stacktrace
```

Expected: GREEN — 79 common tests, iOS framework links.

- [ ] **Step 4: Run the full Android gate**

Run:

```bash
./gradlew :app:assembleDebug :app:lint :app:testDebugUnitTest --stacktrace
```

Expected: GREEN — debug build, lint, and remaining unit tests pass.

- [ ] **Step 5: Run Spotless and detekt**

Run:

```bash
./gradlew spotlessCheck detekt --stacktrace
```

If Spotless reports formatting issues, run `./gradlew spotlessApply` and re-check. Expected: GREEN.

- [ ] **Step 6: Count shared tests on iOS Native (optional local; required in CI)**

Run (only if a Simulator is available):

```bash
./gradlew :shared:iosSimulatorArm64Test --stacktrace
```

Expected: GREEN — the common contract tests compile and pass on Kotlin/Native. If local Simulator creation is blocked by the redirected CoreSimulator store, record this in `STATUS.md` and rely on CI for the Native test run.

- [ ] **Step 7: Commit**

```bash
git add scripts/check_shared_common_bounds.py
git commit -m "test: add commonMain forbidden-import boundary guard"
```

---

### Task 10: Update STATUS.md with moved code, retained adapters, and unverified runtime behavior

**Files:**
- Modify: `docs/architecture/smacode/STATUS.md`

- [ ] **Step 1: Update STATUS.md**

Update the existing `STATUS.md` sections to reflect this PR:

1. **Current branch** → `refactor/smacode-shared-api-models`.
2. **Completed** — append a new sub-section listing every file moved to `commonMain`:
   - `OpenCodeApiModels.kt` (all OpenCode API domain models, `OpenCodeEvent` hierarchy, `OpenCodeApiException`)
   - `OpenCodeProviderAuthModels.kt` (`ProviderAuthWhen`, `ProviderAuthOption`, `ProviderAuthPrompt`, `ProviderAuthMethod`, `ProviderAuthAuthorization`)
   - `OpenCodeEventParser.kt` (OpenCode `global/event` and per-instance event parsing)
   - `ClaudeStreamJsonParser.kt` (Claude Code `--output-format stream-json` parsing, with injected `Clock` and `IdGenerator`)
   - `AntigravityStreamJsonParser.kt` (`agy --output-format stream-json` parsing, with injected `Clock` and `IdGenerator`)
   - `SessionAggregation.kt` (`mergeSessionLists`, `mergeWorkspaceRefs`, `WorkspaceRef`)
   - `RuntimeCapabilities.kt`
   - `Clock.kt` / `IdGenerator` interfaces (commonMain), `SystemEpochClock` / `UuidIdGenerator` (androidMain and iosMain)
3. **Adapters retained in app** — list:
   - `OpenCodeApiClient.kt` (OkHttp + `ConnectionProfile`, stays Android until Phase 4 Ktor transport)
   - `OpenCodeBackend.kt` (suspend interface + `Flow`, stays Android until Phase 3 runtime API adapters)
   - `RuntimeTarget.kt` (`RuntimeType`, `RuntimeState`, `RuntimeTarget`, `RuntimeConnectionStore` — stay Android)
   - `ClaudeCodeRuntime.kt`, `AntigravityRuntime.kt`, all local-runtime controllers and targets
   - `RemoteOpenCodeBackend.kt`, `RemoteRuntimeTarget.kt`
   - `ClaudeModels.kt`, `AntigravityModels.kt`
4. **Android verification** — state that debug build, lint, and the remaining JVM tests pass (count after Task 8); existing Android tests that targeted moved code were replaced by `commonTest` equivalents.
5. **iOS verification** — state that the three Apple framework debug links pass and that `iosSimulatorArm64Test` passes in CI (or is blocked locally by the redirected CoreSimulator store).
6. **Unverified runtime behavior** — explicitly state:
   - OpenCode local runtime: code compiled and JVM tests passed; chat/permission/question/persistence lifecycle not physically tested in this phase.
   - Claude Code local: code compiled and JVM tests passed; runtime behavior not physically tested.
   - Antigravity local: code compiled and JVM tests passed; runtime behavior not physically tested.
   - Android physical device: not tested.
   - iOS app UI: not tested.
7. **commonTest coverage** — list the four payload categories covered: valid, malformed, partial, and unknown event/stream-JSON payloads.
8. **Next exact task** → after merge, create `refactor/smacode-agent-backend` from fresh `origin/main` for Issue #4 (Phase 3 runtime API adapters).

- [ ] **Step 2: Commit**

```bash
git add docs/architecture/smacode/STATUS.md
git commit -m "docs: update STATUS.md for shared API models migration"
```

---

### Task 11: Push, create PR, wait for CI, self-review, merge

- [ ] **Step 1: Push the branch**

```bash
git push origin refactor/smacode-shared-api-models
```

- [ ] **Step 2: Create the PR**

```bash
gh pr create \
  --title "refactor: move shared API models, events and stream parsers to commonMain" \
  --body "Closes #3.

## Summary

Moves pure OpenCode API/domain models, events, runtime capabilities, error types, pure merge/mapping logic, OpenCode event parsing, Claude stream-JSON parsing, and Antigravity stream-JSON parsing from \`app\` into the \`shared\` KMP module \`commonMain\`. Injects platform-neutral \`Clock\` and \`IdGenerator\` abstractions so the two stream parsers carry no JVM-only time or UUID calls. All serialized field names and event parsing behaviors are preserved. All existing Android adapters and local runtimes are retained.

## What moved to commonMain

- \`OpenCodeApiModels.kt\` — all API domain models, \`OpenCodeEvent\` hierarchy, \`OpenCodeApiException\`
- \`OpenCodeProviderAuthModels.kt\` — provider auth method/option/prompt types
- \`OpenCodeEventParser.kt\` — OpenCode event stream parsing
- \`ClaudeStreamJsonParser.kt\` — Claude Code stream-JSON parsing (with injected \`Clock\` and \`IdGenerator\`)
- \`AntigravityStreamJsonParser.kt\` — Antigravity stream-JSON parsing (with injected \`Clock\` and \`IdGenerator\`)
- \`SessionAggregation.kt\` — \`mergeSessionLists\`, \`mergeWorkspaceRefs\`, \`WorkspaceRef\`
- \`RuntimeCapabilities.kt\`
- \`Clock.kt\` / \`IdGenerator\` interfaces + androidMain/iosMain \`SystemEpochClock\` / \`UuidIdGenerator\`

## Adapters retained in app

\`OpenCodeApiClient\` (OkHttp), \`OpenCodeBackend\` (suspend + Flow), \`RuntimeTarget\`, \`RuntimeType\`, \`RuntimeState\`, all local-runtime controllers/targets, \`RemoteOpenCodeBackend\`, \`RemoteRuntimeTarget\`, \`ClaudeModels\`, \`AntigravityModels\`.

## Testing

- 79 common contract tests in \`shared/commonTest\` covering valid, malformed, partial, and unknown payloads.
- Android tests targeting moved code replaced by common equivalents.
- \`scripts/check_shared_common_bounds.py\` guards against \`android.*\`, \`androidx.*\`, \`java.io.File\`, \`java.nio.file\`, \`java.util.UUID\`, \`System.currentTimeMillis\` in \`commonMain\`.
- Android debug build, lint, remaining unit tests pass.
- iOS framework debug links pass; \`iosSimulatorArm64Test\` runs in CI.

## Unverified runtime behavior

OpenCode, Claude Code, and Antigravity local runtimes compiled and unit tests passed; physical device and live CLI runtime behavior not tested in this phase. iOS app UI not tested." \
  --base main
```

- [ ] **Step 3: Wait for CI and inspect results**

Wait for the Android CI and macOS iOS/KMP CI workflows. If any check fails, fix the real failure and push again.

- [ ] **Step 4: Self-review the diff**

```bash
git diff origin/main...HEAD
```

Confirm:
- Every moved file destination is under `shared/src/commonMain/`.
- No moved file contains a forbidden import.
- Every deleted Android test file has an equivalent `commonTest` file.
- `ClaudeCodeRuntime.kt` and `AntigravityRuntime.kt` pass `SystemEpochClock` and `UuidIdGenerator`.

- [ ] **Step 5: Merge after CI is green**

```bash
gh pr merge --merge
```

- [ ] **Step 6: Clean up the worktree and branch**

```bash
cd /Volumes/MOVESPEED/Documents/sma-code
git worktree remove .worktree/refactor/smacode-shared-api-models
git branch -D refactor/smacode-shared-api-models
```

---

## Verification summary

| Gate | Command | Expected |
|------|---------|----------|
| commonMain boundary | `python3 scripts/check_shared_common_bounds.py` | `commonMain boundary check passed` |
| shared Android JVM tests | `./gradlew :shared:testDebugUnitTest` | 79 tests, 0 failures |
| shared iOS link | `./gradlew :shared:linkDebugFrameworkIosSimulatorArm64` | `BUILD SUCCESSFUL` |
| shared iOS Native tests (CI) | `./gradlew :shared:iosSimulatorArm64Test` | 79 tests, 0 failures |
| Android compile | `./gradlew :app:compileDebugKotlin` | `BUILD SUCCESSFUL` |
| Android unit tests | `./gradlew :app:testDebugUnitTest` | remaining tests, 0 failures |
| Android debug build | `./gradlew :app:assembleDebug` | `BUILD SUCCESSFUL` |
| Android lint | `./gradlew :app:lint` | `BUILD SUCCESSFUL` |
| Spotless | `./gradlew spotlessCheck` | `BUILD SUCCESSFUL` |
| detekt | `./gradlew detekt` | `BUILD SUCCESSFUL` |

## Shared commonTest inventory (79 tests)

- `KmpFoundationTest` — 2 (pre-existing)
- `OpenCodeApiModelsTest` — 11
- `OpenCodeEventParserTest` — 22 (valid 15, malformed 2, partial 3, unknown 2)
- `ClockAndIdGeneratorTest` — 3
- `ClaudeStreamJsonParserTest` — 18 (valid 10, malformed 2, partial 4, unknown 1, clock 1)
- `AntigravityStreamJsonParserTest` — 15 (valid 9, clock 1, malformed 1, partial 4, unknown 1)

## File map (moved → commonMain)

| Source (`app`) | Destination (`shared/commonMain`) | Package |
|----------------|-----------------------------------|---------|
| `core/api/OpenCodeApiModels.kt` | `core/api/OpenCodeApiModels.kt` | `com.yugahashimoto.andcode.core.api` |
| `core/api/OpenCodeProviderAuthModels.kt` | `core/api/OpenCodeProviderAuthModels.kt` | `com.yugahashimoto.andcode.core.api` |
| `core/api/OpenCodeEventParser.kt` | `core/api/OpenCodeEventParser.kt` | `com.yugahashimoto.andcode.core.api` |
| `runtime/local/ClaudeStreamJsonParser.kt` | `runtime/local/ClaudeStreamJsonParser.kt` | `com.yugahashimoto.andcode.runtime.local` |
| `runtime/local/AntigravityStreamJsonParser.kt` | `runtime/local/AntigravityStreamJsonParser.kt` | `com.yugahashimoto.andcode.runtime.local` |
| `runtime/RuntimeCapabilities.kt` | `runtime/RuntimeCapabilities.kt` | `com.yugahashimoto.andcode.runtime` |
| (new) | `core/api/Clock.kt` | `com.yugahashimoto.andcode.core.api` |
| (new extracted from `RuntimeTarget.kt`) | `runtime/SessionAggregation.kt` | `com.yugahashimoto.andcode.runtime` |

| Source (`shared/androidMain`) | Destination | Package |
|-------------------------------|------------|---------|
| (new) | `core/api/SystemEpochClock.kt` | `com.yugahashimoto.andcode.core.api` |
| (new) | `core/api/UuidIdGenerator.kt` | `com.yugahashimoto.andcode.core.api` |

| Source (`shared/iosMain`) | Destination | Package |
|---------------------------|------------|---------|
| (new) | `core/api/SystemEpochClock.kt` | `com.yugahashimoto.andcode.core.api` |
| (new) | `core/api/UuidIdGenerator.kt` | `com.yugahashimoto.andcode.core.api` |
