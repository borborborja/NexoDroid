# Testing NexoDroid

[Home](../README.md) · [Build guide](build.md) · [Setup](setup.md) · [Report a problem](../CONTRIBUTING.md)

This is an emulator-tested preview. We used local Android SDK virtual devices, real Android package installers and repository data. The screenshots in this repository were captured from the running applications. The hardware, camera lens and power behavior of a retail device remain unverified.

## Choosing the right APK · 0.1.5

We tested signed APKs with an Android 14 phone, a 454 × 454 Wear OS 6 watch and an Android TV API 36 emulator. We used local port forwarding to connect the emulator networks. The phone retained its two links when updated from 0.1.4. Both receivers accepted the bundled update from the phone and retained their original installation times.

| Test | Result |
| --- | --- |
| Reproduce the mistake | With 0.1.4, we sent the Haul 1.14.1 phone APK to the watch as a local file. Its setup screen was clipped. After enabling the current Borja · Apps index, the phone offered Haul 1.15.0. Updating opened the Wear OS activity and kept the Android installation time. |
| Same package, signer and code | The two Haul 1.15.0 APKs share code 11500. Version 0.1.4 reported no updates with the phone build installed. The updated phone offered manual reinstallation for the older receiver. After updating the watch, both devices detected the wrong variant. |
| File picker and local watch store | Selecting the same Haul phone APK offered the separate 2.2 MB watch download. After a second review, Android installed the exact published watch APK. Repeating the change directly on the watch also matched its SHA-256 digest. The repair disappeared after each installation. Sending the generic file over the watch edition was blocked. |
| Same name, different codes | Rumb 1.91.0 switched from the phone APK (176) to the watch APK (1000176). The installed digest matched the repository and Android kept the original installation time. |
| Other standard APKs | The phone required an explicit choice before sending an APK without a known device edition. On the watch the prominent action was to decline. The TV remote initially focused **Decline**. We declined both requests and checked that neither package was installed. |

These are package installation tests. We did not pair the Wear OS emulator to a Google account or test Haul list synchronization with a physical phone. Preserving an Android installation does not establish that the two editions use the same internal data format.

## Optional repositories · 0.1.4

We tested the signed phone APK on Android 14 and updated Wear OS 6 and Android TV API 36 from 0.1.3 through **Devices → Update NexoDroid**. The emulator networks used local port forwarding. The original installation times, phone links and repository lists survived. The three installed APKs matched the signed release files.

| Test | Result |
| --- | --- |
| Fresh configuration | Only F-Droid was active. The watch offered six inactive sources and the TV offered five. Hale appeared only for the watch. |
| Existing custom repository | A phone on 0.1.3 saved a URL with an embedded fingerprint under the name `bor`. Upgrading to 0.1.4 preserved it without a second Borja · Apps entry. A disabled KDE source with a custom name on the TV stayed disabled. |
| Two phones and one TV | Activating IzzyOnDroid from the second phone changed only the TV. Disabling it preserved its position. Removing it restored the inactive option. |
| Local controls | Both receivers could review and enable Borja · Apps themselves. The paired phones saw that choice on sync. The phone showed 12 eligible results on the test devices. We did not test each third-party app. |
| Shared package name | With F-Droid first, opening Hale directly showed the Wear OS build of OpenWatch. Its details identified version 0.12.1. General browsing retained the configured order. |

