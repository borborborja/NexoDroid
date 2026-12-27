#!/usr/bin/env python3
"""Check all three store listings and the shared release version offline."""

from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

from signatures import CERTIFICATE

ROOT = Path(__file__).resolve().parents[1]
MODULES = {"phone": "phone/src/main", "tv": "receiver/src/tv", "wear": "receiver/src/wear"}
RES = ROOT / "shared/src/main/res"
ANDROID_NAME = "{http://schemas.android.com/apk/res/android}name"
LOCALES = {"en": "en-US", "zh": "zh-CN"}


def check_text(path, limit, single_line=False):
    text = path.read_text(encoding="utf-8").strip() if path.is_file() else ""
    if not text or len(text) > limit or (single_line and "\n" in text):
        raise SystemExit(f"Missing or invalid {path.relative_to(ROOT)} (1–{limit} characters)")


def release_version():
    gradle = (ROOT / "build.gradle.kts").read_text()
    version = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)[1]
    return version, int(re.search(r"versionCode\s*=\s*(\d+)", gradle)[1])


def main():
    languages = [item.get(ANDROID_NAME) for item in ET.parse(RES / "xml/locales_config.xml").getroot()]
    expected = {LOCALES.get(lang, lang) for lang in languages}
    version, code = release_version()
    image_count = 0
    for screen, module in MODULES.items():
        play = ROOT / module / "play"
        listings = play / "listings"
        for folder in (listings, play / "release-notes"):
            actual = {p.name for p in folder.iterdir() if p.is_dir()}
            if actual != expected:
                sys.exit(f"Store language mismatch for {folder.relative_to(ROOT)}: {actual ^ expected}")
        for language in expected:
            folder = listings / language
            check_text(folder / "title.txt", 50, True)
            check_text(folder / "short-description.txt", 80, True)
            check_text(folder / "full-description.txt", 4000)
            check_text(play / "release-notes" / language / "default.txt", 500)
        images = listings / "en-US/graphics"
        if not (images / "icon/icon.png").is_file() or not list((images / f"{screen}-screenshots").glob("*.png")):
            sys.exit(f"Missing default {screen} icon or screenshot")
        for image in listings.rglob("*.png"):
            if image.parent.name.endswith("-screenshots") and image.parent.name != f"{screen}-screenshots":
                sys.exit(f"Wrong device screenshot in {image}")
            with image.open("rb") as png:
                if png.read(8) != b"\x89PNG\r\n\x1a\n":
                    sys.exit(f"Invalid PNG header in {image}")
            image_count += 1
        recipe = (ROOT / f"fdroid/metadata/org.fweardroid.{screen}.yml").read_text().splitlines()
        for field in [f"CurrentVersion: {version}", f"CurrentVersionCode: {code}",
                      f"  - versionName: {version}", f"    versionCode: {code}", f"    commit: v{version}",
                      f"AllowedAPKSigningKeys: {CERTIFICATE}",
                      f"    subdir: {module.split('/')[0]}", f"      - {'yes' if screen == 'phone' else screen}",
                      f"Binaries: https://github.com/borborborja/NexoDroid/releases/download/v%v/NexoDroid-%v-{screen}.apk"]:
            if field not in recipe:
                sys.exit(f"Missing or stale field in {screen} recipe: {field.strip()}")
    print(f"OK — {len(MODULES)} F-Droid listings, {len(expected)} languages each, {image_count} images")


if __name__ == "__main__":
    main()
