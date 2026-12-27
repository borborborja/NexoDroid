<p align="center">
  <img src="docs/images/icon.svg" width="86" alt="NexoDroid phone and TV download icon">
</p>
<h1 align="center">NexoDroid</h1>
<p align="center">
  <strong>F-Droid for your watch and TV, managed from your phone.</strong><br>
  Browse, install and update apps from an Android phone or directly on Wear OS and Android TV.
</p>
<p align="center">
  <a href="docs/es.md">Español</a> · <a href="docs/ca.md">Català</a> · <a href="docs/setup.md">Setup guide</a> · <a href="docs/build.md">Build</a> · <a href="PRIVACY.md">Privacy</a> · <a href="LICENSE">CC0</a>
</p>

<p align="center">
  <strong><a href="https://github.com/borborborja/NexoDroid/releases/download/v0.1.5/NexoDroid-0.1.5-phone.apk">Download the phone APK · 0.1.5</a></strong> · <a href="https://github.com/borborborja/NexoDroid/releases/latest">All downloads</a> · <a href="docs/build.md#check-a-download">Verify</a><br>
  <a href="https://github.com/borborborja/NexoDroid/actions/workflows/android.yml"><img src="https://github.com/borborborja/NexoDroid/actions/workflows/android.yml/badge.svg?branch=main" alt="Android build status"></a>
</p>

<table>
  <tr>
    <td width="28%" rowspan="2" align="center"><img src="docs/images/phone.png" alt="Phone catalog with a link button and three Wear OS apps" width="100%"></td>
    <td align="center"><img src="docs/images/tv.png" alt="Android TV catalog with remote navigation, CastBay and a grid of TV apps" width="100%"></td>
  </tr>
  <tr>
    <td align="center">
      <img src="docs/images/watch.png" alt="Watch home with GlucoWatch and Immich Wear installed" width="29%">
      &nbsp;
      <img src="docs/images/review.png" alt="Reviewing the incoming Immich Wear APK on a small watch" width="29%">
      &nbsp;
      <img src="docs/images/watch-ja.png" alt="Linked phones page in Japanese on a round display" width="29%">
    </td>
  </tr>
</table>

