package org.fweardroid.core

import kotlinx.serialization.encodeToString
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale

/** Build the reviewable, offline device shortlist. Never copy third-party prose, images or APKs. */
fun main(args: Array<String>) {
    Locale.setDefault(Locale.US)
    val folder = File(args[0])
    val entry = signedEntry(folder.resolve("entry.jar"), OFFICIAL_PIN)
    val source = folder.resolve("index.json")
    require(source.length() == entry.index.bytes && source.sha256() == entry.index.hash)
    val apps = mutableListOf<App>()
    val timestamp = source.bufferedReader().use { reader ->
        parseIndex(reader) {
            if (it.platformMask() != 0) apps += it.copy(summary = "", description = "")
        }
    }
    require(timestamp == entry.timestamp)
    val output = File(args[1])
    output.parentFile.mkdirs()
    if (output.exists()) {
        val previous = output.bufferedReader().use { codec.decodeFromString<CatalogHeader>(it.readLine()) }
        entry.checkFresh(previous.timestamp, previous.hash)
    }
    val temporary = File.createTempFile("seed", ".tmp", output.parentFile)
    try {
        temporary.bufferedWriter().use { writer ->
            writer.appendLine(codec.encodeToString(CatalogHeader(timestamp, entry.index.hash, false)))
            for (app in apps.sortedBy { it.id }) writer.appendLine(codec.encodeToString(app))
        }
        Files.move(temporary.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally { temporary.delete() }
    println("F-Droid • $timestamp • ${entry.index.hash}")
    for (platform in Platform.entries) {
        val target = Device.preview(platform)
        val selected = listings(listOf(Repo.OFFICIAL to apps), target)
            .filter { it.support(platform) != Support.OTHER }
        println("${platform.label} • ${selected.size} apps with device metadata")
        println(selected.filter { it.support(platform) == Support.NATIVE }.joinToString { it.app.name })
    }
}
