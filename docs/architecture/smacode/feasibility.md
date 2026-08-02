# Feasibility assessment

Date: 2026-08-02

Ratings:

- **GO** — supported by current code and mature platform/tooling; implementation work remains.
- **CONDITIONAL GO** — feasible with explicit constraints or prerequisite validation.
- **NO-GO** — not an acceptable product dependency or cannot meet the requested semantics.
- **UNVERIFIED** — physical, legal, signing, performance, or protocol evidence is missing.

## Summary

The project is feasible as:

1. a continuously working Android app retaining local runtimes;
2. a Kotlin/Compose Multiplatform shared core introduced incrementally;
3. an iOS Remote-first client;
4. a separate iOS local-VM experiment that is not a dependency of the App Store product.

It is not feasible to promise complete Android/iOS parity, unrestricted iOS background execution, or App Store acceptance of an embedded general Linux VM before physical tests and a component-level legal review.

## Ratings

| Capability | Rating | Evidence and conditions |
|---|---|---|
| Kotlin Multiplatform migration | GO | pure models/parsers already exist; Kotlin MPP plugin is already declared at root |
| Compose Multiplatform migration | CONDITIONAL GO | existing Compose UI is reusable, but Android-only services/resources and iOS text/input integration require boundaries |
| API model sharing | GO | `OpenCodeApiModels` is kotlinx.serialization-only |
| OpenCode REST sharing | GO | endpoint semantics can be shared through Ktor engines |
| OpenCode SSE sharing | CONDITIONAL GO | requires disconnect/retry/cancellation/background contract tests |
| session domain sharing | GO | current session/message models and merge logic are pure |
| file display sharing | CONDITIONAL GO | UI/models shareable; file access must use WorkspaceAccess |
| diff display sharing | GO | parsing/display models are platform-neutral |
| runtime capability sharing | GO | existing capability model proves the approach; expand it |
| Claude parser sharing | CONDITIONAL GO | remove JVM UUID/time dependencies and add fixture tests |
| Antigravity parser sharing | CONDITIONAL GO | remove JVM UUID/time dependencies and add fixture tests |
| Android PRoot retention | GO | current debug/release builds and tests pass; physical regression still required |
| iOS Remote OpenCode | GO | standard HTTPS/REST/SSE client functionality; no dependency on local execution |
| iOS LAN connection | CONDITIONAL GO | requires Local Network usage description, explicit user trust, ATS policy and physical LAN test |
| iOS Bonjour/mDNS | CONDITIONAL GO | supported native API, but service type and discovery compatibility need testing |
| iOS Keychain | GO | native Keychain service is the correct secret boundary |
| iOS speech input | CONDITIONAL GO | native authorization, locale and interruption behavior require device testing |
| iOS TTS | GO | native speech synthesizer implementation is straightforward |
| iOS local OpenCode | UNVERIFIED | requires Linux VM/emulation performance, install and App Store policy evidence |
| iOS local Claude Code | UNVERIFIED | additionally requires executable compatibility and redistribution/terms validation |
| iOS local Antigravity | UNVERIFIED | additionally requires glibc, CLI terms, OAuth and stream-json validation |
| App Store build with bundled VM | NO-GO for initial release | compile-time excluded by product decision; future status remains unverified |
| TestFlight build with bundled VM | UNVERIFIED | TestFlight is not treated as a policy exemption; signing/performance/legal evidence required |
| sideload build with bundled VM | CONDITIONAL GO | technically more permissive, but device performance, licensing and maintenance remain |
| long-running iOS background agent execution | NO-GO | iOS does not provide Android-style indefinite foreground-service semantics |
| iOS scheduled execution | CONDITIONAL GO | only platform-supported opportunistic background tasks/notifications; no exact-alarm promise |
| full Android/iOS feature parity | NO-GO | Android ADB, assistant, wake word, foreground services and exact scheduling have no equivalent semantics |

## Evidence types

### Code evidence

- Android baseline build, lint and unit tests pass.
- API/event models and OpenCode parser have no Android dependencies.
- current Claude/Antigravity parsers are almost platform-neutral.
- local runtime implementation imports Android/JVM process/file APIs.
- capability-based UI decisions already exist.
- path-only workspace representation is visible in `RuntimeTarget.kt`.

### Official/platform source set

The following primary documentation was reachable and is the source set for the decisions:

- Kotlin Multiplatform: `https://kotlinlang.org/docs/multiplatform.html`
- Compose Multiplatform: `https://www.jetbrains.com/help/kotlin-multiplatform-dev/compose-multiplatform.html`
- Ktor client engines: `https://ktor.io/docs/client-engines.html`
- SQLDelight multiplatform SQLite: `https://sqldelight.github.io/sqldelight/2.0.2/multiplatform_sqlite/`
- Apple Keychain services: `https://developer.apple.com/documentation/security/keychain_services`
- Apple Bonjour: `https://developer.apple.com/documentation/network/bonjour`
- Apple App Review Guidelines: `https://developer.apple.com/app-store/review/guidelines/`
- Claude Code documentation: `https://docs.anthropic.com/en/docs/claude-code/overview`

### OSS source set

Repository metadata was checked on 2026-08-02 for:

- `anomalyco/opencode`
- `utmapp/UTM`
- `ish-app/ish`
- `holzschu/a-shell`
- `holzschu/ios_system`
- `migueldeicaza/SwiftTerm`
- `getpaseo/paseo`
- `google-antigravity/antigravity-cli`

Metadata alone is not a redistribution approval. `NOASSERTION` or missing component license evidence remains blocked.

## Validation still required

- create and boot an iOS Simulator target after installing an available runtime;
- connect an iPhone/iPad and test local-network, Keychain, speech, lifecycle and thermal behavior;
- validate OpenCode current server API against a real server;
- verify Claude and Antigravity current CLI protocols and terms;
- run UTM SE/external VM Phase 0 on physical hardware;
- capture VM performance JSON/CSV;
- obtain Apple Developer Team and verify bundle ID availability;
- confirm Android Play listing/signing and upgrade-vs-new-app intent.
