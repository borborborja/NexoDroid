# How NexoDroid works

[Home](../README.md) · [Setup](setup.md) · [Security model](../SECURITY.md) · [Test report](testing.md)

## Three apps, one catalog implementation

The phone is a convenient starting point. Each watch and TV can run independently. A household can therefore manage the same TV from two phones, while the repository list for a personal watch stays separate.

```mermaid
flowchart TB
    A["Phone A"] <-->|"Local TLS"| W["Watch · own repositories"]
    A <-->|"Local TLS"| T["TV · own repositories"]
    B["Phone B"] <-->|"Local TLS"| T
    A -->|HTTPS| R["F-Droid and custom repositories"]
    B -->|HTTPS| R
    W -->|HTTPS| R
    T -->|HTTPS| R
    W --> I["Android installer on watch"]
    T --> J["Android installer on TV"]
```

| Module | Responsibility |
| --- | --- |
| [core](../core/src/main/kotlin/org/fweardroid/core) | JVM catalog parser, transfer integrity, compatibility, pairing, versioned protocol and local TLS connections. |
| [shared](../shared/src/main/kotlin/org/fweardroid/shared) | Android package inspection, Android Keystore identities, network service discovery, catalog state, common UI elements, language and license resources. |
| [phone](../phone/src/main/kotlin/org/fweardroid/phone) | Guided ADB setup, QR reader, file handling, device picker, app browsing, transfer and repository management. |
| [receiver](../receiver/src/main/kotlin/org/fweardroid/receiver) | Local state, invitation approval, network listener, APK review, installation and the optional foreground service. |
| [wear](../receiver/src/wear/kotlin/org/fweardroid/receiver) and [tv](../receiver/src/tv/kotlin/org/fweardroid/receiver) | Receiver flavors. A round Wear Compose list with rotary input, and a TV catalog with focusable cards and remote controls. |

## Assisted installation

The [phone build](../phone/build.gradle.kts) packages both signed APKs for the same build type. During setup the wizard offers Android's wireless pairing and connection services via DNS-SD. The addresses can be entered manually. A separate path supports older devices with network ADB.

[Bootstrap](../phone/src/main/kotlin/org/fweardroid/phone/Bootstrap.kt) checks the selected form factor and streams the matching embedded APK to Android's package manager. An explicit broadcast, protected by the system `DUMP` permission, supplies the phone's certificate fingerprint. The receiver records the first authorized phone and returns its own fingerprint. The phone stores the link, starts the receiver and closes ADB. Future management uses the separate network connection. A claimed receiver requires approval to add another identity, even after its last phone is revoked.

Android's debugging authorizations and NexoDroid's paired devices are independent. Switch off ADB after setup. If the receiver was installed manually, start with a QR invitation.

## Updating the receiver itself

The phone offers an update when a connected receiver reports an older build. The [companion update code](../phone/src/main/kotlin/org/fweardroid/phone/ReceiverApk.kt) reads the bundled APK for that screen and checks its application ID, device requirements, signing certificate and version against the phone release. The phone refreshes the receiver state before sending to avoid repeating an upgrade another phone has already completed.

The update travels over the existing local link and follows the normal Android installation review. If Android restarts the receiver during the update, the receiver checks its own installed version and signing certificate when recovering the pending request. It uses the same keys, authorized phones and repository list as before.

## Adding another phone

1. The receiver creates a short-lived invitation while its UI is visible. The QR encodes the LAN address, the full receiver certificate fingerprint and a random one-time ticket. Manual entry supplies the address and a shorter temporary code.
2. The devices establish TLS with device-specific certificates. The phone checks the QR fingerprint before disclosing the ticket. An unlisted phone can begin enrollment during the invitation window.
3. Both displays compute a fresh comparison number bound to both TLS identities and random values. The user must verify it and choose **Allow** on the receiver. The phone acknowledges that the session is still active before the receiver records the new identity.
4. The receiver returns a snapshot. The phone saves it under the certificate identity. A receiver can authorize up to 12 phones. It can revoke any one independently.

The protocol uses TCP port 42381, bounded JSON frames and a length-delimited APK stream. It supports pairing, status, repository updates, APK submissions and self-revocation. It has no command execution interface. See [Link.kt](../core/src/main/kotlin/org/fweardroid/core/Link.kt), [LinkServer.kt](../core/src/main/kotlin/org/fweardroid/core/LinkServer.kt) and [Transport.kt](../core/src/main/kotlin/org/fweardroid/core/Transport.kt).

## Keeping state consistent

The receiver owns the canonical repository list and increments its revision after each successful change. A phone submits the revision it edited. When two phones submit conflicting changes, the second phone receives a conflict and refreshes the current state. The user can then decide which changes to repeat. The receiver applies the same revision check to its own UI.

