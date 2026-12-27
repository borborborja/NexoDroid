# Security model

NexoDroid is a preview release. It has not had an independent security audit. Use devices you own, a trusted local network and repositories whose publishers you trust.

## Trust boundaries

- **First install.** The phone uses [LibADB Android](https://github.com/MuntashirAkon/libadb-android) for Android's wireless pairing and installation. The setup path only sends fixed commands, a bundled receiver APK and the phone's public identity. User-entered addresses are parsed as private IPv4 endpoints and never interpolated into shell commands. An explicit receiver protected by Android's privileged `DUMP` permission records the first phone's certificate fingerprint. Once claimed, even an empty authorization list requires a new invitation to add a different phone. The existing first identity may retry.
- **ADB is powerful.** Verify the device address and Android's pairing code on the receiver. The ADB library uses its own TLS trust manager, which Android lint flags for empty trust checks. Do not rely on ADB for general server identity verification. Legacy network debugging may be unencrypted. Never expose a debugging port to the internet. Disable debugging and forget the setup pairing after installation. Android's [wireless debugging documentation](https://developer.android.com/tools/adb) describes its requirements and limitations.
- **Later links.** The QR code encodes a private network endpoint, full receiver certificate fingerprint and random single-use invitation. A manual code is available for accessibility. It has lower entropy and lacks the QR certificate pin. Always compare the separately displayed six digits on both devices, particularly in manual mode. Invitations last 120 seconds and close after four failed code attempts. Only accept requests you initiated.
- **Persistent link.** Both sides use device-specific keys in [Android Keystore](https://developer.android.com/privacy-and-security/keystore). The listener requires client certificates. The link uses TLS 1.2 or 1.3 and pins the full certificate fingerprint. A new identity can attempt enrollment only during an open invitation. The receiver checks the authorization list on each request. Discovery and manually edited IP addresses supply routing hints. They cannot change the saved certificate.
- **Local control.** The protocol supports status, versioned repository lists, one pending APK, pairing and self-revocation. It exposes no shell or file browser. A linked phone is an administrator. It can change repository configuration and submit a local APK, including an APK not obtained from F-Droid. A receiver must review each installation. The app asks [Android PackageInstaller](https://developer.android.com/reference/android/content/pm/PackageInstaller.SessionParams) to require user action where supported.

## Repository verification

The official repository's long-term SHA-256 certificate fingerprint is pinned in [Models.kt](core/src/main/kotlin/org/fweardroid/core/Models.kt). Compare it with the value in [F-Droid's documentation](https://f-droid.org/docs/Running_a_Mirror/).

Optional repositories ship with [separate pinned signing fingerprints](core/src/main/kotlin/org/fweardroid/core/RepositoryPresets.kt). Check the displayed URL and expected fingerprint against [the publisher’s information](docs/setup.md#alternative-repositories) before enabling a source. The first sync and subsequent refreshes verify the signed entry against that pin. A mismatch prevents new data from entering the catalog. A saved address always keeps its existing pin.

```text
43238d512c1e5eb2d6569f4a3afbf5523418b82e0a3ed1552770abb9a9c9ccab
```

The app reads the signed `entry.json` through a verifying JAR reader and checks its signer, then the index size, SHA-256 digest and timestamp. It rejects older indexes than the cached version for that repository and language. The verified compact cache is replaced atomically. The small starter catalog is built from a verified official index and travels inside the signed APK.

For a [v2 incremental update](https://f-droid.org/en/2023/03/01/new-repo-format-faster-smaller-updates.html), the signed entry authenticates the patch for the exact cached timestamp. The app verifies the patch digest and size before applying it, requires a complete baseline with a matching header, and checks the resulting timestamp and package count when available. It relies on the signed patch for content integrity. The compact records cannot reproduce the byte formatting of the publisher’s full JSON file.

A custom repository can supply a fingerprint in its URL. If you omit it, the app shows the observed fingerprint before enabling trust. Verify it independently. A publisher or compromised signing key can distribute harmful software with valid signatures. A new installation, cleared cache or new language may lack the previous index history. A valid old index can be replayed to a client without a newer cached copy.

Downloaded APKs, icons and screenshots must match their indexed sizes and SHA-256 digests. The phone and receiver inspect package identity, signer, version and device compatibility for transferred APKs. A recipient labels a transfer with a repository name only when it can match the file against its local catalog. A local APK has no independent repository attestation. Check the displayed signer and digest against a trusted source.

## Known limitations

- The link is intended for a private LAN. Client isolation, blocked multicast, sleep policies and Android background restrictions can interrupt it. Do not forward ports from a public network.
- The system package installer makes the final decision. Locked-down devices, OEM restrictions, signing key rotation, multiple signers or incomplete split APKs can prevent installation.
- An authorized phone can see the user app list and send configuration changes. Revocation stops future authorized operations. It cannot retract data already shared. Decline any outstanding request from a phone you no longer trust.
- The comparison protocol and application code need further independent review. This project makes no guarantee about the safety or behavior of third-party apps.

## Reporting a problem

Use [GitHub private vulnerability reporting](https://github.com/borborborja/NexoDroid/security/advisories/new). Avoid posting sensitive details in public issues. Include the app version, device type and affected workflow. Redact network addresses, live codes, invitation QR images, app inventories and private URLs. Never send signing keys or passwords.
