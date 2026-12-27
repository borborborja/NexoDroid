# Changelog

## [0.1.5](https://github.com/borborborja/NexoDroid/releases/tag/v0.1.5) · Choose the right APK

- Open repositories with the device filter on and check the selected source for new builds. Keep phone apps available under **All apps**.
- Label the APK separately from the destination. Warn about possible phone versions in search, local file transfers and installation reviews. Offer a matching build from the same signer for separate review.
- Detect the installed variant on the receiver. **My apps** can replace a generic APK with the watch or TV edition at the same version code. Keep the existing signer and downgrade checks.
- Prevent a generic APK from replacing a dedicated installation. Ask for explicit confirmation when trying standard Android apps. Translate the controls and release notes into all 20 languages.

## [0.1.4](https://github.com/borborborja/NexoDroid/releases/tag/v0.1.4) · Optional repositories

- Choose Borja · Apps, Guardian Project, IzzyOnDroid, KDE or NewPipe on a watch or TV. Wear OS also offers Hale’s stable watch repository. All alternatives start disabled.
- Review the address and SHA-256 fingerprint offline. Enable a source for one device and sync that choice across its linked phones. Existing addresses keep their settings.
- Explore a source’s own build of a new app when another publisher uses the same package ID. General browsing and updates retain their priority and signing rules.
- Add translations and release notes for all 20 supported languages.

## [0.1.3](https://github.com/borborborja/NexoDroid/releases/tag/v0.1.3) · Custom repositories

- Fix a disabled **Trust and add** button when a paired watch or TV goes offline. The phone keeps the verified form open and checks the receiver again on confirmation.
- Show the fingerprint from a pasted link in its own field. An independently entered fingerprint must still match.
- Append to the receiver’s latest repository list so edits from another phone survive. Retrying after a lost reply preserves the existing source and its priority.
- Open **Explore** from a repository on the phone, watch or TV to include eligible phone builds. Device requirements and signature checks still apply.

## [0.1.2](https://github.com/borborborja/NexoDroid/releases/tag/v0.1.2) · First public release

- Download the phone APK with both companions, or install the separate Wear OS and Android TV packages. Existing installations can update in place.
- Show a warning in all 20 languages before using third-party repositories or sending APKs from external sources.
- Rebuild all three signed APKs from source using public signing metadata. GitHub Actions checks the resulting files and publishes the release.
- Add separate F-Droid build recipes, screenshots and store listings in 20 languages for a future submission.

## 0.1.1 · NexoDroid

- F-WearDroid is now **NexoDroid** on Android phones, Wear OS and Android TV. The launcher icon, TV banner and all 20 interface languages use the new identity.
- **Devices** offers the matching bundled update over an existing local link. Approve on the watch or TV, then reopen the app. No new debugging or pairing step is needed.
- Android application IDs, signing identity, pairing protocol, saved links and repository settings are unchanged. See [the upgrade instructions](docs/setup.md#upgrading-from-f-weardroid).

## 0.1.0 · First testing release

- One Android phone APK contains the Wear OS and Android TV apps. The setup wizard guides wireless debugging, installation and the first link.
- QR camera scanning, QR image import and manual invitations support other phones. Pairing requires comparing six digits and approval on the receiver.
- Each watch or TV controls its repositories and linked phones. Changes synchronize across phones, with conflicts detected when edits overlap.
- The phone, watch and TV can independently browse, search, install and update compatible stable APKs. The app separates declared device support from screenshot-based suggestions.
- Repository support includes signed F-Droid v2 entries, verified downloads, incremental updates, priority management and custom repository QR codes.
- Users can send a signed standalone APK from the file picker or Android's Share menu. The receiving device reviews each installation.
- The interface is available in 20 languages. The [English](docs/setup.md), [Spanish](docs/es.md) and [Catalan](docs/ca.md) guides include emulator screenshots.

See [tested configurations](docs/testing.md), [known limitations](SECURITY.md#known-limitations) and [build instructions](docs/build.md).
