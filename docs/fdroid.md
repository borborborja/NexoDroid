# Preparing NexoDroid for F-Droid

[Home](../README.md) · [Build guide](build.md) · [Privacy](../PRIVACY.md) · [Security](../SECURITY.md)

NexoDroid is an independent F-Droid client. The same signed APKs are available on [GitHub Releases](https://github.com/borborborja/NexoDroid/releases) and in [Borja · Apps](https://fdroid.link/#https://borborborja.github.io/fdroid/repo?fingerprint=d4d0019541d8043e98534a6ce28688bc205c8585eeda401dca66aa3de4134d5d), an independent repository. The files in this repository are draft packaging materials. They have not been submitted to or approved by the F-Droid project.

## What to submit

| Package | Build recipe | Store listing |
| --- | --- | --- |
| Android phone | [org.fweardroid.phone](../fdroid/metadata/org.fweardroid.phone.yml) | [phone](../phone/src/main/play) |
| Wear OS | [org.fweardroid.wear](../fdroid/metadata/org.fweardroid.wear.yml) | [watch](../receiver/src/wear/play) |
| Android TV | [org.fweardroid.tv](../fdroid/metadata/org.fweardroid.tv.yml) | [TV](../receiver/src/tv/play) |

The phone is the main entry point. The watch and TV apps are useful standalone stores, including on devices where wireless debugging is unavailable. Their original Android IDs preserve upgrades. Each recipe pins the developer's signing certificate and uses `Binaries` for [reproducible verification](https://f-droid.org/docs/Reproducible_Builds/).

Read the current [inclusion policy](https://f-droid.org/docs/Inclusion_Policy/) before requesting inclusion. In particular, F-Droid normally expects six months of active public development. It lists exceptions, including demonstrated use or a maintainer who already maintains apps there. Collect feedback on physical devices, document fixes and review the policy again before submission. The first public repository was created on 27 December 2026.

## What users approve

The [optional publishers](setup.md#alternative-repositories) are disabled by default. Each device requires an explicit choice to enable a source. Reviewing the bundled URL and expected fingerprint works offline. An upgrade preserves the user's existing choices.

The official F-Droid repository is enabled by default. NexoDroid checks the index signing key to identify the publisher. A custom name such as “F-Droid” cannot grant a third-party repository that status. The phone, watch and TV warn about external APKs when adding such a source and before downloading from it. The user must request each download. A receiver asks for approval again before passing an APK to Android.

Local files and transfers that the receiver cannot match against its own official catalog also display that warning. This includes a bundled receiver update sent over the paired connection. The phone separately identifies this as a companion update. There is no background APK updater.

<table>
  <tr>
    <td width="27%" rowspan="2"><img src="images/repo-consent.png" width="100%" alt="Phone asking the user to verify an external repository fingerprint before adding it"></td>
    <td width="27%" rowspan="2"><img src="images/send-consent.png" width="100%" alt="Local APK review on the phone with the package name, certificate, permissions, Send and Cancel"></td>
    <td width="46%" align="center"><img src="images/watch-consent.png" width="57%" alt="A round watch shows the external source warning and offers Install and Decline"></td>
  </tr>
  <tr>
    <td><img src="images/tv-consent.png" width="100%" alt="Android TV asks for approval before opening the system installer"></td>
  </tr>
</table>

These are emulator screenshots from build 4. The repository shown is an example of a user-added source. The two example APKs were selected from local storage.

## How a phone build includes two signed apps

The source contains no prebuilt APKs. During an unsigned release build Gradle compiles the watch and TV variants first. The [companion asset task](../phone/build.gradle.kts) runs [a small verification script](../tools/signatures.py) with their public signing metadata. It calls [apksigcopier](https://packages.debian.org/trixie/apksigcopier) and Android's `apksigner`. Both files must have the recorded SHA-256 digest and expected signer before Gradle bundles them. The outer phone APK remains unsigned for F-Droid's independent verification. Each standalone receiver build produces its own unsigned APK.

A private key is never needed on the build server. No companion is downloaded as a build input. The public signing blocks in [the release manifest](../signatures/v0.1.5.json) are bound to these exact builds. The [release procedure](build.md#reproduce-a-published-release) explains how to reproduce all three GitHub APKs locally.

## Store listings

The project uses the [Triple-T directory format](https://f-droid.org/docs/All_About_Descriptions_Graphics_and_Screenshots/#triple-t-structure) for separate phone, watch and TV listings. The directories under each module or flavor are read directly by fdroidserver. There is no Play publishing plugin or Google account requirement.

- `play/listings/<locale>/` contains the title and short and full descriptions.
- `play/release-notes/<locale>/default.txt` describes the current release.
- `play/listings/<locale>/graphics/` contains the icon and device-specific screenshots. English is the fallback language. The codes and QR images in the screenshots have expired.

Run `python3 tools/check_fdroid.py` from the project root. It checks all three sets of 20 languages, PNG headers, screen types, release versions and asset URLs in the draft recipes. Review the translations with native speakers and update the release notes before the next release.

### Test a full import

Put all three APKs from the same signed build in one directory. Use the filenames from `tools/release.sh` and the matching source checkout. Published builds are available on [GitHub Releases](https://github.com/borborborja/NexoDroid/releases). Use a Python environment with fdroidserver installed and the corresponding `fdroid` command on PATH. Set `ANDROID_HOME` to an SDK with Build Tools 35.0.0. If the files are in `dist/`, run the following.

```sh
python3 tools/test_fdroid_store.py dist
```

The [import test](../tools/test_fdroid_store.py) checks the APK hashes, creates an isolated catalog with `fdroid update --nosign` and reads the resulting v2 index. It checks the package IDs, license, signer, version, localized text, release notes, icons and screenshot counts for each screen. It only uses public information, deletes the temporary catalog and does not publish anything.

## Testing with fdroidserver

Use a separate, disposable checkout of [fdroiddata](https://gitlab.com/fdroid/fdroiddata). Its current configuration supplies the store categories. Follow the [packaging guide](https://f-droid.org/docs/Submitting_to_F-Droid_Quick_Start_Guide/) for the build environment. Install apksigcopier, Android Build Tools 35.0.0, SDK 36, a JDK 21 and Gradle 8.14.3 or F-Droid's Gradle launcher. The phone recipe installs the Debian package on a dedicated builder. For local tests, ensure `apksigcopier` and `apksigner` are already on PATH. The recipes use real release URLs and need a published tag and APKs.

From the NexoDroid checkout, set `FDROIDDATA` to that separate checkout and run the following. Copy only new recipes. Do not overwrite another maintainer's work. The three new YAML files are uncommitted in this disposable checkout, so the version check uses `--allow-dirty`. None of these commands submit a request.

```sh
python3 tools/check_fdroid.py
cp -n fdroid/metadata/org.fweardroid.*.yml "$FDROIDDATA/metadata/"
cd "$FDROIDDATA"
for app in org.fweardroid.phone org.fweardroid.wear org.fweardroid.tv; do
    fdroid lint -f "$app" || exit 1
    fdroid scanner --exit-code "$app" || exit 1
    fdroid checkupdates --allow-dirty "$app" || exit 1
    fdroid build --test --stop --scan-binary --no-tarball "$app:7" || exit 1
done
```

These checks use the public source, scan the packages and compare the rebuilds with the GitHub APKs. Passing local checks does not guarantee a successful F-Droid server build. Check the build logs on the target infrastructure as well.

## Local results for v0.1.2

On 27 December 2026 we tested [the release commit](https://github.com/borborborja/NexoDroid/commit/d3d46703b471e56d0191ff7666733fad2a6c047b) with fdroidserver 2.4.6, JDK 21, Android SDK 36, Build Tools 35.0.0, Gradle 8.14.3 and apksigcopier 1.1.1. The Gradle build cache was disabled. The desktop test used a preinstalled apksigcopier because fdroidserver skips the recipe's `sudo` step locally.

| Check | Result for phone, watch and TV |
| --- | --- |
| Metadata lint and source scanner | Passed for all three recipes. |
| Update detection | The public tag resolved to 0.1.2, Android version code 4, for each app. |
| Local build and binary scanner | All three built from the tag and passed the binary scan. |
| Reproducible comparison | fdroidserver fetched each [published APK](https://github.com/borborborja/NexoDroid/releases/tag/v0.1.2), verified its signer against the recipe and matched it to the independent rebuild. |
| Store import | Three distinct listings, 20 languages each, 28 screenshots and three icons. |

See also the [publishing workflow run](https://github.com/borborborja/NexoDroid/actions/runs/52137060528), [file checksums](https://github.com/borborborja/NexoDroid/releases/download/v0.1.2/SHA256SUMS) and [device tests](testing.md). The [official inclusion process](https://f-droid.org/docs/Inclusion_Policy/) remains separate.

## Before opening a merge request

1. Confirm that the release tag points to the reviewed commit. Prefer the full commit hash for the submission. Check the three identities against the latest F-Droid index and confirm that automatic update detection finds the version in the root build file.
2. Review dependencies, licenses, screen compatibility and the [privacy disclosure](../PRIVACY.md). Explain the ADB setup, package visibility and local-network access. The app allows manual APKs and additional repositories. Users choose each installation and confirm it on the target. Custom repositories are independent of F-Droid's review.
3. Include the scan results and reproducibility logs. Check how maintainers want the separate receiver entries grouped. Leave `Binaries` and the signing-key pin in place to preserve updates across channels.
4. Submit the proposed metadata through fdroiddata when ready. Keep the upstream store listings here. Track reviewer feedback and only advertise F-Droid downloads once listings are live.
