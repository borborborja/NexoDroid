#!/usr/bin/env python3
"""Check the exact resource and formatting contract shared by all three APKs."""

from collections import Counter
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

RES = Path(__file__).resolve().parents[1] / "shared/src/main/res"
TAG = "{http://schemas.android.com/apk/res/android}name"
FORMAT = re.compile(r"%(?:\d+\$)?[sdf]")
FAILURES = []


def messages(file):
    if not file.exists():
        FAILURES.append(f"Missing resource file {file}")
        return {}
    values = {}
    for item in ET.parse(file).iterfind("string"):
        key = item.get("name")
        value = "".join(item.itertext()).strip()
        if not value or key in values:
            FAILURES.append(f"{file} contains a duplicate or blank entry for {key}")
        if re.search(r"(?<!\\)['\"]", value):
            FAILURES.append(f"{file} has an unescaped quote in {key}")
        values[key] = value
    return values


def main():
    tags = [e.get(TAG) for e in ET.parse(RES / "xml/locales_config.xml").iterfind("locale")]
    if "en" not in tags or len(tags) != len(set(tags)):
        FAILURES.append("English must be present in a list of distinct language tags")
    base = messages(RES / "values/strings.xml")
    expected = set()
    for tag in tags:
        # Android uses the legacy resource code "in" for Indonesian.
        qualifier = {"en": "", "id": "-in"}.get(tag, "-" + tag)
        path = RES / ("values" + qualifier) / "strings.xml"
        expected.add(path)
        localized = messages(path)
        if not localized:
            continue
        for key in sorted(base.keys() ^ localized.keys()):
            FAILURES.append(f"{tag} has a missing or unexpected resource named {key}")
        for key in base.keys() & localized.keys():
            if Counter(FORMAT.findall(base[key])) != Counter(FORMAT.findall(localized[key])):
                FAILURES.append(f"{tag} has incompatible placeholders in {key}")
    for path in set(RES.glob("values*/strings.xml")) - expected:
        FAILURES.append(f"Unexpected locale {path.parent.name} absent from locales_config.xml")
    if FAILURES:
        print("\n".join(FAILURES), file=sys.stderr)
        return 1
    print(f"OK — {len(tags)} languages with {len(base)} strings apiece")
    return 0


if __name__ == "__main__":
    sys.exit(main())
