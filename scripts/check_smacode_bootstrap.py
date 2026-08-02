#!/usr/bin/env python3

from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

errors = []

def resource_keys(path):
    root = ET.parse(path).getroot()
    return {node.attrib["name"] for node in root if "name" in node.attrib}

for base_name in ("strings.xml", "star_support.xml", "ui_cleanup_strings.xml"):
    source = Path("app/src/main/res/values") / base_name
    expected = resource_keys(source)
    for candidate in sorted(Path("app/src/main/res").glob(f"values-*/{base_name}")):
        actual = resource_keys(candidate)
        missing = sorted(expected - actual)
        extra = sorted(actual - expected)
        if missing:
            errors.append(f"{candidate}: missing keys {missing}")
        if extra:
            errors.append(f"{candidate}: extra keys {extra}")

for candidate in sorted(Path("app/src/main/res").glob("values*/strings.xml")):
    root = ET.parse(candidate).getroot()
    names = {node.attrib.get("name"): "".join(node.itertext()) for node in root}
    if names.get("app_name") != "SmaCode":
        errors.append(f"{candidate}: app_name={names.get('app_name')!r}")
    if names.get("cd_app_logo") != "SmaCode":
        errors.append(f"{candidate}: cd_app_logo={names.get('cd_app_logo')!r}")

for path in [Path("README.md"), Path("README.ja.md"), *sorted(Path("docs/architecture/smacode").rglob("*.md"))]:
    text = path.read_text()
    for target in re.findall(r"\]\(([^)]+)\)", text):
        target = target.strip().split(" ", 1)[0]
        if target.startswith(("http://", "https://", "mailto:", "#")):
            continue
        clean = target.split("#", 1)[0]
        if not clean:
            continue
        resolved = (path.parent / clean).resolve()
        if not resolved.exists():
            errors.append(f"{path}: broken relative link {target}")

visible_paths = [
    Path("README.md"),
    Path("README.ja.md"),
    Path("CONTRIBUTING.md"),
    Path("THIRD_PARTY_NOTICES.md"),
    Path("settings.gradle.kts"),
    *sorted(Path("app/src/main/res").glob("values*/*.xml")),
    *sorted(Path("docs/architecture/smacode").rglob("*.md")),
]
for path in visible_paths:
    text = path.read_text()
    for variant in ("Smacode", "Sma Code", "SMACODE", "Sma-Code"):
        if variant in text:
            errors.append(f"{path}: forbidden spelling {variant}")

gradle = Path("app/build.gradle.kts").read_text()
manifest = Path("app/src/main/AndroidManifest.xml").read_text()
required = [
    ('namespace = "com.yugahashimoto.andcode"', gradle),
    ('applicationId = "com.yugahashimoto.andcode"', gradle),
    ('com.yugahashimoto.andcode.PERMISSION_RESPONSE', manifest),
    ('com.yugahashimoto.andcode.RUN_SCHEDULE', manifest),
]
for needle, haystack in required:
    if needle not in haystack:
        errors.append(f"compatibility invariant missing: {needle}")

if errors:
    print("\n".join(errors))
    sys.exit(1)

print("SmaCode bootstrap resource, link, spelling, and compatibility checks passed.")
