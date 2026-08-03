#!/usr/bin/env python3
"""Enforce the Issue #4 common/Android agent backend boundary."""

from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
COMMON = ROOT / "shared" / "src" / "commonMain"
FORBIDDEN = (
    "android.",
    "androidx.",
    # Precise token: the Android type is forbidden, while pure-common APIs that merely contain
    # the word (kotlinx.coroutines.currentCoroutineContext) stay allowed.
    "android.content.Context",
    "Uri",
    "java.io.File",
    "java.nio.file",
    "OpenCodeBackend",
    "RuntimeTarget",
)
ALLOWED = ("androidx.compose.",)

errors: list[str] = []
for source in COMMON.rglob("*.kt"):
    for line_number, line in enumerate(source.read_text(encoding="utf-8").splitlines(), 1):
        for token in FORBIDDEN:
            if token in line:
                if any(allowed in line for allowed in ALLOWED):
                    continue
                errors.append(f"{source.relative_to(ROOT)}:{line_number}: forbidden {token!r}: {line.strip()}")

if errors:
    print("\n".join(errors))
    sys.exit(1)

print("agent backend boundary check passed")
