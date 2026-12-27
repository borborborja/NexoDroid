package org.fweardroid.core

// Keep presets out of the serialized Sources default. Older peers omit that field
// when only F-Droid is configured. Viewing these choices must never edit a device.
private fun preset(name: String, url: String, fingerprint: String) =
    Repo(url, fingerprint, name, enabled = false).validated()

private val commonPresets = listOf(
    preset("Borja · Apps", "https://borborborja.github.io/fdroid/repo",
        "d4d0019541d8043e98534a6ce28688bc205c8585eeda401dca66aa3de4134d5d"),
    preset("Guardian Project", "https://guardianproject.info/fdroid/repo",
        "b7c2eefd8dac7806af67dfcd92eb18126bc08312a7f2d6f3862e46013c7a6135"),
    preset("IzzyOnDroid", "https://apt.izzysoft.de/fdroid/repo",
        "3bf0d6abfeae2f401707b6d966be743bf0eee49c2561b9ba39073711f628937a"),
    preset("KDE", "https://cdn.kde.org/android/stable-releases/fdroid/repo",
        "13784ba6c80ff4e2181e55c56f961eed5844cea16870d3b38d58780b85e1158f"),
    preset("NewPipe", "https://archive.newpipe.net/fdroid/repo",
        "e2402c78f9b97c6c89e97db914a2751fda1d02fe2039cc0897a462bdb57e7501")
)

// The watch and phone editions share a package name. Only offer the watch feed on Wear OS.
private val wearPresets = listOf(
    preset("Hale · Wear OS", "https://hale.ngo/fdroid/wear/repo",
        "2548902e357e7690d96ec341c2d5a9cb69fcd80d76ecb66f40d782e4a76a06d7")
) + commonPresets

/** A manually configured URL always wins, even with a custom name, different pin or disabled state. */
fun Sources.alternatives(platform: Platform): List<Repo> {
    val candidates = when (platform) {
        Platform.WEAR -> wearPresets
        Platform.TV -> commonPresets
    }
    return candidates.filterNot { candidate -> repos.any { it.url == candidate.url } }
}