A snapshot includes Android API level, architecture, hardware features, installed user packages, signing fingerprints, repository settings and the latest installation receipt. A phone can show cached state while a device sleeps. Per-receiver synchronization prevents a slow watch from blocking the TV. Service discovery can supply a new IP address. Saved certificate pins remain authoritative.

While visible, the receiver runs a listener. A linked watch also requests a direct Wi-Fi route. The listener normally shuts down after a short grace period in the background. **Stay connected** keeps a foreground service available until stopped or interrupted by Android. It is optional and does not start on boot.

## Catalog and updates

- [Alternative repositories](../core/src/main/kotlin/org/fweardroid/core/RepositoryPresets.kt) are local, disabled choices filtered by platform and configured URL. They stay outside serialized snapshots, the 32-source limit and the sync queue until explicitly enabled. Older clients omit the default list from snapshots, so it remains a single official repository. Activation appends a regular pinned source to the selected device. A linked phone rereads the receiver’s latest revision before appending.
- The offline starter is a JSON Lines projection of a verified official index. It keeps stable package facts and references to assets, with locally written summaries for selected apps. It has no APK payloads.
- On opening or changing a catalog, the app reads the local data first and normally checks each enabled source at most once every six hours. Opening an individual repository checks its signed entry again so a newly added watch or TV build can replace a cached phone-only result. Manual refresh checks all enabled sources. A new index, **All apps** or **Check the full catalog** can trigger a full download.
- [Index.kt](../core/src/main/kotlin/org/fweardroid/core/Index.kt) reads the signed entry, validates its certificate and reads one package at a time. [Catalog.kt](../core/src/main/kotlin/org/fweardroid/core/Catalog.kt) writes a compressed projection per language with form-factor flags. It retains only the best compatible release in memory for each app.
- If a publisher offers [v2 deltas](https://f-droid.org/en/2023/03/01/new-repo-format-faster-smaller-updates.html), the app can keep a disposable compressed baseline. A matching complete generation and a signed patch of at most 6 MiB enable an [incremental update](../core/src/main/kotlin/org/fweardroid/core/IndexDiff.kt). It uses [JSON Merge Patch](https://www.rfc-editor.org/rfc/rfc7396), reprocessing changed packages and copying unchanged compact records. Missing baselines trigger a full download. A digest mismatch aborts the update.
- The [matching rules](../core/src/main/kotlin/org/fweardroid/core/Models.kt) prefer a dedicated build. Watch, television and Leanback declarations are stronger evidence than screenshots. Suggested apps are labeled separately. Required features, SDK and native ABIs can exclude an app.
- New apps follow repository priority across publishers. When two sources list the same package with the same single signing certificate, a compatible device build wins over a generic one regardless of version order. An explicit source view retains the selected publisher’s listing. Details stay tied to both package and repository. Every view uses the same update candidate for an installed app.
- Receivers report an optional `dedicated` flag per installed user app. It comes from required manifest features for that receiver, using the same rules as APK inspection. A generic installation can switch to a matching build with the same signer and an equal or higher version code. Once the installed app declares the device feature, the same code stops qualifying for repair. Older inventories omit the flag, so the phone offers an explicit reinstall in details without reporting an update for an unknown variant.

## Installing an APK

The review identifies the target build separately from the receiving device. When a generic APK has a matching alternative, choosing it opens a new review. The APK never changes after confirmation. Generic files without a known alternative require explicit consent on the phone and show a separate install action on the receiver. A generic APK cannot replace an installed device build. A downloaded APK that lacks a device feature claimed by its listing fails the local package check.

The phone can fetch a verified repository APK, open a user-selected file or accept a shared APK. The receiver can also fetch a repository app independently. The [package checks](../shared/src/main/kotlin/org/fweardroid/shared/AndroidPlatform.kt) inspect the package ID, version, certificate, minimum SDK, features, native libraries and installed version. For a newer target APK that the phone's own package manager cannot parse, the [phone fallback](../phone/src/main/kotlin/org/fweardroid/phone/ReceiverApk.kt) uses Android's apksig library with the receiver API level.

For transfers, the phone supplies the size, digest and package details. The receiver rechecks the bytes and package on its own OS. It labels a repository only when its local catalog corroborates the file. One staged APK can await review. The pending file and receipt survive process recreation. Declining deletes the file. Approval starts a [PackageInstaller session](../receiver/src/main/kotlin/org/fweardroid/receiver/Installer.kt) requiring user action. The receiver records the result and refreshes its inventory.

For threat assumptions, package limitations and reporting instructions, see [SECURITY.md](../SECURITY.md).
