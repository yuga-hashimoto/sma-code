#!/usr/bin/env python3
"""Ensure shared commonMain contains no platform-specific imports."""

from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
COMMON = ROOT / "shared" / "src" / "commonMain"

FORBIDDEN = [
    "android.",
    "androidx.",
    # Precise token: the Android type is forbidden, while pure-common APIs that merely contain
    # the word (kotlinx.coroutines.currentCoroutineContext) stay allowed.
    "android.content.Context",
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
