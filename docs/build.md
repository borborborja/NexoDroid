# Build and verify NexoDroid

[Home](../README.md) · [Setup](setup.md) · [Tests](testing.md) · [Third-party notices](../THIRD_PARTY_NOTICES.md)

## Check a download

Download from [GitHub Releases](https://github.com/borborborja/NexoDroid/releases). The **phone APK** includes both receivers. The standalone **wear** and **tv** APKs are useful for a manual installation or for testing. A release folder also includes the application sources, the LGPL library sources and `SHA256SUMS`.

Download [SHA256SUMS](https://github.com/borborborja/NexoDroid/releases/download/v0.1.4/SHA256SUMS) alongside the files you want to check in an otherwise empty directory. Use [Android SDK Build Tools](https://developer.android.com/tools/apksigner) to verify each APK. On Linux, run these commands with Build Tools on your path. Check for an `OK` line for each downloaded file.

```sh
sha256sum --ignore-missing -c SHA256SUMS
for apk in NexoDroid-*.apk; do
    apksigner verify --verbose --print-certs "$apk"
done
```

All three **0.1.4** distribution APKs have the same signer certificate SHA-256 digest as the 0.1.0 release.

```text
308917e09425ac73ab08152157820373b88ec11d793aa0dc1cf3747fffc5b62b
```

Check the certificate through a channel you trust. A checksum distributed next to a file can detect a damaged download. Anyone replacing both files could change the checksum. The fingerprint above identifies this distribution key. Each F-Droid repository and each installation of the local device link has its own separate identity.

## Build from source

Use a JDK 17 or 21, the Android SDK with platform 36, Build Tools 35.0.0 or later, and Platform Tools. The verification scripts use Bash, Python 3, Git, GNU utilities, `unzip` and `tar`. The app uses Android Gradle Plugin 8.13.2, Kotlin 2.2.21 and the Gradle 8.14.3 wrapper. JDK 21 was used for the test release.

1. Unpack the source archive or clone a checkout and open the project root. With Android Studio, use a supported Gradle JDK and allow SDK setup. On the command line set `JAVA_HOME` and `ANDROID_HOME` to the paths on your machine.
2. Install the SDK components if needed. Read and accept the applicable SDK licenses. The first dependency resolution needs network access to Gradle, Google Maven, Maven Central and JitPack. JitPack is restricted to the ADB library group in [settings.gradle.kts](../settings.gradle.kts).
3. Build the **phone** module. It first assembles the watch and television variants, then copies the two APKs into generated assets. No external keys, connected devices or downloads of the full F-Droid catalog are needed to compile a debug build.

```sh
sdkmanager "platforms;android-36" "build-tools;35.0.0" "platform-tools"
java -version
python3 tools/check_translations.py
python3 tools/check_fdroid.py
python3 tools/check_docs.py
./gradlew :core:test :phone:assembleDebug
tools/verify_apks.sh debug
```

| Application ID | Debug APK |
| --- | --- |
| `org.fweardroid.phone` | `phone/build/outputs/apk/debug/phone-debug.apk` |
| `org.fweardroid.wear` | `receiver/build/outputs/apk/wear/debug/receiver-wear-debug.apk` |
| `org.fweardroid.tv` | `receiver/build/outputs/apk/tv/debug/receiver-tv-debug.apk` |

NexoDroid retains the original Android application IDs so an upgrade can keep installed data and device keys. The local signing directory and `FWD_` environment variables are also unchanged. Changing the ID installs a separate app. A build from another signing key cannot replace the original installation.

For a development phone you control, identify its serial and install the debug APK.

```sh
adb devices
adb -s PHONE_SERIAL install -r phone/build/outputs/apk/debug/phone-debug.apk
```

Open the app and follow [the setup guide](setup.md). Debug and release builds use the same application IDs. Android requires the original signing identity for updates. Switching signing identities normally means uninstalling the previous build, which erases local data and pairings. Use disposable devices for development.

## Reproduce a published release

This checkout also includes the [0.1.5 signature manifest](../signatures/v0.1.5.json). To reproduce this build, run the commands below from the root of your clean checkout, starting at `python3 -m venv`. The output is `dist/NexoDroid-0.1.5-phone.apk` and the matching Wear OS and TV APKs. The clone command selects the published 0.1.4 release.

Use a fresh checkout on Linux. Check out the release tag and build with JDK 21, Android platform 36, Build Tools 35.0.0, Git, Python 3.12 and the SDK tools described above. Keep the virtual environment outside the tracked source tree.

```sh
git clone --branch v0.1.4 --depth 1 https://github.com/borborborja/NexoDroid.git
cd NexoDroid
python3 -m venv .local/repro
. .local/repro/bin/activate
python3 -m pip install --only-binary=:all: --require-hashes -r tools/reproducible-requirements.txt
tools/release.sh --reproduce
(cd dist && sha256sum -c SHA256SUMS)
```

[The release manifest](../signatures/v0.1.4.json) holds only public APK signing blocks, offsets and SHA-256 digests. The build first compiles both receivers from source. [apksigcopier](https://github.com/obfusk/apksigcopier) applies their public signatures and Android verifies them before they enter the phone assets. The phone itself is then built unsigned. The release script applies the phone signature, checks the expected signer and compares each complete APK with its recorded digest. An altered payload cannot pass these checks. This procedure only reproduces an existing signed build. Use a debug build or your own key for modified code.

Release builds omit AGP's encrypted dependency data and the Git revision field. The latter would make the release commit depend on its own hash since it contains the public signatures. The tag and source archive identify the release. The script starts from a clean compiler state to avoid differences from incremental Compose compilation.

The three signed APKs should be byte-identical across builds. Git's gzip implementation can vary between systems, so two source downloads can differ in compressed size even when the tar streams match. Always use the published checksum to verify the published download. To compare a local archive with the public tag independently, run these two commands in the checkout. The digests of the uncompressed streams should match.

```sh
gzip -dc dist/NexoDroid-0.1.4-source.tar.gz | sha256sum
git archive --format=tar --prefix=NexoDroid-0.1.4/ v0.1.4 | sha256sum
```

## Sign a distribution

Keep signing material outside the checkout. Back up the key and its passwords privately before distributing the first build. Future versions need a higher version code and the same signing identity on each screen. See [Android app signing](https://developer.android.com/studio/publish/app-signing).

For a **new distribution only**, create a unique keystore with `keytool`. Use a new directory and a strong password when prompted. Keep any existing distribution key intact.

```sh
umask 077
mkdir -p "$HOME/.config/f-weardroid"
keytool -genkeypair -storetype PKCS12 -keyalg RSA -keysize 4096 -validity 12000 \
  -keystore "$HOME/.config/f-weardroid/my-release.p12" -alias my-release
```

Create `~/.config/f-weardroid/signing.properties` privately. Replace the example values with your own. The keystore path is relative to that properties file. Set `FWD_SIGNING` to an absolute properties file path for an alternative location.

```properties
storeFile=my-release.p12
keyAlias=my-release
storePassword=REPLACE_LOCALLY
keyPassword=REPLACE_LOCALLY
```

```sh
./gradlew --no-build-cache -Pkotlin.incremental=false clean :phone:assembleRelease
tools/verify_apks.sh release
```

The verify script checks each signature, package ID, ZIP alignment and 64-bit ELF segment alignment, ensures all signers match, and compares each embedded receiver byte for byte with the standalone file. See [Android's 16 KiB page guidance](https://developer.android.com/guide/practices/page-sizes). The signed phone output is `phone/build/outputs/apk/release/phone-release.apk`.

## Assemble a local release folder

From a clean Git checkout containing the exact version to distribute, run `tools/release.sh`. The script runs local checks, builds the three APKs and writes APKs, source archives and checksums under `dist/`. It verifies the pinned upstream library revisions. It will download that source into a temporary directory if needed. An existing recursive checkout may be selected with `FWD_SPAKE2_SOURCE`. The script has no publishing step.

Keep the accompanying source archives available with the binaries. The APKs include the notices and licenses. Read [source availability and relinking](../THIRD_PARTY_NOTICES.md#source-and-relinking) for the applicable terms.

## Publishing a new version

The [Android workflow](../.github/workflows/android.yml) checks pull requests and pushes to main using the debug build. A manual run builds downloadable release artifacts without publishing. Only version tag pushes on the upstream repository can run the separate publishing job. This job only downloads the verified artifacts and never builds code with write access.

1. Update both version fields in the root build file, the [store metadata](fdroid.md), changelog, guide links and release notes under `docs/releases/vX.Y.Z.md`. Commit the reviewed sources. Never reuse an already published version.
2. On the trusted signing machine, install the pinned Python dependencies above and run `tools/release.sh` with the original keystore. Run `python3 tools/signatures.py record`. This exports public signatures only and refuses to replace a different recorded build.
3. Commit the new file in `signatures/` and push main. Check both the regular build and a manual **Android** workflow run. Compare its APK hashes against the locally signed files. Keep private keys and passwords out of GitHub.
4. Push a lightweight tag such as `vX.Y.Z` pointing to that tested commit. The workflow verifies the tag, creates a draft with all three APKs, source archives and SHA-256 checksums, then makes it public. Confirm the published assets and signatures.

## Replace the LGPL dependency

Unpack `spake2-android-2.2.1-source.tar.gz` in a separate directory. It includes the native submodule. Use the upstream wrapper, Android platform 35, Build Tools 35.0.0, an Android NDK and CMake compatible with its Gradle plugin. From that source directory run the following.

```sh
./gradlew :android:assembleRelease
export FWD_SPAKE2_AAR="$PWD/android/build/outputs/aar/android-release.aar"
```

Return to the NexoDroid source root and run `./gradlew :phone:assembleDebug` in the same shell. The build substitutes the AAR for the transitive JitPack artifact. You can modify the library and install your self-signed build on a clean device. Include the corresponding modified library source if you distribute modified builds. Unset the variable to restore the upstream dependency.

## Verify optional repositories

The addresses and signing certificate fingerprints in [RepositoryPresets.kt](../core/src/main/kotlin/org/fweardroid/core/RepositoryPresets.kt) are bundled with each app. Check them against the [publisher references](setup.md#alternative-repositories) when reviewing changes. The following optional maintainer check contacts every listed publisher, verifies the signed entry and full index, and reads the catalog for the applicable platforms in a temporary directory. It does not download APKs or change any device settings.

```sh
./gradlew :core:checkAlternatives
```

Normal builds, unit tests and CI skip this live check.

## Rebuild the starter catalog

Run `tools/refresh_catalog.sh --refresh` to download the current official entry JAR and v2 index. The generator verifies the pinned signer, byte count, SHA-256 and timestamp before replacing [official.jsonl](../shared/src/main/assets/official.jsonl). Review changes before committing. The generator excludes third-party descriptions, artwork bytes and APKs. It keeps filenames and digests needed to fetch assets on demand.

Use `tools/refresh_catalog.sh --check` to reproduce the checked-in JSON Lines file from the exact locally cached `.local/catalog/entry.jar` and `.local/catalog/index.json`. The live index can change between downloads. A newer index will naturally generate a different list.

The 0.1.4 starter catalog comes from F-Droid timestamp `1798305018932` and full index SHA-256 `3e3a9cade2fbf1b9d3e99a8137dad5627220bdd4f09918d9bbd321ca7e57e8ff`.
