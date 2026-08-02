# License and redistribution review

Date: 2026-08-02

This is an engineering gate, not legal advice. “Repository license” does not automatically grant permission to redistribute every downloaded binary, model, Linux package, trademark, or service client.

## Current findings

| Component | Observed status | Product decision |
|---|---|---|
| inherited AndCode source | MIT (`LICENSE`) | retain copyright/attribution |
| OpenCode (`anomalyco/opencode`) | GitHub metadata reports MIT | source/client integration allowed subject to notice; verify release asset provenance |
| Claude Code | proprietary product/documentation; redistribution not established | do not bundle binary until written terms are confirmed |
| Antigravity CLI | GitHub metadata `NOASSERTION` | do not bundle/redistribute until an authoritative license is located |
| UTM repository | GitHub metadata reports Apache-2.0 | repository-level license only; QEMU and bundled components require separate review |
| QEMU | GPL/LGPL component mix; executable is generally GPLv2 | no production embedding before linkage/source-offer/App Store analysis |
| iSH | GitHub metadata `NOASSERTION` | inspect full license tree before copying/integration |
| a-Shell | BSD-3-Clause | attribution required; inspect bundled commands separately |
| ios_system | BSD-3-Clause | attribution required; bundled command sources separately licensed |
| SwiftTerm | MIT | notice/attribution |
| Paseo | GitHub metadata `NOASSERTION` | architecture reference only until license confirmed |
| Alpine Linux | distribution/package-specific licenses | image/package SBOM and source obligations |
| Debian | distribution/package-specific licenses | image/package SBOM and source obligations |
| BusyBox | GPL-2.0 | source/offer obligations when distributed |
| PRoot | GPL-2.0 family | source and modification obligations; verify exact version/files |
| Ktor | Apache-2.0 | NOTICE/license handling |
| SQLDelight | Apache-2.0 | NOTICE/license handling |
| Compose Multiplatform | Apache-2.0 | NOTICE/license handling |
| Koin | Apache-2.0 | NOTICE/license handling |
| kotlinx libraries | Apache-2.0 | notice inventory |
| OpenSSL | Apache-2.0 in modern versions | version-specific review |
| libssh | LGPL family | linkage/relinking and notice review |
| AndroidX/Room/OkHttp | Apache-2.0 | standard notice inventory |
| TensorFlow Lite artifacts/model | Apache-2.0 plus model provenance | preserve license and model source |

## Hard gates

The following may not be bundled in an App Store, TestFlight, Experimental, or sideload artifact until a row-level approval is recorded:

- Claude Code binary;
- Antigravity binary;
- QEMU/UTM-derived binary or source;
- Linux rootfs image;
- BusyBox/PRoot modifications;
- native crypto/SSH libraries;
- any auto-downloaded executable whose terms prohibit redistribution or dynamic code delivery.

## App Store collision risks

- copyleft source-delivery obligations must be satisfiable without adding App Store restrictions;
- static linking to LGPL/GPL components can trigger relinking/source obligations;
- downloaded executable code and general-purpose VM behavior require guideline review;
- self-update of embedded runtimes is disabled for experimental iOS builds;
- an App Store target must compile without VM/runtime binaries rather than merely hiding UI.

## Required artifacts before shipping

1. dependency lock and license report;
2. SBOM per Android and each iOS target;
3. bundled file manifest with source URL, version, SHA-256 and license;
4. NOTICE screen/file;
5. source-offer/source archive process for copyleft components;
6. trademark review for OpenCode, Claude, Antigravity and UTM names;
7. third-party privacy/data-flow inventory;
8. reproducible evidence that App Store target excludes experimental VM artifacts.

## Primary references checked

- repository metadata for the OSS projects listed above, accessed through GitHub on 2026-08-02;
- component `LICENSE`, `COPYING`, `NOTICE` and submodule files must be reviewed before code copying;
- Apple App Review Guidelines: `https://developer.apple.com/app-store/review/guidelines/`.

## Current conclusion

- Android source continuation under MIT: **GO**.
- KMP/Compose/Ktor/SQLDelight application code: **GO with notices**.
- iOS Remote-only distribution: **CONDITIONAL GO**, pending Apple signing/privacy completion.
- embedded iOS VM: **UNVERIFIED**.
- Claude/Antigravity binary redistribution: **NO-GO until authoritative permission is documented**.
