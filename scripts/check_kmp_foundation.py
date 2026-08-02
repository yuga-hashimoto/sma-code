#!/usr/bin/env python3
"""Validate the intentionally small SmaCode KMP foundation and compatibility boundaries."""

from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
errors: list[str] = []


def require_text(path: str, *needles: str) -> None:
    file_path = ROOT / path
    if not file_path.is_file():
        errors.append(f"missing file: {path}")
        return
    text = file_path.read_text(encoding="utf-8")
    for needle in needles:
        if needle not in text:
            errors.append(f"{path}: missing {needle!r}")


def forbid_text(path: str, *needles: str) -> None:
    file_path = ROOT / path
    if not file_path.is_file():
        return
    text = file_path.read_text(encoding="utf-8")
    for needle in needles:
        if needle in text:
            errors.append(f"{path}: forbidden {needle!r}")


require_text("settings.gradle.kts", 'include(":shared")')
require_text("build.gradle.kts", 'id("org.jetbrains.compose") version "1.7.3" apply false')
require_text("app/build.gradle.kts", 'implementation(project(":shared"))')
require_text(
    "shared/build.gradle.kts",
    'id("org.jetbrains.kotlin.multiplatform")',
    'id("org.jetbrains.compose")',
    "androidTarget {",
    "iosX64()",
    "iosArm64()",
    "iosSimulatorArm64()",
    'baseName = "SmaCodeShared"',
    'namespace = "com.yugahashimoto.smacode.shared"',
)
require_text(
    "shared/src/commonMain/kotlin/com/yugahashimoto/andcode/core/ProductIdentity.kt",
    'const val DISPLAY_NAME = "SmaCode"',
)
require_text(
    "shared/src/commonMain/kotlin/com/yugahashimoto/smacode/runtime/RuntimeFeatureFlags.kt",
    "data class RuntimeFeatureFlags",
    "expect val platformRuntimeFeatureFlags",
)
require_text(
    "shared/src/androidMain/kotlin/com/yugahashimoto/smacode/runtime/PlatformRuntimeFeatureFlags.android.kt",
    "localRuntimeEnabled = true",
    "iosVmRuntimeEnabled = false",
)
require_text(
    "shared/src/iosMain/kotlin/com/yugahashimoto/smacode/runtime/PlatformRuntimeFeatureFlags.ios.kt",
    "localRuntimeEnabled = false",
    "iosVmRuntimeEnabled = false",
)
require_text(
    "shared/src/commonMain/kotlin/com/yugahashimoto/smacode/ui/SmaCodeApp.kt",
    "@Composable",
    "SmaCodeTheme",
)
require_text(
    "shared/src/commonMain/composeResources/values/strings.xml",
    '<string name="app_name">SmaCode</string>',
)
require_text(
    "iosApp/SmaCode/App.swift",
    "@main",
    "struct SmaCodeApp: App",
)
require_text(
    "iosApp/SmaCode/ContentView.swift",
    "import SmaCodeShared",
    "MainViewController",
)
require_text(
    "iosApp/project.yml",
    'PRODUCT_BUNDLE_IDENTIFIER: com.yugahashimoto.smacode',
    "./gradlew :shared:embedAndSignAppleFrameworkForXcode",
    '"SmaCodeShared"',
)
require_text(
    "iosApp/SmaCode.xcodeproj/project.pbxproj",
    "Build SmaCode shared framework",
    ":shared:embedAndSignAppleFrameworkForXcode",
    "SmaCodeShared",
)
require_text(
    ".github/workflows/ios.yml",
    ":shared:testDebugUnitTest",
    ":shared:linkDebugFrameworkIosX64",
    ":shared:linkDebugFrameworkIosArm64",
    ":shared:linkDebugFrameworkIosSimulatorArm64",
    "generic/platform=iOS Simulator",
    "CODE_SIGNING_ALLOWED=NO",
    ":shared:iosSimulatorArm64Test --device",
)
require_text(
    ".github/workflows/android.yml",
    "Validate KMP foundation",
    "python scripts/check_kmp_foundation.py",
    ":shared:testDebugUnitTest",
)

common_root = ROOT / "shared/src/commonMain/kotlin"
for path in common_root.rglob("*.kt") if common_root.exists() else []:
    text = path.read_text(encoding="utf-8")
    for forbidden in (
        "import android.",
        "android.content.Context",
        "android.net.Uri",
        "java.io.File",
        "java.nio.file",
        "android.app.",
        "android.os.",
    ):
        if forbidden in text:
            errors.append(f"{path.relative_to(ROOT)}: commonMain contains {forbidden!r}")

    # Compose Multiplatform intentionally uses androidx.compose.* in common code.
    for line in text.splitlines():
        stripped = line.strip()
        if stripped.startswith("import androidx.") and not stripped.startswith("import androidx.compose."):
            errors.append(
                f"{path.relative_to(ROOT)}: commonMain contains Android-only/non-Compose import {stripped!r}"
            )

# Foundation scope must not mutate compatibility-sensitive Android values.
require_text(
    "app/build.gradle.kts",
    'namespace = "com.yugahashimoto.andcode"',
    'applicationId = "com.yugahashimoto.andcode"',
)
require_text(
    "app/src/main/AndroidManifest.xml",
    "com.yugahashimoto.andcode.PERMISSION_RESPONSE",
    "com.yugahashimoto.andcode.RUN_SCHEDULE",
)
forbid_text("iosApp/project.yml", "QEMU", "UTM", "ios-vm")
forbid_text("iosApp/SmaCode.xcodeproj/project.pbxproj", "QEMU", "UTM", "ios-vm")

if errors:
    print("\n".join(errors))
    sys.exit(1)

print("SmaCode KMP foundation checks passed.")
