# Preparing NexoDroid for F-Droid

[Home](../README.md) · [Build guide](build.md) · [Privacy](../PRIVACY.md) · [Security](../SECURITY.md)

NexoDroid is an independent F-Droid client. The first public distribution is on [GitHub Releases](https://github.com/borborborja/NexoDroid/releases). The files in this repository are draft packaging materials. They have not been submitted to or approved by the F-Droid project.

## What to submit

| Package | Build recipe | Store listing |
| --- | --- | --- |
| Android phone | [org.fweardroid.phone](../fdroid/metadata/org.fweardroid.phone.yml) | [phone](../phone/src/main/play) |
| Wear OS | [org.fweardroid.wear](../fdroid/metadata/org.fweardroid.wear.yml) | [watch](../receiver/src/wear/play) |
| Android TV | [org.fweardroid.tv](../fdroid/metadata/org.fweardroid.tv.yml) | [TV](../receiver/src/tv/play) |

The phone is the main entry point. The watch and TV apps are useful standalone stores, including on devices where wireless debugging is unavailable. Their original Android IDs preserve upgrades. Each recipe pins the developer's signing certificate and uses `Binaries` for [reproducible verification](https://f-droid.org/docs/Reproducible_Builds/).

Read the current [inclusion policy](https://f-droid.org/docs/Inclusion_Policy/) before requesting inclusion. In particular, F-Droid normally expects six months of active public development. It lists exceptions, including demonstrated use or a maintainer who already maintains apps there. Collect feedback on physical devices, document fixes and review the policy again before submission. The first public repository was created on 27 December 2026.

## What users approve

The official F-Droid repository is enabled by default. NexoDroid checks the index signing key to identify the publisher. A custom name such as “F-Droid” cannot grant a third-party repository that status. The phone, watch and TV warn about external APKs when adding such a source and before downloading from it. The user must request each download. A receiver asks for approval again before passing an APK to Android.

Local files and transfers that the receiver cannot match against its own official catalog also display that warning. This includes a bundled receiver update sent over the paired connection. The phone separately identifies this as a companion update. There is no background APK updater.

## How a phone build includes two signed apps

The source contains no prebuilt APKs. During an unsigned release build Gradle compiles the watch and TV variants first. The [companion asset task](../phone/build.gradle.kts) runs [a small verification script](../tools/signatures.py) with their public signing metadata. It calls [apksigcopier](https://packages.debian.org/trixie/apksigcopier) and Android's `apksigner`. Both files must have the recorded SHA-256 digest and expected signer before Gradle bundles them. The outer phone APK remains unsigned for F-Droid's independent verification. Each standalone receiver build produces its own unsigned APK.

A private key is never needed on the build server. No companion is downloaded as a build input. The public signing blocks in [the release manifest](../signatures/v0.1.2.json) are bound to these exact builds. The [release procedure](build.md#reproduce-a-published-release) explains how to reproduce all three GitHub APKs locally.

## Store listings

The project uses the [Triple-T directory format](https://f-droid.org/docs/All_About_Descriptions_Graphics_and_Screenshots/#triple-t-structure) for separate phone, watch and TV listings. The directories under each module or flavor are read directly by fdroidserver. There is no Play publishing plugin or Google account requirement.

- `play/listings/<locale>/` contains the title and short and full descriptions.
- `play/release-notes/<locale>/default.txt` describes the current release.
- `play/listings/<locale>/graphics/` contains the icon and device-specific screenshots. English is the fallback language. The codes and QR images in the screenshots have expired.

Run `python3 tools/check_fdroid.py` from the project root. It checks all three sets of 20 languages, PNG headers, screen types, release versions and asset URLs in the draft recipes. Review the translations with native speakers and update the release notes before the next release.

## Testing with fdroidserver

Use a separate, disposable checkout of [fdroiddata](https://gitlab.com/fdroid/fdroiddata). Its current configuration supplies the store categories. Follow the [packaging guide](https://f-droid.org/docs/Submitting_to_F-Droid_Quick_Start_Guide/) for the build environment. Install apksigcopier, Android Build Tools 35.0.0, SDK 36, a JDK 21 and Gradle 8.14.3 or F-Droid's Gradle launcher. The phone recipe installs the Debian package on a dedicated builder. For local tests, ensure `apksigcopier` and `apksigner` are already on PATH. The recipes use real release URLs and need a published tag and APKs.

From the NexoDroid checkout, set `FDROIDDATA` to that separate checkout and run the following. Copy only new recipes. Do not overwrite another maintainer's work.

```sh
python3 tools/check_fdroid.py
cp -n fdroid/metadata/org.fweardroid.*.yml "$FDROIDDATA/metadata/"
cd "$FDROIDDATA"
for app in org.fweardroid.phone org.fweardroid.wear org.fweardroid.tv; do
    fdroid lint -f "$app" || exit 1
    fdroid scanner --exit-code "$app" || exit 1
    fdroid checkupdates "$app" || exit 1
    fdroid build --test --stop --scan-binary "$app:4" || exit 1
done
```

These checks use the public source, scan the packages and compare the rebuilds with the GitHub APKs. Passing local checks does not guarantee a successful F-Droid server build. Check the build logs on the target infrastructure as well.

## Before opening a merge request

1. Confirm that the release tag points to the reviewed commit. Prefer the full commit hash for the submission. Check the three identities against the latest F-Droid index and confirm that automatic update detection finds the version in the root build file.
2. Review dependencies, licenses, screen compatibility and the [privacy disclosure](../PRIVACY.md). Explain the ADB setup, package visibility and local-network access. The app allows manual APKs and additional repositories. Users choose each installation and confirm it on the target. Custom repositories are independent of F-Droid's review.
3. Include the scan results and reproducibility logs. Check how maintainers want the separate receiver entries grouped. Leave `Binaries` and the signing-key pin in place to preserve updates across channels.
4. Submit the proposed metadata through fdroiddata when ready. Keep the upstream store listings here. Track reviewer feedback and only advertise F-Droid downloads once listings are live.
