#!/usr/bin/env python3
"""Regression tests for the commonMain agent-backend dependency guard."""

from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[1]
COMMON = ROOT / "shared" / "src" / "commonMain"
CHECKER = ROOT / "scripts" / "check_agent_backend_boundaries.py"


class AgentBackendBoundaryTest(unittest.TestCase):
    def run_checker(self) -> subprocess.CompletedProcess[str]:
        return subprocess.run(
            [sys.executable, str(CHECKER)],
            cwd=ROOT,
            text=True,
            capture_output=True,
            check=False,
        )

    def test_current_common_sources_pass(self) -> None:
        result = self.run_checker()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)

    def test_forbidden_common_probe_fails_and_is_removed(self) -> None:
        probe: Path | None = None
        try:
            with tempfile.NamedTemporaryFile(
                mode="w",
                suffix="BoundaryProbe.kt",
                prefix="AgentBackend",
                dir=COMMON,
                delete=False,
                encoding="utf-8",
            ) as output:
                probe = Path(output.name)
                output.write("package probe\nimport android.content.Context\n")

            result = self.run_checker()
            self.assertNotEqual(0, result.returncode)
            self.assertIn("android.", result.stdout)
        finally:
            if probe is not None:
                probe.unlink(missing_ok=True)

        self.assertFalse(probe.exists())
        self.assertEqual(0, self.run_checker().returncode)


if __name__ == "__main__":
    unittest.main()
