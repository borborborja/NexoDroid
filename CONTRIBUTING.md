# Contributing to NexoDroid

We welcome real-device reports, language reviews, fixes and improvements to the phone, watch and TV apps. The main project language is English. Reports in other languages are welcome.

## Try it on your hardware

Start with the [illustrated setup guide](docs/setup.md) and [device checklist](docs/testing.md#physical-device-checklist). When reporting a problem, include the app version, device models, Android or Wear OS versions, the screen involved, the language, steps to reproduce, what you expected and what happened. It helps to say whether you were using ADB setup, a QR link or an existing pairing.

Remove private information from reports, including live QR codes, pairing PINs, network addresses, repository credentials and installed app lists. For security concerns, follow the [private reporting guidance](SECURITY.md#reporting-a-problem).

## Improve a translation

All three applications share the same [Android string resources](shared/src/main/res). For a translation review, compare the [English source](shared/src/main/res/values/strings.xml) with the appropriate `values-xx/strings.xml`. For a new locale, add its tag to [locales_config.xml](shared/src/main/res/xml/locales_config.xml) and its Android resource directory. Indonesian uses `values-in` and the modern language tag `id`.

Keep the numbered format parameters, escape Android string quotes and preserve product names. Use concise, natural phrases that make sense on a 384-pixel round display as well as a TV. Check whether a label still fits after increasing font size. Test mixed-direction addresses, fingerprints and PINs in right-to-left layouts. Repository descriptions may be available only in the publisher's language.

<p align="center">
  <img src="docs/images/phone-ar.png" alt="Arabic catalog with right-to-left controls and mixed-direction app names" width="28%">
  &nbsp;
  <img src="docs/images/watch-ca.png" alt="Small watch interface in Catalan" width="29%">
  &nbsp;
  <img src="docs/images/watch-ja.png" alt="Watch interface in Japanese" width="29%">
</p>

Each platform has its own [store listing](docs/fdroid.md#store-listings). Update the matching listing and release notes for each new language. To check all keys and placeholders, run `python3 tools/check_translations.py`. The checker verifies structure. Human review is essential for grammar, tone and accessibility.

## Develop and test

Read [how the components fit together](docs/architecture.md) and [how to build](docs/build.md). Keep changes focused. Add tests for changed behavior, especially around package selection, integrity checks, stale configuration writes and authorization.

```sh
python3 tools/check_translations.py
python3 tools/check_fdroid.py
python3 tools/check_docs.py
./gradlew :core:test :phone:assembleDebug
tools/verify_apks.sh debug
```

Include the affected screen and test results in your pull request. For UI work, include a screenshot from an emulator or your own device with sensitive details removed. Report any checks you could not run. The [testing guide](docs/testing.md) includes lint, network and instrumentation tests.

## Sharing your work

Please contribute only material you can share under the project's [CC0 dedication](LICENSE). By contributing original material you agree to dedicate it under those terms. Identify any external components and their licenses in the change description and the [notices](THIRD_PARTY_NOTICES.md). Never commit private keys, signed APKs, live pairing images or personal device files.
