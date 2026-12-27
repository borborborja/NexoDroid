#!/usr/bin/env python3
"""Record or reapply detached public APK signatures using F-Droid's apksigcopier.

An unsigned build can only reproduce a release if its code and assets match.
No private key is used here. Every restored file must pass Android verification
and match the exact bytes recorded by the offline release maintainer.
"""
import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
CERTIFICATE = "308917e09425ac73ab08152157820373b88ec11d793aa0dc1cf3747fffc5b62b"
SCREENS = ("wear", "tv", "phone")


def sha256(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def verify(apk):
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    signer = Path(sdk or "") / "build-tools/35.0.0/apksigner"
    if signer.is_file():
        command = ["java", "-jar", str(signer.parent / "lib/apksigner.jar")]
    else:
        command = ["apksigner"]
    result = subprocess.check_output(command + ["verify", "--print-certs", str(apk)], text=True)
    digests = re.findall(r"^Signer #\d+ certificate SHA-256 digest: (\w+)$", result, re.M)
    if digests != [CERTIFICATE]:
        raise SystemExit(f"Unexpected APK signing certificate for {apk.name}")


def record(apk):
    verify(apk)
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["apksigcopier", "extract", apk, tmp], check=True)
        folder = Path(tmp)
        if {item.name for item in folder.iterdir()} != {"APKSigningBlock", "APKSigningBlockOffset"}:
            raise SystemExit("Expected only the APK signing block and offset")
        return {
            "sha256": sha256(apk),
            "offset": int((folder / "APKSigningBlockOffset").read_text()),
            "signingBlock": base64.b64encode((folder / "APKSigningBlock").read_bytes()).decode(),
        }


def restore(manifest, screen, unsigned, output):
    entry = json.loads(manifest.read_text())[screen]
    output.parent.mkdir(exist_ok=True, parents=True)
    with tempfile.TemporaryDirectory() as tmp:
        folder = Path(tmp)
        offset = entry["offset"]
        raw = base64.b64decode(entry["signingBlock"], validate=True)
        if not (0 < offset <= unsigned.stat().st_size + 65536 and 0 < len(raw) <= 65536):
            raise SystemExit("Invalid signing metadata")
        (folder / "APKSigningBlockOffset").write_text(f"{offset}\n")
        (folder / "APKSigningBlock").write_bytes(raw)
        signed = folder / "result.apk"
        subprocess.run(["apksigcopier", "patch", folder, unsigned, signed], check=True)
        if sha256(signed) != entry["sha256"]:
            raise SystemExit(f"{screen} differs from the signed release. Check the source and build tools.")
        verify(signed)
        shutil.copyfile(signed, output)
    print(f"Reproduced {screen} {entry['sha256']}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_subparsers(dest="action", required=True)
    modes.add_parser("record", help="Extract public signatures after a local signed build")
    build = modes.add_parser("restore", help="Reproduce a signed APK from an unsigned build")
    build.add_argument("manifest", type=Path)
    build.add_argument("screen", choices=SCREENS)
    build.add_argument("unsigned", type=Path)
    build.add_argument("signed", type=Path)
    args = parser.parse_args()
    if args.action == "restore":
        restore(args.manifest, args.screen, args.unsigned, args.signed)
        return
    subprocess.run([ROOT / "tools/verify_apks.sh", "release"], cwd=ROOT, check=True)
    phone = ROOT / "phone/build/outputs/apk/release"
    version = json.loads((phone / "output-metadata.json").read_text())["elements"][0]["versionName"]
    if not re.fullmatch(r"\d+\.\d+\.\d+", version):
        raise SystemExit("Unexpected release version")
    records = {}
    for screen in SCREENS:
        apk = phone / "phone-release.apk" if screen == "phone" else (
            ROOT / f"receiver/build/outputs/apk/{screen}/release/receiver-{screen}-release.apk"
        )
        records[screen] = record(apk)
    target = ROOT / "signatures" / f"v{version}.json"
    target.parent.mkdir(exist_ok=True)
    encoded = json.dumps(records, indent=2) + "\n"
    if target.exists() and target.read_text() != encoded:
        raise SystemExit(f"{target.name} already exists. Increment the version before a new release.")
    target.write_text(encoded)
    print("Recorded", target.relative_to(ROOT))


if __name__ == "__main__":
    main()
