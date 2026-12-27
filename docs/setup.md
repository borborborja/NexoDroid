# Set up NexoDroid

[Home](../README.md) · [Español](es.md) · [Català](ca.md) · [Security](../SECURITY.md)

Start by installing [**NexoDroid for the phone**](https://github.com/borborborja/NexoDroid/releases/download/v0.1.5/NexoDroid-0.1.5-phone.apk). This one APK includes the watch and TV installers. The watch and TV are called receivers below. They keep working independently after setup.

## Upgrading from F-WearDroid

1. Install the new phone APK over your existing phone app. Keep the installed app and its data. Each additional phone can update separately.
2. Open the installed app on the linked watch or TV. Connect the phone to the same trusted network. On your phone open **Devices** and choose **Update NexoDroid** on the receiver's card.
3. Check the destination and confirm on the phone. Approve the APK on the watch or TV and confirm the Android update. The old name can still appear during this step.
4. Open NexoDroid again on the receiver. The devices reconnect using the existing keys. The update button disappears after synchronization. Repeat for your other receivers.

<table>
  <tr>
    <th width="33%">Both updates available</th>
    <th width="33%">Watch updated</th>
    <th width="33%">Both devices up to date</th>
  </tr>
  <tr>
    <td><img src="images/upgrade.png" alt="The phone offers NexoDroid for the linked watch and TV"></td>
    <td><img src="images/upgrade-watch-done.png" alt="Only the TV still needs its update"></td>
    <td><img src="images/devices.png" alt="The watch and TV are still linked after both updates"></td>
  </tr>
</table>

These releases share Android package IDs and a [signing certificate](build.md#check-a-download). Android may refuse a build signed with a different key. Avoid uninstalling or clearing storage if you want to keep pairings and repository settings. If the receiver cannot request installs, use the matching signed standalone APK with the [manual installation steps](#older-devices-and-manual-installation).

## 1. Install from your phone

Use this route only for your own receiver on a network you trust. If NexoDroid is already on it, [link by QR](#2-link-another-phone) instead.

1. Connect the phone and receiver to the same Wi-Fi network. Keep the receiver awake. A TV can also use Ethernet on the same local network if its debugging mode supports it.
2. On the phone, tap **Link a device**. Choose **Wear OS** or **Android TV**.
3. On the receiver, enable developer options. Labels vary by manufacturer.
   - On Wear OS, look in **Settings → System → About → Versions**. Tap **Build number** seven times. On Galaxy Watch models, look under **About watch → Software information** and tap the software version repeatedly.
   - On Android TV or Google TV, go to **Settings → System → About**. Press **Android TV OS build** seven times with the remote.
4. Open **Developer options**. Enable **ADB debugging** when present and **Wireless debugging**. Only allow the trusted network.
5. On the phone, choose **Pair over Wi-Fi**. On the receiver, choose **Pair new device** under Wireless debugging. Select the matching address on the phone or type it. Enter the six-digit code shown by Android.
6. Return to the receiver's main Wireless debugging screen. Select or enter the **connection** address. The port shown for pairing will not work for this step. For example, a device might show `192.168.1.25:37173` for pairing and `192.168.1.25:38761` for connecting. Use the actual numbers on your screen.
7. Some watches hide the switch for installing unknown apps. If yours does, **Allow install requests** lets the wizard request this permission through ADB. You still confirm installations. This option is off by default.
8. Tap **Install and link**. The first phone is registered by the installer. Once the receiver opens and the phone reports success, **turn off wireless debugging and ADB**. You can also forget the ADB pairing on the receiver. The app link has its own identity.

<table>
  <tr>
    <td width="33%"><img src="images/setup.png" alt="Guided wireless debugging setup on the phone"></td>
    <td width="33%"><img src="images/linked.png" alt="The wizard confirms the first link and asks the user to switch off debugging"></td>
    <td width="33%"><img src="images/watch-apps.png" alt="Three installed apps for the selected watch"></td>
  </tr>
</table>

Android's [ADB guide](https://developer.android.com/tools/adb) and [Wear OS Wi-Fi debugging guide](https://developer.android.com/training/wearables/get-started/debug-wifi) explain the Android settings. The Android version, vendor, network and device policy determine which routes are available.

### Older devices and manual installation

If the receiver explicitly offers older network debugging, you can select **Use legacy ADB over network**. Enter the IP and port shown by that device, often 5555, and approve the prompt there. Older ADB can lack transport encryption. Never use it on a shared or public network.

If wireless installation is unavailable, install the matching standalone APK using the device's supported local installer or your own authorized development computer. Select the correct receiver by serial if multiple devices are connected.

```sh
adb devices
adb -s SERIAL install -r NexoDroid-0.1.5-wear.apk
# For a TV, use this command instead
adb -s SERIAL install -r NexoDroid-0.1.5-tv.apk
```

Open the installed app and use the QR procedure below. A device without a usable system package installer may still browse the catalog but cannot complete normal installs.

## 2. Link another phone

1. On the watch or TV, open **Linked phones → Add a phone**. On the watch, tap the devices icon on the home screen.
2. On the new phone, open **Link a device → Scan QR code**. Aim the camera at the entire QR square. You can also open a saved image of a still-valid QR code.
3. Compare the **new** six-digit PIN on both screens. If you did not initiate pairing or the numbers differ, decline. When they match, choose **Allow** on the receiver. You may need to scroll on a small watch.
4. Verify that both phones appear in **Linked phones**. Devices of the same model can be distinguished by the short identifier shown in the phone's settings.

<p align="center"><img src="images/add-phone.png" alt="TV displaying a temporary QR code and a manual pairing code" width="72%"> <img src="images/watch-qr.png" alt="Round watch showing an invitation and manual keypad icon" width="24%"></p>

<table>
  <tr>
    <td width="25%"><img src="images/compare-phone.png" alt="The phone displays the comparison PIN"></td>
    <td><img src="images/compare-tv.png" alt="The TV displays the matching comparison PIN and asks for approval"></td>
  </tr>
</table>

The illustrated codes are expired. Each invitation is single use and lasts two minutes. There is a separate one-minute confirmation window. Without a camera, tap **Enter code manually**. Enter the receiver address, including its port, and the temporary code shown on the receiver. On the watch use the keypad icon below the QR code. Check the subsequent PIN as usual.

<p align="center"><img src="images/two-phones.png" alt="A single TV lists two separately authorized phones" width="76%"></p>

To revoke access, select the phone in **Linked phones** on the receiver and confirm. Removing one phone keeps the other links, apps and repositories intact. Forgetting a device locally on an offline phone only removes its local record. Revoke that phone on the receiver as well.

## 3. Find and install apps

- **From your phone**, select your watch or TV at the top. Search by app name, summary, category, author or package ID. Open the filters to sort, limit results to dedicated apps or include the full catalog. Tap an app to check its version, permissions, source and digest.
- **From the watch**, tap the magnifying glass to search. Swipe up to see the rest of the catalog, updates and repositories. Tap a result to see its details. Swipe back to return.
- **From the TV**, use the directional pad to select a section and move into the app grid. Press the center button to open an app. Use Back to return.
- **From a file**, on the phone open **My apps → Choose an APK** or use the file icon next to your device. You can also select an APK in an Android file manager, tap **Share → NexoDroid** and choose a destination. Check the recipient, signer and digest before sending. Only send a single signed APK you trust. The app does not extract APK bundles.

The receiver checks the package again. When a repository download matches its local catalog, the review shows that repository's warnings, including ads, tracking or reliance on a proprietary service. If the receiver cannot match the APK to its official F-Droid catalog, you will see a reminder that external sources bypass F-Droid's review. This includes local files, bundled companion updates and transfers from a phone with a more recent catalog. Check the source, signing certificate and permissions before accepting.

Review the request, enable installation from this source in Android if prompted, return and choose **Install**. Confirm in the system installer. Declining a request deletes the pending file. Recent results appear under **My apps** on the linked phone.

<p align="center"><img src="images/app.png" width="31%" alt="Immich Wear details, screenshots, package name and install action on the phone"> &nbsp; <img src="images/review.png" width="40%" alt="The watch requests review of the APK received from the phone"></p>

### Choosing the right APK

**Still on NexoDroid 0.1.4?** For Haul, select your watch and send the [Wear OS 1.15.0 APK from Borja · Apps](https://borborborja.github.io/fdroid/repo/com.bor_devs.shoplist_11500_wear.apk) through **My apps → Choose an APK**. Check the 2.2 MB file size. Use [NexoDroid 0.1.5](https://github.com/borborborja/NexoDroid/releases/download/v0.1.5/NexoDroid-0.1.5-phone.apk) to detect the installed edition.

In 0.1.5, check the device name at the top and the APK label below the app name. **Made for Wear OS** and **Made for Android TV** refer to the build. **Standard Android** means the APK may be a phone build. The device label comes from declared features. An icon, version number or screenshot alone cannot identify the right file.

If you picked a phone APK and NexoDroid finds the corresponding build in an enabled source, choose **Use the Wear OS version** or **Use the Android TV version**. Check the source, size and version in the new review before sending. If there is no match, only proceed with a standard Android file if you intend to try it on that screen.

**Already installed a phone app on a watch?** Keep the app installed. Open NexoDroid on the watch. On the phone, select that watch, enable the publisher’s repository, refresh and check **My apps → Updates**. A switch may appear even when both APKs share a version number. After approval, open the app on the watch and check that **My apps** now shows **Wear OS**. Android still requires the installed signer and blocks downgrades.

With an older receiver, open the app’s details and use **Reinstall for Wear OS** if the version codes match. For automatic detection, update the receiver from **Devices** and open it again.

<table>
  <tr><th width="33%">Choose the watch APK</th><th width="34%">Check the file on the watch</th><th width="33%">Verify the installed edition</th></tr>
  <tr>
    <td><img src="images/variant-choice-en.png" alt="Haul 1.15.0 has a 4.3 MB standard APK and a 2.2 MB Wear OS APK. Use the Wear OS version is offered."></td>
    <td align="center"><img src="images/variant-review-en.png" alt="Wear OS shows Haul, Made for Wear OS, 1.15.0, 2.2 MB and the repository"></td>
    <td><img src="images/variant-installed-en.png" alt="My apps confirms Haul for Wear OS 1.15.0 with no pending update"></td>
  </tr>
</table>

## 4. Updates and repositories

Open **My apps** and refresh. On the watch, a green dot on the updates button means an update or a change of edition is available. Check the old and new versions before approving the installation. Ordinary updates with the same version name show the Android version codes. A change of edition keeps the public version name visible. A newer stable version must match the installed signing certificate and the target's basic requirements. A signing key change or missing repository metadata can prevent an update from appearing.

When the starter index cannot cover an installed app, **Check the full catalog** fetches the complete index. The official index used during testing was about 76 MiB before compression. Allow time and free storage. The store retains a compact copy. After the first full download, it can apply smaller signed updates when the repository provides them and Android retains the cache.

Select a device before opening **Repos** on the phone. For example, keeping only F-Droid on the watch and enabling a second store on the TV gives the two devices independent catalogs. All linked phones share the receiver's choices.

### Alternative repositories

From 0.1.4, **Repos → Alternative repositories** offers these sources without typing a URL. On the watch and TV, open **Repositories**. Only F-Droid starts enabled on a new device. You can read the options and cancel the review offline.

<table>
  <tr>
    <td width="27%" rowspan="2"><img src="images/alternatives-phone.png" alt="Living room TV has only F-Droid active and five alternatives switched off"></td>
    <td width="27%" rowspan="2"><img src="images/alternatives-confirm.png" alt="Review the publisher address, fingerprint and selected TV before enabling the source"></td>
    <td align="center"><img src="images/alternatives-wear.png" width="57%" alt="Hale and Borja · Apps offered on a round Wear OS watch"></td>
  </tr>
  <tr>
    <td><img src="images/alternatives-tv.png" alt="Android TV shows the expected fingerprint and gives Cancel initial focus"></td>
  </tr>
</table>

| Publisher and fingerprint reference | Offered on |
| --- | --- |
| [Borja · Apps](https://borborborja.github.io/fdroid/) | Watch and TV |
| [Guardian Project](https://guardianproject.info/fdroid/) | Watch and TV |
| [IzzyOnDroid](https://apt.izzysoft.de/fdroid/) | Watch and TV |
| [KDE release builds](https://cdn.kde.org/android/stable-releases/fdroid/repo/) | Watch and TV |
| [NewPipe](https://newpipe.net/FAQ/tutorials/install-add-fdroid-repo/) | Watch and TV |
| [Hale stable watch builds](https://hale.ngo/fdroid/) | Wear OS only |

1. Select a source and check the URL, the selected device and the SHA-256 fingerprint against the publisher’s information. Each publisher decides which apps to include.
2. Choose **Enable**. The device adds the source after existing repositories and checks its signed index. You can turn it off at any time using its switch. Removing it makes it available again as an inactive option.
3. Use **Explore** on the saved source. Starting in 0.1.5, the device filter is on by default. Choose **All apps** to include phone builds. Some repositories have few or no dedicated watch or TV apps. A source view shows that publisher’s build for a new install. For installed apps all views use the same compatible update candidate.

If you already added the same address, the existing name, fingerprint, switch and position take precedence. An update never adds it twice or turns it on again.

### Add a custom repository

1. Choose **Add repository**. Paste an HTTPS F-Droid v2 URL or tap **Scan QR code** to fill the form from a repository QR. A `?fingerprint=…` parameter is supported. Scanning alone never enables a source.
2. Get the SHA-256 certificate fingerprint from an independent, trusted publication by the repository owner. Compare all 64 hexadecimal digits. A matching fingerprint proves continuity with that key. The owner chooses which apps to distribute.
3. Tap **Verify**. The phone can check the signature and package count even while a paired receiver is offline. To save, open NexoDroid on the watch or TV and connect both devices to the same Wi-Fi.
4. Choose **Trust and add**. The phone checks the receiver again and appends the repository to its current list. If the device is unavailable, the form keeps the verified details. Use **Try again** to check the connection, then confirm. Reconnecting alone never adds a source. You can leave ADB off.
5. On the repository card, select **Explore**. On a watch or TV, open **Repositories**, select the source and choose **Explore**. The source name appears above the results. Use the × to return to the regular catalog.

<table>
  <tr>
    <th width="25%">Verified while offline</th>
    <th width="25%">Ready to confirm</th>
    <th width="25%">Saved on the TV</th>
    <th width="25%">Explore one source</th>
  </tr>
  <tr>
    <td><img src="images/repo-offline.png" alt="The signature matches while the TV is offline. Try again is available."></td>
    <td><img src="images/repo-connected.png" alt="The same repository is ready to add after reconnecting to the TV."></td>
    <td><img src="images/repo-saved.png" alt="F-Droid and IzzyOnDroid each have an Explore action."></td>
    <td><img src="images/repo-browse.png" alt="The IzzyOnDroid filter is active. The list includes phone apps."></td>
  </tr>
</table>

The package count from verification includes every app in the signed index. **All apps** includes phone builds whose compatibility with the screen is unconfirmed. Android version, hardware requirements and installed signatures still apply. Some apps need a touchscreen or a larger display.

Tap a repository to inspect its fingerprint and change priority. The first enabled source takes priority across publishers. For the same package and signing certificate, the device build takes precedence over a standard Android APK. Removing a source keeps installed apps. If another phone edits the list at the same time and you see a conflict, refresh and review the list before trying again.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| The setup wizard sees no addresses | Check both devices are on the same LAN. Enter the exact IP and port manually. Guest networks, VPNs and client isolation can block discovery or connections. |
| ADB paired but did not install | Return to the main Wireless debugging page for the second port. Keep the phone app running between steps. Re-pair if the phone process restarted. |
| The link appears offline | Open the receiver app. Check Wi-Fi on the watch, even with Bluetooth connected. **Linked phones → Stay connected** keeps a foreground service available until stopped or interrupted by Android. |
| The router changed the address | Allow discovery a few seconds. In **Devices**, edit the receiver address using the one in **Linked phones**. The phone verifies the saved certificate before accepting the change. |
| A previously linked phone was reset | Review and remove its old entry on the receiver, then issue a new QR code. A second ADB installation cannot silently add another controller. |
| Android blocked installation | Check the unknown-apps permission for NexoDroid on the receiver. A managed device or a missing system installer can block installation. |
| The app was installed but cannot be opened | Some APKs have no TV launcher or need a touchscreen. Try a dedicated build. Manage or remove the app from Android settings. |
| A signature or digest changed | Stop and verify the source. Never ignore a failed check. A previous verified catalog can still be displayed with a warning. |
