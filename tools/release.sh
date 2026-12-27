#!/usr/bin/env bash
# Package local release artifacts. Nothing in this script publishes or uploads files.
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -n "$(git status --porcelain --untracked-files=normal)" ]]; then
    echo "Build from a clean Git checkout so the source archive describes the APKs." >&2
    exit 1
fi
if [[ -n "${FWD_SPAKE2_AAR:-}" ]]; then
    echo "For a modified library supply its corresponding source and use your own packaging step." >&2
    exit 1
fi
properties="${FWD_SIGNING:-$HOME/.config/f-weardroid/signing.properties}"
[[ -r "$properties" ]] || { echo "Configure signing as described in docs/build.md" >&2; exit 1; }
scratch="$(mktemp -d)"
trap 'rm -rf -- "$scratch"' EXIT
output="$scratch/artifacts"
mkdir -p "$output"
commit="$(git rev-parse HEAD)"

python3 tools/check_translations.py
python3 tools/check_docs.py
./gradlew :core:test :phone:assembleRelease :phone:lintDebug :shared:lintDebug \
    :receiver:lintWearDebug :receiver:lintTvDebug
tools/verify_apks.sh release
version="$(python3 -c 'import json; print(json.load(open("phone/build/outputs/apk/release/output-metadata.json"))["elements"][0]["versionName"])')"
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+([-._a-zA-Z0-9]*)$ ]]
project="F-WearDroid-$version"
cp phone/build/outputs/apk/release/phone-release.apk "$output/$project-phone.apk"
for screen in wear tv; do
    cp "receiver/build/outputs/apk/$screen/release/receiver-$screen-release.apk" "$output/$project-$screen.apk"
done

# Lock the LGPL sources and their nested C submodule to the distributed library.
lib="spake2-android-2.2.1"
source_tree="${FWD_SPAKE2_SOURCE:-.local/licenses/spake2-source}"
if [[ ! -d "$source_tree" ]]; then
    source_tree="$scratch/upstream"
    git clone --quiet --depth 1 --branch 2.2.1 --recurse-submodules \
        https://github.com/MuntashirAkon/spake2-java.git "$source_tree"
fi
sub=android/src/main/cpp/spake2-c
revision=7615ddd680b990e14513ebb66eac4cb0dbf82464
native=0d15933e5ba3e662cb01245a7ac0dc9fca3eac31
[[ "$(git -C "$source_tree" rev-parse HEAD)" == "$revision" ]]
[[ "$(git -C "$source_tree/$sub" rev-parse HEAD)" == "$native" ]]
mkdir -p "$scratch/$lib/$sub"
git -C "$source_tree" archive "$revision" | tar -xf - -C "$scratch/$lib"
git -C "$source_tree/$sub" archive "$native" | tar -xf - -C "$scratch/$lib/$sub"
tar -C "$scratch" --sort=name --owner=0 --group=0 --numeric-owner --mtime="@$(git -C "$source_tree" log -1 --format=%ct)" \
    -czf "$output/$lib-source.tar.gz" "$lib"
[[ -z "$(git status --porcelain --untracked-files=normal)" && "$(git rev-parse HEAD)" == "$commit" ]]
git archive --prefix="$project/" --format=tar.gz -o "$output/$project-source.tar.gz" "$commit"
(
    cd "$output"
    sha256sum -- *.apk *.tar.gz > SHA256SUMS
    sha256sum -c SHA256SUMS
)
mkdir -p dist
cp "$output/"* dist/
echo "Artifacts ready in dist/ for commit $commit"
