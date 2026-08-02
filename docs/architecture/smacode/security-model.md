# Security model

## Assets

- provider API keys;
- OpenCode/Basic/Bearer credentials;
- GitHub token;
- Claude and Antigravity OAuth tokens;
- session prompts/messages and attachments;
- repository files and diffs;
- security-scoped folder access;
- local runtime/rootfs;
- VM disk and guest bearer token;
- diagnostics/crash logs;
- schedule definitions and execution results.

## Trust boundaries

1. mobile UI/common domain;
2. platform secret store;
3. remote OpenCode server;
4. Android PRoot/rootfs;
5. iOS VM guest;
6. guest daemon;
7. local LAN/mDNS;
8. external identity/browser OAuth;
9. GitHub and provider APIs;
10. diagnostics/export/share sheet.

## Storage rules

| Data | Android | iOS |
|---|---|---|
| API keys/tokens | Keystore-backed encrypted store | Keychain |
| normal preferences | DataStore or compatible preferences | NSUserDefaults |
| shared session DB | SQLDelight Android driver | SQLDelight native driver |
| external workspace | SAF grants | security-scoped bookmarks |
| persistent app files | filesDir | Application Support |
| cache | cacheDir | Caches |
| temporary files | cacheDir/tmp | tmp |

Secrets are represented by opaque references in common data models. They are never stored in SQLDelight, logs, crash reports, analytics, QR codes by default, or plain preferences.

## Remote connection rules

- HTTPS is default.
- LAN HTTP requires explicit per-connection opt-in and a visible warning.
- ATS exceptions are narrow and documented.
- Basic credentials and tokens are stored only in SecretStore.
- Authorization, Cookie, API key and OAuth headers are redacted before logging.
- connection profiles carry an explicit trust state and certificate policy.
- mDNS discovery does not imply trust; the user confirms an endpoint.
- QR payload import validates scheme, host, port, credential fields and insecure flag.
- no direct internet exposure guidance for OpenCode port 4096.

## Workspace rules

- use typed workspace identity, not unrestricted path strings;
- canonicalize path before access;
- reject `..`, absolute-path injection, NUL and encoded traversal;
- reject symlink escape after resolution;
- enforce selected workspace root for file and Git operations;
- retain/release iOS security-scoped access correctly;
- bookmark staleness is surfaced and reauthorization requested.

## Android runtime rules

- verify SHA-256 and expected size before extraction;
- protect against archive path traversal/symlink escape;
- pin runtime versions and manifests;
- keep update/rollback journals atomic;
- do not expose local agent server beyond loopback unless explicitly designed;
- scrub command output before diagnostics export;
- document that root/compromised-device attacks exceed Keystore/rootfs guarantees.

## iOS guest daemon rules

- listen on loopback/VM-private transport only;
- generate a random bearer token per install/boot policy using secure random;
- never ship a fixed token;
- separate stdout/stderr and bound retained log size;
- request/body/output size limits;
- process concurrency and idle timeout;
- process groups and child reaping;
- SIGINT/SIGTERM/SIGKILL support;
- graceful shutdown;
- workspace confinement and symlink checks;
- API keys never logged;
- no LAN bind;
- token handoff through a protected VM channel.

## Diagnostics/privacy

- redact tokens, credentials, user home paths where possible, query strings and prompt content by default;
- diagnostics export is user-initiated;
- crash product header is SmaCode while the existing file location remains compatible;
- implement account/data deletion and explain local versus remote deletion;
- maintain Privacy Manifest and Privacy Policy before App Store submission;
- permission usage strings: local network, microphone, speech recognition, camera;
- no claim of physical-device verification without a recorded device/result.

## Threats and mitigations

| Threat | Primary mitigation |
|---|---|
| stolen device | platform secret store, device protection, minimal plaintext |
| malicious LAN endpoint | explicit trust, TLS, auth, endpoint display |
| credential leakage in logs | centralized redaction and test fixtures |
| path traversal | canonical root confinement and symlink validation |
| runtime supply-chain attack | pin, checksum, manifest signature/SBOM |
| compromised downloaded archive | validation before extraction, size/path limits |
| process exhaustion | concurrency/time/output limits and child reaping |
| VM service exposed to LAN | loopback/private channel only |
| stale security-scoped bookmark | resolve/re-authorize, no silent fallback |
| insecure HTTP downgrade | explicit per-profile opt-in and persistent warning |
| database migration loss | fixture migration, backup/verify/rollback |
| overly broad App Store target | compile-time target separation and artifact inspection |

## Bootstrap findings

- `SecureSettingsRepository` uses `EncryptedSharedPreferences`; secrets are not plain preferences.
- the class has excessive responsibilities and must be split without changing its current file/key identity.
- some CLI credentials live inside private rootfs files; treat them as a separate lower-assurance store.
- existing notification IDs, runtime paths and encrypted keys are retained in the bootstrap PR.
