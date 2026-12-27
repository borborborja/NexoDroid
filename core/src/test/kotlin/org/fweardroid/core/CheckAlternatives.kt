package org.fweardroid.core

import java.nio.file.Files
import java.util.Locale

/** Manual maintainer check. Never run as part of tests, the APK build or CI. */
fun main() {
    val directory = Files.createTempDirectory("nexo-presets-").toFile()
    try {
        val store = CatalogStore(directory, locale = Locale.US)
        val choices = Platform.entries.associateWith { Sources().alternatives(it) }
        for (option in choices.values.flatten().distinct()) {
            println("Checking ${option.title} at ${option.url}")
            val repo = option.copy(enabled = true)
            check(store.sync(repo, needFull = true))
            val catalog = store.file(repo)
            val counts = choices.filterValues { option in it }.keys.associateWith { platform ->
                catalog.readCatalog(Device.preview(platform), all = true).apps.size
            }
            check(counts.values.any { it > 0 }) { "No readable packages from ${repo.title}" }
            println("Verified ${repo.pin} with package counts $counts")
        }
    } finally {
        directory.deleteRecursively()
    }
}
