# F-WearDroid notices

The original F-WearDroid code, translations, app icon, illustrations and documentation are dedicated to the public domain under [CC0 1.0](LICENSE), to the extent allowed by law. Trademarks, third-party components, and the content displayed by the store retain their respective rights.

## Software in the apps

The APKs include a copy of these notices and the license texts in their assets. Only the phone contains the ADB client. The phone bundles the separate watch and TV applications, which use the same notices.

- [Android apksig](https://android.googlesource.com/platform/tools/apksig/) 8.13.2 by the Android Open Source Project, Apache-2.0. Used on the phone for inspecting packages that require a newer Android version.
- [Kotlin](https://github.com/JetBrains/kotlin), [coroutines](https://github.com/Kotlin/kotlinx.coroutines) and [serialization](https://github.com/Kotlin/kotlinx.serialization) by JetBrains and contributors, Apache-2.0.
- AndroidX, Jetpack Compose, Wear Compose, Material 3, Material icons, AndroidX graphics, Accompanist, Guava ListenableFuture, JSpecify, Error Prone annotations, and Gson by their respective Google, Android Open Source Project, JSpecify and community contributors, Apache-2.0.
- [OkHttp and OkHttp TLS](https://github.com/square/okhttp) 4.12.0 and [Okio](https://github.com/square/okio) 3.9.0 by Square and contributors, Apache-2.0.
- [Coil](https://github.com/coil-kt/coil) 2.7.0 by the Coil contributors, Apache-2.0.
- [ZXing](https://github.com/zxing/zxing) 3.5.3 and [ZXing Android Embedded](https://github.com/journeyapps/zxing-android-embedded) 4.3.0 by ZXing authors and JourneyApps contributors, Apache-2.0.
- [LibADB Android](https://github.com/MuntashirAkon/libadb-android/tree/3.1.1) 3.1.1 by Muntashir Al-Islam, 南宫雪珊 and contributors. F-WearDroid uses its Apache-2.0 option. Additional copyrights include Cameron Gutman and Sam Palmer under BSD-3-Clause and Google Inc. under MIT.
- [Conscrypt](https://github.com/google/conscrypt/tree/2.5.3) 2.5.3, Apache-2.0. See the included Conscrypt notice and BoringSSL license. [Bouncy Castle](https://www.bouncycastle.org/about/license/) 1.81 is distributed under its MIT-style license.
- [SPAKE2 Java/Android](https://github.com/MuntashirAkon/spake2-java/tree/7615ddd680b990e14513ebb66eac4cb0dbf82464) 2.2.1 by Muntashir Al-Islam, LGPL-3.0. Its [SPAKE2 C submodule](https://github.com/MuntashirAkon/spake2-c/tree/0d15933e5ba3e662cb01245a7ac0dc9fca3eac31) includes code under LGPL-2.1-or-later, MIT and additional permissive licenses. See the SPAKE2-C notice. Neither library was modified.

The original Gradle wrapper is distributed under Apache-2.0. See [LICENSES](LICENSES) for the applicable texts. Run `./gradlew :phone:dependencies --configuration releaseRuntimeClasspath` to see the resolved dependency graph.

## Source and relinking

The F-WearDroid source and a separate archive of the LGPL library source including its C submodule accompany the release APKs. Modification, relinking and reverse engineering for debugging such changes are permitted. No private signing key is needed to install a self-built copy on a clean device. Android requires the same signing identity for an in-place update.

To replace the LGPL component, extract the library source, build the Android module with `./gradlew :android:assembleRelease` from its root and set `FWD_SPAKE2_AAR` to the absolute path of the resulting AAR when building the phone. The default build uses the upstream artifact via LibADB. For redistribution, keep this notice, the corresponding source, these license texts and the build instructions together.

## Catalog and pictures

The small starter list is generated from verified F-Droid repository metadata. It contains factual package data, file locations, digests and version information. App descriptions, icons and screenshots downloaded from a repository belong to each upstream project. The project screenshots show these apps in context. Their appearance implies no endorsement. See [F-Droid's licensing information](https://f-droid.org/en/docs/Licenses/).

Android, Wear OS and Android TV are trademarks of Google LLC. F-WearDroid is an independent project. It is not affiliated with Google, F-Droid, Droid-ify or the developers of the apps shown.