**0.1.5 · Choose the right APK.** Start with [the Android phone APK](https://github.com/borborborja/NexoDroid/releases/download/v0.1.5/NexoDroid-0.1.5-phone.apk). It contains the signed watch and TV apps. A build from source also includes both companions. The three apps run without an account, analytics SDK, relay server or cloud pairing service.

Already using F-WearDroid or an earlier NexoDroid release? Install the new phone APK over it, open **Devices** and use **Update NexoDroid** for each connected watch and TV. [Keep your existing links and repositories](docs/setup.md#upgrading-from-f-weardroid).

The screenshots above are from Android emulators running the apps. The project still needs feedback from physical watches and TVs. [Tested configurations and limits](docs/testing.md).

## Get started

1. **Install the phone APK** on an Android 8.0 or newer phone. Use the [release files](https://github.com/borborborja/NexoDroid/releases/latest) and [verify the package](docs/build.md#check-a-download), or [build a debug APK](docs/build.md#build-from-source).
2. **Link your first device.** Put both devices on a trusted local network. In the phone app choose **Link a device**, select **Wear OS** or **Android TV** and follow the wireless debugging steps. The pairing and connection ports are different. The wizard installs the matching app and links this phone automatically. **Turn off ADB and wireless debugging afterwards.**
3. **Explore and install.** Choose the device at the top of the phone screen. Search the catalog, review the app and send it. On the watch or TV, review the request and confirm with Android. You can also search, install and update directly on the watch or TV.
4. **Add another phone.** Open **Linked phones → Add a phone** on the receiver. On the new phone, choose **Link a device → Scan QR code**. Compare the six digits on both screens. Approve on the watch or TV only if they match.

Already installed the separate watch or TV APK? Use step 4, including for the first phone. The [illustrated setup guide](docs/setup.md) covers QR images, manual codes, manufacturer differences and reconnection.

**Adding a repository?** Choose the device and open **Repos**. [Alternative repositories](docs/setup.md#alternative-repositories) are off by default. Review a source and its fingerprint before choosing **Enable**. To add your own source, paste the full F-Droid link, including the fingerprint. After saving, use **Explore** on its card. [How to verify and browse a repository](docs/setup.md#add-a-custom-repository).

**Installed the phone version on a watch?** In [NexoDroid 0.1.5](https://github.com/borborborja/NexoDroid/releases/tag/v0.1.5), **My apps** can switch to a Wear OS build even when the version numbers match. [Check the APK and fix a wrong installation](docs/setup.md#choosing-the-right-apk).

## One phone, several devices. One TV, several phones.

<table>
  <tr>
    <td width="33%"><img src="docs/images/devices.png" alt="One phone managing My Watch and Living room TV"></td>
    <td width="33%"><img src="docs/images/repos-tv.png" alt="F-Droid and IzzyOnDroid enabled on the TV"></td>
    <td width="33%"><img src="docs/images/repos-watch.png" alt="The watch only has F-Droid enabled"></td>
  </tr>
</table>

- Each watch or TV owns its repository list and access list. Adding a TV repository leaves the watch untouched. All linked phones see the change on their next sync. A stale edit triggers a conflict instead of overwriting another person's work.
- Add an HTTPS F-Droid v2 repository by URL or QR code. Verify the fingerprint through the publisher, enable or disable the source, change its priority or remove it. When a suitable signed update is available, the store downloads just the catalog changes.
- **My apps** compares installed package names, signing certificates and version codes with compatible stable releases. Refresh to check again. A smaller starter catalog keeps the first run usable on a watch. Choose **Check the full catalog** for other installed apps.
- **Send an APK** uses the phone's file picker. You can also choose **Share → NexoDroid** in an Android file manager. Both routes accept a single signed Android APK up to 512 MiB. Check the target, signer, digest and requested permissions. Split APK sets, XAPK and app bundles are unsupported.
- The link persists when you close the app. Open NexoDroid on the receiver when managing it, or enable **Stay connected** for a foreground service. The service consumes more battery and stops after a reboot. Revoke a single phone from the receiver at any time.

## Are there Wear OS apps on F-Droid?

Yes. The [starter index](shared/src/main/assets/official.jsonl) is derived from the signed official repository of **26 December 2026**. It contains three stable packages declaring the watch feature. All three installed in the Wear OS 6 emulator. Availability changes over time.

| App | What it does |
| --- | --- |
| [Immich Wear](https://f-droid.org/packages/fi.nikosavola.immichwear/) | Browse photos on an Immich server |
| [ClockifyWearOS](https://f-droid.org/packages/fi.nikosavola.clockifywear.fdroid/) | Control Clockify timers from the wrist |
| [GlucoWatch](https://f-droid.org/packages/io.github.antonkulaga.glucowatch/) | Display readings from Dexcom or Nightscout |

The store prioritizes packages declaring watch, television or Leanback features. Apps with matching screenshots or a TV banner appear separately because they may need another build. **All apps** includes phone apps after basic hardware and Android version checks. Touch controls, a missing launcher or dependencies can still make an app unusable. A catalog match is no guarantee of usability.

## Requirements

| Component | Minimum | Notes |
| --- | --- | --- |
| Phone | Android 8.0, API 26 | Camera optional. QR images and manual pairing are available. |
| Watch | Android API 28 | Wear OS with a working Android package installer. |
| TV | Android 8.0, API 26 | Android TV or Google TV with Leanback and a remote. |
| Local link | Private IPv4 network | Wi-Fi, or a TV on Ethernet on the same LAN. No router port forwarding. |

The guided first install needs wireless debugging or legacy ADB over the network. The minimum Android versions above do not guarantee that the manufacturer exposes those settings. ADB has extensive privileges. Use your own devices and a trusted network. Regular management uses a separate, mutually authenticated TLS connection. [Security model](SECURITY.md) · [Android wireless debugging](https://developer.android.com/tools/adb) · [Wear OS Wi-Fi debugging](https://developer.android.com/training/wearables/get-started/debug-wifi).

## Languages

English · Español · Català · Euskara · Galego · Português · Français · Italiano · Deutsch · Nederlands · Polski · Українська · Русский · Türkçe · 简体中文 · 日本語 · 한국어 · العربية · हिन्दी · Bahasa Indonesia

Change the phone language under **Settings**. The watch and TV follow their system language. App metadata comes from each repository and can fall back to another language. Native-speaker reviews of the interface are welcome.

## Development

Kotlin, Jetpack Compose, Android PackageInstaller and a shared JVM core. The watch uses a circular, scrollable interface and the TV supports directional-pad focus. The design takes inspiration from [Droid-ify](https://github.com/Droid-ify/client).

```sh
python3 tools/check_translations.py
python3 tools/check_fdroid.py
./gradlew :core:test :phone:assembleDebug
tools/verify_apks.sh debug
```

See the [build guide](docs/build.md), [architecture](docs/architecture.md), [test report](docs/testing.md) and [contribution guide](CONTRIBUTING.md). The [changelog](CHANGELOG.md) tracks releases.

## Distribution

GitHub Actions rebuilds all three release APKs from source and verifies their signatures and exact checksums. The private key stays with the maintainer. See [how to reproduce a release](docs/build.md#reproduce-a-published-release).

Download the signed APKs from [GitHub Releases](https://github.com/borborborja/NexoDroid/releases) or add [Borja · Apps](https://fdroid.link/#https://borborborja.github.io/fdroid/repo?fingerprint=d4d0019541d8043e98534a6ce28688bc205c8585eeda401dca66aa3de4134d5d) to your F-Droid client. This independent repository lists the phone, Wear OS and Android TV apps separately. The [draft F-Droid build recipes](docs/fdroid.md) and localized store listings are available for review. The apps have not yet been submitted to the official repository.

## Public domain and attribution

The original work is dedicated to the public domain under [CC0 1.0](LICENSE) to the extent allowed by law. You may reuse and adapt it. Third-party software, repository content, screenshots of upstream apps and trademarks retain their respective terms. See [third-party notices and source availability](THIRD_PARTY_NOTICES.md).

NexoDroid is an independent project. It is not affiliated with F-Droid, Google or Droid-ify.
