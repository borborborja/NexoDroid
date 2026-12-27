package org.fweardroid.core

import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.system.measureTimeMillis

/**
 * Offline integration check with actual publisher files. RFC 7396 is idempotent, so applying
 * yesterday's diff to the current data again must leave all projected package records intact.
 * The baseline timestamp is synthetic. Only the downloaded source and patch are real inputs.
 */
fun main(args: Array<String>) {
    val directory = File(args.single())
    val entry = signedEntry(directory.resolve("entry.jar"), OFFICIAL_PIN)
    val source = directory.resolve("index.json")
    val patch = directory.resolve("diff.json")
    val digest = patch.sha256()
    val from = entry.diffs.entries.single { it.value.hash == digest }.key
    val temporary = Files.createTempDirectory("fwd-verify-").toFile()
    try {
        val catalog = temporary.resolve("current.fwd")
        val base = temporary.resolve("current.base")
        val full = measureTimeMillis { compactIndex(source, entry, catalog, Locale.US, base) }
        fun records(): Map<String, String> = buildMap {
            catalog.visitRecords(catalog.readHeader()) { record ->
                // Object key insertion order is irrelevant but release ordering is meaningful.
                require(put(record.id, record.data.sha256()) == null)
            }
        }
        val original = records()
        val previous = CatalogHeader(from, "0".repeat(64), true)
        for ((file, limit) in listOf(catalog to 1_048_576, base to RAW_PACKAGE_LIMIT)) {
            writeRecords(file, previous, limit) { save -> file.visitRecords(file.readHeader(), limit, save) }
        }
        val partial = measureTimeMillis { applyIndexDiff(patch, entry, previous, base, catalog, Locale.US) }
        val after = records()
        val changed = (original.keys + after.keys).filter { original[it] != after[it] }
        check(changed.isEmpty()) { "Unexpected changes after round trip ${changed.take(10)}" }
        println("Verified ${original.size} package records, full ${source.length()} bytes / $full ms, " +
            "patch ${patch.length()} bytes / $partial ms. Cache ${catalog.length()} + ${base.length()} bytes.")
    } finally { temporary.deleteRecursively() }
}
