# Migration plan

Each phase is a separately buildable pull request or a small sequence of pull requests. Android regression verification is required at every major phase.

## Phase 0 — repository bootstrap

Branch: `chore/bootstrap-smacode-repository`

- independent public repository with inherited history/tags;
- origin/upstream safety;
- Android baseline;
- architecture, feasibility, licensing, security and App Store documents;
- canonical SmaCode visible branding;
- no applicationId/package/runtime-path migration.

Exit: Android build/test/lint pass and bootstrap PR CI passes.

## Phase 1 — KMP foundation

Branch: `feat/smacode-kmp-foundation`

- add one `shared` KMP module;
- targets: Android and iOS Simulator architectures supported by current Kotlin tooling;
- common resources/theme seed;
- common test;
- small DI boundary;
- feature flags;
- Android consumes one trivial shared value/model;
- create iOS app shell without product functionality;
- unsigned simulator compile in CI.

No existing screen or runtime behavior changes.

## Phase 2 — shared models and parsers

Branch: `refactor/smacode-shared-api-models`

- move OpenCode API models, events, capabilities and pure merge logic;
- inject clock/id generation into Claude and Antigravity parsers;
- move parsers with fixture tests;
- preserve serialized field names and event behavior;
- Android adapters use shared types.

## Phase 3 — runtime API adapters

Branch: `refactor/smacode-agent-backend`

- add agent-neutral contracts;
- adapt `OpenCodeBackend`/`RuntimeTarget`;
- migrate one caller at a time;
- introduce typed workspace locations;
- retain old interfaces until all callers migrate.

## Phase 4 — Ktor transport

Branch: `feat/smacode-ktor-client`

- common REST/SSE/auth/error contracts;
- Android OkHttp engine and iOS Darwin engine;
- run identical contract tests against current OkHttp and Ktor clients;
- switch endpoints incrementally;
- keep rollback feature flag until equivalence is demonstrated.

## Phase 5 — data and secret stores

Branch: `feat/smacode-sqldelight`

- export/freeze Room schema and database filename;
- split large settings repository by responsibility;
- add SQLDelight schema/drivers;
- fixture migration, verification and rollback;
- Android Keystore-backed SecretStore;
- iOS Keychain implementation;
- security-scoped bookmark store.

No destructive reset fallback.

## Phase 6 — common UI

Branch: `feat/smacode-compose-multiplatform-ui`

Move screens one at a time in the documented order. For every screen:

- Android before/after screenshot;
- UI test where practical;
- accessibility review;
- Android regression;
- iOS Simulator verification;
- no unrelated file moves.

## Phase 7 — iOS Remote MVP

Branch: `feat/smacode-ios-remote-mvp`

Milestones:

1. connection profiles and Keychain;
2. OpenCode REST health/sessions;
3. chat + SSE + abort;
4. models/providers/agents;
5. permission/question;
6. files/search/Git/diff;
7. QR, local network and Bonjour;
8. lifecycle reconnection and diagnostics;
9. App Intents/WidgetKit where useful;
10. privacy declarations and TestFlight readiness.

App Store MVP is remote-only.

## Phase 8 — isolated VM PoC

Branch: `experiment/smacode-ios-vm-poc`

- external UTM SE Phase 0 on physical hardware;
- store commands/logs/timings;
- Go `smacode-guestd` first (Go is already installed);
- enforce loopback/token/workspace confinement;
- evaluate minimal VM integration only after external validation;
- no production target linkage.

## Phase 9 — product decision

Rate the VM track GO, CONDITIONAL GO, NO-GO or UNVERIFIED using measured startup, memory, thermal, power, persistence, size, licensing and review-policy evidence.

## PR quality gate

Every PR:

- one major responsibility;
- starts from current `origin/main` in an isolated worktree;
- builds Android;
- runs affected tests and full regression gate;
- contains test evidence and device/simulator classification;
- contains migration/rollback notes;
- contains no secret or machine-specific local path;
- has self-review and CI inspection.

## Next exact task

After the bootstrap PR is green, implement only the KMP foundation: one shared module, one common model/value consumed by Android, common tests, and an unsigned iOS simulator compile target. Do not move networking, Room, runtime processes, or screens in that PR.
