#!/usr/bin/env python3
"""Import a release into a temporary unsigned F-Droid index and check its listings."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

from check_fdroid import MODULES, ROOT, main as check_listings, release_version
from signatures import CERTIFICATE, sha256


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def check_package(package, screen, version, code, digest):
    metadata = package["metadata"]
    require(metadata["license"] == "CC0-1.0", f"Unexpected license for {screen}")
    require(metadata["preferredSigner"] == CERTIFICATE, f"Unexpected signer for {screen}")
    require(set(package["versions"]) == {digest}, f"Unexpected indexed APK for {screen}")
    release = package["versions"][digest]
    manifest = release["manifest"]
    require((manifest["versionName"], manifest["versionCode"]) == (version, code),
            f"Wrong indexed version for {screen}")
    require(manifest["signer"]["sha256"] == [CERTIFICATE], f"Wrong APK signer for {screen}")

    play = ROOT / MODULES[screen] / "play"
    listings = play / "listings"
    languages = {folder.name for folder in listings.iterdir() if folder.is_dir()}
    fields = [(metadata["name"], listings, "title.txt"),
              (metadata["summary"], listings, "short-description.txt"),
              (metadata["description"], listings, "full-description.txt"),
              (release["whatsNew"], play / "release-notes", "default.txt")]
    for data, base, filename in fields:
        require(set(data) == languages, f"Missing or unexpected languages for {screen} {filename}")
        for language in languages:
            path = base / language / filename
            require(data[language].strip() == path.read_text(encoding="utf-8").strip(),
                    f"Listing changed during import: {path.relative_to(ROOT)}")

    require(metadata["icon"].get("en-US"), f"Missing default icon for {screen}")
    require(set(metadata["screenshots"]) == {screen}, f"Mixed screenshot types for {screen}")
    for language in languages:
        folder = listings / language / "graphics" / f"{screen}-screenshots"
        count = len(list(folder.glob("*.png")))
        require(len(metadata["screenshots"][screen].get(language, [])) == count,
                f"Screenshot count mismatch for {screen} ({language})")
    print(f"OK — {screen} {version} ({code}), {len(languages)} languages, signer and APK verified")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, help="directory with the three published NexoDroid APKs")
    args = parser.parse_args()
    try:
        from fdroidserver.common import get_first_signer_certificate
    except ImportError:
        raise SystemExit("Install fdroidserver in the current Python environment")
    require(shutil.which("fdroid"), "Put the fdroid command on PATH")
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    require(sdk and Path(sdk).is_dir(), "Set ANDROID_HOME to your Android SDK")
    check_listings()
    version, code = release_version()
    records = json.loads((ROOT / "signatures" / f"v{version}.json").read_text())

    with tempfile.TemporaryDirectory(prefix="nexodroid-store-") as tmp:
        folder = Path(tmp)
        repo = folder / "repo"
        repo.mkdir()
        shutil.copytree(ROOT / "fdroid/metadata", folder / "metadata")
        for screen in MODULES:
            apk = args.directory / f"NexoDroid-{version}-{screen}.apk"
            require(apk.is_file() and sha256(apk) == records[screen]["sha256"], f"Missing or changed {apk}")
            app = f"org.fweardroid.{screen}"
            shutil.copyfile(apk, repo / f"{app}_{code}.apk")
            # Each package sees the whole set of listings, as in an upstream checkout.
            for module in MODULES.values():
                shutil.copytree(ROOT / module / "play", folder / "build" / app / module / "play")

        # fdroidserver needs a public certificate even for a throwaway unsigned index.
        cert = get_first_signer_certificate(str(repo / f"org.fweardroid.phone_{code}.apk"))
        require(cert and hashlib.sha256(cert).hexdigest() == CERTIFICATE, "Unexpected phone certificate")
        shutil.copyfile(ROOT / MODULES["phone"] / "play/listings/en-US/graphics/icon/icon.png", folder / "icon.png")
        (folder / "config").mkdir()
        (folder / "config/categories.yml").write_text("App Store & Updater:\n  name: App Store & Updater\n")
        # JSON is a YAML subset. Quote paths and keys using the standard encoder.
        (folder / "config.yml").write_text(json.dumps({
            "sdk_path": str(Path(sdk).resolve()), "build_tools": "35.0.0",
            "repo_url": "https://example.invalid/repo", "repo_name": "NexoDroid offline check",
            "repo_icon": "icon.png", "repo_pubkey": cert.hex(), "archive_older": 0,
        }))
        subprocess.run(["fdroid", "update", "--nosign", "--no-color"], cwd=folder, check=True)
        packages = json.loads((repo / "index-v2.json").read_text())["packages"]
        require(set(packages) == {f"org.fweardroid.{screen}" for screen in MODULES}, "Package mismatch")
        for screen in MODULES:
            check_package(packages[f"org.fweardroid.{screen}"], screen, version, code, records[screen]["sha256"])


if __name__ == "__main__":
    main()
