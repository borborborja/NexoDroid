# Privacy

NexoDroid has no account system, advertising SDK, behavioral analytics, hosted pairing service or crash-reporting backend. Searches and app filtering run on your device.

## What stays on the devices

- **Phone.** The app stores your theme, language, device aliases, chosen receiver, paired certificate fingerprints, last network addresses and the most recent snapshot of each receiver. A snapshot includes device capabilities, installed user app names, package IDs, versions, signing certificate hashes, repositories and the most recent installation result. Since 0.1.5, it also records whether each installed app declares support for that screen.
- **Watch and TV.** The app stores its own repositories, their signing fingerprints, an authorization list with phone names and certificate fingerprints, the last installation result and any APK awaiting review. A pending file can survive a restart so you can finish reviewing it. Accepting a successful installation or declining a review removes the staged file.
- **All devices.** The app stores compact catalogs, compressed package data for incremental updates, verified icons and screenshots locally. Removing a repository stops future refreshes for that device. A cached index or image can remain on disk until app storage is cleared or the cache is evicted. Private link keys are created with Android Keystore. Automatic backup is disabled and the app excludes its stored files and preferences from cloud backup and device transfer.

## What crosses the network

Only the official F-Droid repository starts enabled on a new device. The [alternative repository list](docs/setup.md#alternative-repositories), including each address and expected signing fingerprint, ships inside the app. Viewing it or dismissing a review sends nothing to those publishers. Once someone enables a source, the receiver and its linked phones can contact it when refreshing that device’s catalog. Using **Verify** on a manually entered address requests its signed entry even before you save it.

1. **Repositories and their mirrors** receive HTTPS requests for indexes, icons, screenshots and APKs. They can see the requesting IP address, requested paths and normal network metadata. A request can reveal the app you are viewing. The app does not upload the installed app list or search query to repositories. External source-code links open with an app selected by Android.
2. **Linked phones** can read the receiver's snapshot and change that receiver's repositories. They can send an APK for review. Treat every linked phone as a trusted administrator. The phone's own app inventory is not needed for this.
3. **Local discovery** announces the receiver's service port and a short prefix of its certificate fingerprint using DNS-SD. Nearby devices on the same network may observe that identifier. During assisted setup, the phone also looks for Android's ADB pairing and connection services. Use a trusted network.
4. **Assisted installation** temporarily uses ADB to send the included receiver APK, set up the first link and open the receiver. The app uses a process-local ADB key. Turn off debugging and remove the pairing in Android when done. The everyday link works independently.

## Permissions

| Permission or feature | Why it is used |
| --- | --- |
| Internet, network state, Wi-Fi state and multicast | Download catalogs and APKs, discover devices and communicate on the LAN. |
| Camera on the phone | Scan a one-time invitation or repository link. Camera frames are decoded on the phone. You can deny access and use a QR image or enter the details manually. |
| Android file picker and Share | Read a chosen QR image or APK. Sharing an APK with NexoDroid first opens a destination picker. The app does not request broad file storage access. |
| Package visibility on receivers | Compare versions and signers even for user apps with no launcher activity. System apps and NexoDroid itself are excluded from the shared inventory. |
| Request package installs on receivers | Submit the reviewed package to Android's installer. This does not grant silent installation. |
| Wi-Fi and network state changes on Wear OS | Request a direct Wi-Fi connection for the LAN link and open network settings. The app releases its request when its listener stops. |
| Connected-device foreground service and notifications | Optional **Stay connected** mode and incoming review notifications on receivers. |

## Removing access and data

Use **Linked phones** on the receiver to revoke an individual phone. A phone that is offline can keep its last local snapshot until its owner chooses **Forget on this phone** or clears the app's data. Removing a link does not erase installed apps. Clear NexoDroid's storage in Android settings to remove its local configuration and caches. Re-link the device afterwards. If you lose a phone, revoke it on every receiver.

See the [security model](SECURITY.md) for limitations. Apps installed through NexoDroid have their own permissions and privacy practices.
