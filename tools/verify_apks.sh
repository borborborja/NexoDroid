#!/usr/bin/env bash
# Verify both package signatures and the two companion APKs embedded by the phone build.
set -euo pipefail
cd "$(dirname "$0")/.."
variant="${1:-release}"
case "$variant" in debug|release) ;; *) echo "Use debug or release" >&2; exit 2 ;; esac
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${sdk:?Set ANDROID_HOME to your Android SDK}"
build_tools="${BUILD_TOOLS:-$(find -L "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)}"
phone="phone/build/outputs/apk/$variant/phone-$variant.apk"
if [[ -n "${2:-}" ]]; then phone="$2/phone.apk"; fi
identity=""
version=""
for screen in phone wear tv; do
    file="$phone"
    if [[ "$screen" != phone ]]; then
        file="receiver/build/outputs/apk/$screen/$variant/receiver-$screen-$variant.apk"
        if [[ -n "${2:-}" ]]; then file="$2/$screen.apk"; fi
        unzip -p "$phone" "assets/$screen.apk" | cmp "$file" -
    fi
    cert="$(java -jar "$build_tools/lib/apksigner.jar" verify --print-certs "$file" | awk '/^Signer #1 certificate SHA-256 digest:/ {print $NF}')"
    [[ -n "$cert" ]]
    if [[ -z "$identity" ]]; then identity="$cert"; fi
    [[ "$cert" == "$identity" ]] || { echo "Signing keys differ" >&2; exit 1; }
    "$build_tools/zipalign" -c -P 16 4 "$file"
    # ZIP alignment alone cannot tell whether native code can load on a 16 KiB page device.
    python3 - "$file" <<'PY'
from struct import unpack_from
from sys import argv
from zipfile import ZipFile

with ZipFile(argv[1]) as apk:
    for member in apk.namelist():
        if not member.startswith(("lib/arm64-v8a/", "lib/x86_64/")) or not member.endswith(".so"):
            continue
        elf = apk.read(member)
        if not elf.startswith(b"\x7fELF\x02\x01"):
            raise SystemExit(f"Unexpected ELF header in {member}")
        table, = unpack_from("<Q", elf, 32)
        stride, count = unpack_from("<HH", elf, 54)
        headers = [table + n * stride for n in range(count)]
        loads = [offset for offset in headers if unpack_from("<I", elf, offset)[0] == 1]
        if not loads or any(unpack_from("<Q", elf, offset + 48)[0] < 16384 for offset in loads):
            raise SystemExit(f"Check 16 KiB ELF alignment in {member}")
PY
    badging="$("$build_tools/aapt2" dump badging "$file")"
    grep -F "package: name='org.fweardroid.$screen'" <<<"$badging"
    grep -Fxq "application-label:'NexoDroid'" <<<"$badging" || { echo "Wrong $screen app label" >&2; exit 1; }
    release="$(sed -n "s/^package: .*\(versionCode='[0-9]*' versionName='[^']*'\).*/\1/p" <<<"$badging")"
    [[ -n "$release" ]]
    if [[ -z "$version" ]]; then version="$release"; fi
    [[ "$version" == "$release" ]] || { echo "Versions differ for $screen and phone" >&2; exit 1; }
    unzip -tq "$file" 'assets/licenses/*' 'assets/official.jsonl' >/dev/null
    sha256sum "$file"
done
printf 'Verified %s build, signer SHA-256 %s\n' "$variant" "$identity"
