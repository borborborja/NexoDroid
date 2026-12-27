package org.fweardroid.core

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.util.Locale

internal const val RAW_PACKAGE_LIMIT = 4 * 1024 * 1024
internal const val DIFF_LIMIT = 6L * 1024 * 1024

/**
 * Apply RFC 7396 within a single package. F-Droid diffs can remove specific releases, entire
 * packages, individual locales or nested fields. Arrays replace the previous value in full.
 */
private fun merge(old: JsonElement?, patch: JsonObject, depth: Int = 0): JsonObject {
    require(depth < 64) { Issue.INDEX.name }
    val result = old?.takeIf { it.isJsonObject }?.asJsonObject ?: JsonObject()
    for ((key, update) in patch.entrySet()) {
        when {
            update.isJsonNull -> result.remove(key)
            update.isJsonObject -> result.add(key, merge(result.get(key), update.asJsonObject, depth + 1))
            else -> result.add(key, update)
        }
    }
    return result
}

/**
 * The signed entry authenticates the patch for a specific previous timestamp. A partial seed
 * is never a suitable base. Both private files must belong to the same complete generation.
 * We keep only serialized changes in memory and rebuild the projection for changed packages.
 */
internal fun applyIndexDiff(
    patch: File, entry: IndexEntry, previous: CatalogHeader, baseline: File, catalog: File, locale: Locale,
    progress: (Int) -> Unit = {}
) {
    entry.checkFresh(previous.timestamp, previous.hash)
    val diff = requireNotNull(entry.diffs[previous.timestamp]) { Issue.INDEX.name }
    require(previous.complete && entry.timestamp > previous.timestamp) { Issue.INDEX.name }
    require(diff.bytes <= DIFF_LIMIT && patch.length() == diff.bytes && patch.sha256() == diff.hash) { Issue.HASH.name }
    val changes = mutableMapOf<String, ByteArray?>()
    val timestamp = patch.bufferedReader().use { reader ->
        readPackages(reader, diff = true) { id, change ->
            require(id.length <= 255 && changes.size < 10_000) { Issue.INDEX.name }
            changes[id] = change?.toString()?.toByteArray()
        }
    }
    require(timestamp == entry.timestamp) { Issue.HASH.name }
    val newHeader = CatalogHeader(timestamp, entry.index.hash, true)
    val changed = changes.keys.toSet()
    writeRecords(catalog, newHeader) { add ->
        // Only the compact catalog is used for display. It commits last. If the process is
        // interrupted between atomic moves, the next sync sees different headers and fetches in full.
        writeRecords(baseline, newHeader, RAW_PACKAGE_LIMIT) { save ->
            var seen = 0
            var remaining = 0
            fun update(id: String, raw: ByteArray?, diffBytes: ByteArray?) {
                if (diffBytes == null) return
                val old = raw?.let { JsonParser.parseString(it.toString(Charsets.UTF_8)) }
                val update = JsonParser.parseString(diffBytes.toString(Charsets.UTF_8)).asJsonObject
                val pkg = merge(old, update)
                save(Record(0, id, pkg.toString().toByteArray()))
                remaining++
                parseApp(id, pkg, locale)?.let { add(it.record()) }
            }
            baseline.visitRecords(previous, RAW_PACKAGE_LIMIT) { record ->
                if (++seen % 75 == 0) progress(seen)
                if (record.id !in changes) {
                    save(record)
                    remaining++
                } else update(record.id, record.data, changes.remove(record.id))
            }
            for ((id, bytes) in changes) update(id, null, bytes)
            require(entry.count <= 0 || remaining == entry.count) { Issue.INDEX.name }
            catalog.visitRecords(previous) { if (it.id !in changed) add(it) }
        }
    }
}