The 25 core tests include legacy defaults, disabled sources, duplicate addresses and per-source browsing. Eight Android platform tests include a forced full refresh with all sources disabled. The separate [live publisher check](build.md#verify-optional-repositories) verified and read the six signed v2 indexes. Catalog contents can change.

## Custom repositories · 0.1.3

We reproduced a disabled **Trust and add** button on 0.1.2 by closing the receiver after opening the repository form. The phone could verify the remote index independently, but the next failed device check disabled confirmation without an explanation.

We tested the fix on two Android 14 phone emulators, a round Wear OS 6 emulator and Android TV on API 36. We forwarded local connections between the isolated emulator networks. The primary phone and receivers used signed release APKs. The second phone used a debug build.

| Test | Result |
| --- | --- |
| Upgrade in place | The primary phone kept both links. It delivered the new Wear OS and TV APKs through **Update NexoDroid**. After local confirmation, Android kept the original install times. Both receivers reconnected and retained their separate lists. |
| Paste a signed HTTPS link or supply the fingerprint separately | The correct fingerprint matched a 12-package F-Droid v2 index. A one-digit change to the expected fingerprint prevented confirmation. |
| Disconnect before saving | The editor retained the verified source while offline. After reopening the watch app, **Try again** restored the connection. Only **Trust and add** saved the source. |
| Two phones sharing one TV | One phone disabled a source while the other reviewed a new one. Adding the new source preserved the disabled setting. Both phones showed the new list. The watch kept its own settings. |
| Explore a source without watch or TV declarations | The phone showed all 12 entries for the emulated watch and TV, marked as having unconfirmed compatibility. Both receivers could open the repository directly. We did not test the operation of all 12 third-party apps. |

The [illustrated walkthrough](setup.md#4-updates-and-repositories) uses a separate public example. The signed index there advertised 1,406 packages and the emulated TV had 1,298 results after filtering. Counts change as publishers update their indexes.

## First public release · 0.1.2

We paired an Android 14 phone with a 454 × 454 Wear OS 6 watch and an Android TV on API 36, all running 0.1.1. We upgraded the phone to 0.1.2, then used **Devices → Update NexoDroid** for each receiver. Both receivers displayed the package details and Android's update prompt. We approved the TV update with the D-pad and the watch update on the round screen.

After reopening the receivers, the phone synced with both without a new pairing and the update buttons disappeared. Android reported the original installation times and each receiver as its own installer. All three installed APKs matched the [initial GitHub Actions test build](https://github.com/borborborja/NexoDroid/actions/runs/52133762595) (version code 3) byte for byte. The watch used shared virtual Wi-Fi. The TV used a forwarded loopback connection because its emulator Ethernet was isolated.

We then upgraded all three installations to **version code 4** using the same workflow. The links and original installation times persisted. Android reported each receiver as its own installer. The phone synchronized with both receivers again. We tested the [new source warnings](fdroid.md#what-users-approve) on all three devices.

| Test on build 4 | Result |
| --- | --- |
| Send Immich Wear 0.1.6 from Downloads | The phone and watch displayed the external source warning. The watch preserved the warning and pending review across a process restart. Declining on the watch left the app uninstalled. |
| Send the identical APK through the verified F-Droid catalog | Both apps identified the publisher as F-Droid. Android installed the app on the watch after confirmation. |
| Send CastBay 1.15.0 from Downloads | The phone and TV showed the warning. The D-pad could confirm installation. The phone received the result and listed the installed app. |
| Add IzzyOnDroid to the TV from the phone | After checking the publisher fingerprint and granting trust, the TV synced the extra repository. The watch still listed only F-Droid. |

[GitHub Actions](https://github.com/borborborja/NexoDroid/actions/runs/52137060528) built and published [v0.1.2](https://github.com/borborborja/NexoDroid/releases/tag/v0.1.2). We downloaded all six assets without an account. Each APK matched the installed copy, the local signed build and an independent rebuild from a fresh checkout of the public tag. The two standalone receiver APKs also matched the files inside the phone APK. The application source archive contained all 436 files from the tagged checkout.

The following upgrade and feature tests describe earlier builds. The [release verification procedure](build.md#reproduce-a-published-release) and [F-Droid checks](fdroid.md#testing-with-fdroidserver) can be repeated independently.

## Upgrading from 0.1.0 to 0.1.1

Two Android 14 phones shared one Android TV. The first phone also managed a Wear OS 6 watch. With 0.1.0 installed, the TV had F-Droid and IzzyOnDroid, while the watch had only F-Droid. We installed the signed 0.1.1 phone APK over 0.1.0, used **Devices → Update NexoDroid** for each receiver and confirmed both updates in Android. The receivers installed their own updates through the existing app connection.

The TV still listed both phones. The second phone synchronized while still on 0.1.0 and then upgraded separately. All four installations kept their original Android installation timestamps. Device aliases and the two different repository lists persisted. We also tested a fresh wireless ADB install and automatic first link on a 384 × 384 Wear OS 6 emulator. The phone still connected with wireless debugging disabled.

We repeated the upgrade with an Android 8 phone and a 384 × 384 Wear OS 6 watch using forwarded loopback between the emulators. The phone kept its Spanish interface, dark theme and watch alias. It read the newer Wear APK, displayed the NexoDroid label, sent the update and showed the completion receipt after the watch reopened. Both installation timestamps stayed unchanged. See the [Spanish walkthrough](es.md#actualizar-desde-f-weardroid).

## Device matrix for 0.1.0 and 0.1.1

| Virtual device | Display | Observed behavior |
| --- | --- | --- |
| Android 14 phone, API 34, two instances | 1080 × 2400 | Initial ADB install of both receivers, QR camera and image workflows, simultaneous management, language changes, search and APK transfer. |
| Android 8 phone, API 26 | 1080 × 1920 | Initial catalog, manual pairing, system file picker, Share from Downloads, APK requiring API 33 sent to API 36, repository QR image and synchronization with the other phone. |
| Wear OS 6, API 36 | 454 × 454 round | Wireless debugging, automatic first link, independent catalog, permission flow, system installation, manual APK update, two linked phones. |
| Wear OS 5, API 34 | 384 × 384 round | Manual and QR links, Arabic layout, approval, rejection, repository management, interrupted review recovery and full catalog search. |
| Wear OS, API 28 | 384 × 384 round | Install and launch of the receiver and catalog UI. Some current watch apps require a newer API. |
| Android TV, API 36 | 1920 × 1080 | ADB install, D-pad navigation, QR approval, two phones, custom repositories, background listener, revocation and system installation. |
| Android TV, API 26 | 1920 × 1080 | Legacy ADB installation from a phone, automatic first link, independent sync, local catalog, app images and remote focus. |

The modern virtual devices used the emulator's shared Wi-Fi network. The virtual TV needed a test-only request for its secondary Wi-Fi transport because its default Ethernet address was isolated. The Android 8 phone used a forwarded loopback route to the receiver because its emulator network was separate. This verified the application protocol on API 26. It did not test LAN discovery on that older OS. The legacy TV test also used loopback port forwarding to reach the emulator’s ADB service. The phone registered itself with the TV and synchronized over the separate app link after the ADB route was removed. The camera test fed the receiver's actual invitation to a virtual camera. File selection was tested separately with camera permission denied.

## Findings from the official repository

The signed full index used for the starter contained 5,184 package entries and was 80,177,794 bytes. The stable APK parser produced 5,183 records. Broad preview matching found **30** watch candidates and **104** TV candidates, including apps with screenshots or a banner. Only **3** and **9** respectively declared the relevant platform features. Counts on a real device can be lower after compatibility filtering. The same app may have metadata for both screens.

| App | Observed installation |
| --- | --- |
| [Immich Wear](https://f-droid.org/packages/fi.nikosavola.immichwear/) 0.1.6 | Downloaded and installed directly from the Wear OS catalog. |
| [ClockifyWearOS](https://f-droid.org/packages/fi.nikosavola.clockifywear.fdroid/) 0.1.4 | Selected on a phone, transferred and approved on the watch. |
| [GlucoWatch](https://f-droid.org/packages/io.github.antonkulaga.glucowatch/) 0.1.42 → 0.1.44 | Sent the earlier APK from a phone, then updated it through the phone catalog. Repeated the upgrade directly on the watch with the phone app in the background. Android reported the new version and NexoDroid as installer. |
| [CastBay](https://f-droid.org/packages/com.weenas.castbay/) 1.15.0 | Installed on Android TV using the remote and Android's confirmation UI. |

These observations cover installation and version detection. They do not evaluate the apps' functionality, online services or suitability for any particular purpose.

The 384-pixel watch downloaded, processed and searched the full index. Its compact catalog occupied about 4.8 MB, with an additional 28.3 MB of evictable baseline data for incremental updates. In an offline JVM check, an authenticated 2,941,738-byte official diff was reapplied to the current data with a synthetic baseline timestamp. All 5,183 application records stayed byte-identical. This tests idempotence. Separate signed test repositories exercise actual transitions between versions, removal and cache loss.

## Repeatable checks

From the checkout with a configured Android SDK, run the following.

```sh
python3 tools/check_translations.py
python3 tools/check_fdroid.py
python3 tools/check_docs.py
./gradlew :core:test :phone:assembleDebug :phone:assembleDebugAndroidTest
./gradlew :phone:lintDebug :shared:lintDebug :receiver:lintWearDebug :receiver:lintTvDebug
tools/verify_apks.sh debug
```

- The 17 [JVM tests](../core/src/test/kotlin/org/fweardroid/core) cover local TLS with two phones, invitations and expiry, matching PINs, denial and disconnect during approval, conflicting edits, transfers, revocation and persistence. Catalog tests use signed local fixtures over HTTPS to check signer continuity, metadata, device requirements, stable releases, search, digests, updates and rollback. A repository with the name “F-Droid” and an unrelated signing key must be treated as an external source.
- The translation checker requires the same keys and formatting parameters in every language. Phone and small-watch home screens were exercised in all 20 languages. This does not substitute for complete linguistic or accessibility review.
- Android lint completed without errors. Warnings include dependency version suggestions, optional API attributes, Kotlin conveniences, locale qualifiers and the ADB library's trust manager. Read the [security notes](../SECURITY.md) before using ADB.
- A clean export of the source built with the Gradle build cache disabled and no distribution key. The local AAR substitution was also tested with the upstream artifact.
- On a signed build, run `tools/verify_apks.sh release` as well. A successful verification checks both embedded APKs, the shared signer, application IDs, labels, matching versions, ZIP and 64-bit ELF alignment and packaged assets. A physical 16 KiB-page device was not available.

### Android instrumentation

Use a disposable phone emulator containing the matching debug build. Replace `PHONE_SERIAL` with its exact ADB serial. The [platform tests](../phone/src/androidTest/kotlin/org/fweardroid/phone/PlatformTest.kt) work offline.

```sh
adb -s PHONE_SERIAL install -r phone/build/outputs/apk/debug/phone-debug.apk
adb -s PHONE_SERIAL install -r phone/build/outputs/apk/androidTest/debug/phone-debug-androidTest.apk
adb -s PHONE_SERIAL shell am instrument -w \
  -e class org.fweardroid.phone.PlatformTest \
  org.fweardroid.phone.test/androidx.test.runner.AndroidJUnitRunner
```

The tests inspect the real embedded APKs through Android, check package identities and incompatible targets, compare signer and version, read the bundled catalog, check translated strings and access the device key. They also load a 0.1.0 device record and check when a bundled update is offered. Five offline checks and one live F-Droid signature check passed on both API 26 and 34 for 0.1.1. To repeat the live check, run the following separately.

```sh
adb -s PHONE_SERIAL shell am instrument -w \
  -e class 'org.fweardroid.phone.BootstrapTest#readFDroidEntry' -e verifyIndex yes \
  org.fweardroid.phone.test/androidx.test.runner.AndroidJUnitRunner
```

[BootstrapTest](../phone/src/androidTest/kotlin/org/fweardroid/phone/BootstrapTest.kt) also has an opt-in install-and-link test. It changes the selected receiver and claims the initial phone identity. Only use fresh, disposable emulators on a trusted network. Specify `testTarget` as the connection IP and port, `pairPort` as the pairing port, `code` as the fresh Android pairing code and `platform` as `WEAR` or `TV`. Keep codes out of shell history and reports. The normal user-facing wizard was tested independently with the minified release APKs.

### Check the signed catalog locally

Follow [the starter catalog instructions](build.md#rebuild-the-starter-catalog). With the signed inputs available in `.local/catalog/`, place a matching publisher diff of up to 6 MiB in that directory as `diff.json`. Run `./gradlew :core:checkDiff`. The test verifies the official entry signature and the two referenced digests. It creates a temporary baseline, checks every projected record and deletes the temporary data.

## Physical device checklist

- Install on a watch and a TV from the same phone. Verify both links still work after closing the apps and disabling debugging.
- Add a second phone by QR, compare the code on real displays and confirm on the receiver. Try rejecting one request first.
- Add an independently verified [IzzyOnDroid](https://apt.izzysoft.de/fdroid/) repository on one device. Verify both phones reflect the change and the other receiver is unaffected. Revoke one phone and confirm the other can still sync.
- Review an APK, deny installation once, then retry with a known test app. Confirm that the package manager reports the expected version.
- Check routing on Wi-Fi, wired TV and phone-proxied Wear OS, including sleep, network changes, reboot and multicast isolation.
- Record battery use for default behavior and optional **Stay connected** mode. Test the smallest round display, a large system font, TalkBack, a physical crown and a hardware TV remote.
