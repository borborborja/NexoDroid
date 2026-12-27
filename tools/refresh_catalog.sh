#!/usr/bin/env bash
# The Gradle task verifies the JAR publisher pin, hash, byte length and timestamp before writing.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p .local
scratch="$(mktemp -d "$PWD/.local/catalog-fetch.XXXXXX")"
trap 'rm -rf -- "$scratch"' EXIT
case "${1:---refresh}" in
    --check)
        ./gradlew :core:seed "-PseedOutput=$scratch/verified.jsonl"
        cmp shared/src/main/assets/official.jsonl "$scratch/verified.jsonl"
        echo 'The checked-in starter catalog matches the local signed inputs.'
        ;;
    --refresh)
        get() {
            curl --fail --silent --show-error --location --retry 2 --max-time 300 \
                --proto '=https' --proto-redir '=https' --max-filesize "$3" \
                "https://f-droid.org/repo/$1" --output "$scratch/$2"
        }
        get entry.jar entry.jar 1048576
        get index-v2.json index.json 335544320
        ./gradlew :core:seed "-PcatalogInput=$scratch"
        mkdir -p .local/catalog
        mv -f "$scratch/entry.jar" "$scratch/index.json" .local/catalog/
        echo 'Review the starter catalog diff and the app counts in the documentation.'
        ;;
    *) echo "Use --refresh or --check" >&2; exit 2 ;;
esac
