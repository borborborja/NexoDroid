package org.fweardroid.core

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.Strictness
import java.io.File
import java.io.Reader
import java.util.jar.JarFile
import java.util.Locale

private fun JsonObject.obj(key: String) = get(key)?.takeIf { it.isJsonObject }?.asJsonObject ?: JsonObject()
private fun JsonObject.text(key: String) = get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
private fun JsonObject.items(key: String) = get(key)?.takeIf { it.isJsonArray }?.asJsonArray?.toList().orEmpty()
private fun JsonObject.strings(key: String) = items(key).filter { it.isJsonPrimitive }.map { it.asString }
private fun JsonObject.number(key: String) = text(key).toLongOrNull() ?: 0L
private fun JsonObject.localized(locale: Locale): JsonElement? = get(locale.toLanguageTag())
    ?: get(locale.language)
    ?: entrySet().firstOrNull { it.key.startsWith(locale.language + "-", ignoreCase = true) }?.value
    ?: get("en-US")
    ?: get("en") ?: entrySet().firstOrNull()?.value
private fun JsonObject.lang(key: String, locale: Locale) = obj(key).localized(locale)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
private fun JsonObject.blob(): Blob? {
    val path = text("name")
    val digest = text("sha256").lowercase()
    val size = number("size")
    return if (path.isNotBlank() && digest.matches(SHA256) && size > 0) Blob(path, digest, size) else null
}
private fun JsonObject.screens(kind: String, locale: Locale): List<Blob> {
    val shots = obj("screenshots").obj(kind).localized(locale)?.takeIf { it.isJsonArray }?.asJsonArray
    return shots?.toList().orEmpty().filter { it.isJsonObject }.mapNotNull { it.asJsonObject.blob() }.take(6)
}
private val TAGS = Regex("<[^>]{1,500}>")
private val BREAKS = Regex("(?i)<(?:br\\s*/?|/p|/li)>")
private fun String.plain(): String = replace(BREAKS, "\n").replace(TAGS, "")
    .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&#39;", "'")
    .replace("&quot;", "\"").replace("&nbsp;", " ").replace(Regex("\n{3,}"), "\n\n").trim()

data class IndexEntry(
    val timestamp: Long, val index: Blob, val fingerprint: String, val count: Int,
    val diffs: Map<Long, Blob> = emptyMap()
) {
    fun checkFresh(previous: Long, previousHash: String) {
        require(timestamp >= previous && (timestamp != previous || index.hash == previousHash)) {
            Issue.OLD_INDEX.name
        }
    }
}

/** entry.json must be read to EOF from the SAME verifying JarFile before asking for certificates. */
fun signedEntry(jar: File, expected: String? = null): IndexEntry = JarFile(jar, true).use { archive ->
    require(jar.length() in 1..1_048_576)
    val entries = archive.entries().asSequence().filterNot { it.isDirectory || it.name.startsWith("META-INF/") }.toList()
    val entry = entries.singleOrNull() ?: error(Issue.INDEX.name)
    require(entry.name == "entry.json" && entry.size in 1..1_048_576) { Issue.SIGNATURE.name }
    val raw = archive.getInputStream(entry).use { input ->
        ByteArray(entry.size.toInt()).also {
            java.io.DataInputStream(input).readFully(it)
            require(input.read() == -1) { Issue.INDEX.name }
        }
    }
    val certificate = entry.certificates?.singleOrNull() ?: error(Issue.SIGNATURE.name)
    val fingerprint = certificate.encoded.sha256()
    if (!expected.isNullOrEmpty()) require(fingerprint == expected) { Issue.SIGNATURE.name }
    val json = JsonParser.parseString(raw.toString(Charsets.UTF_8)).asJsonObject
    val index = json.obj("index").blob() ?: error(Issue.INDEX.name)
    val time = json.number("timestamp")
    require(time > 0 && index.bytes <= 320L * 1024 * 1024) { Issue.INDEX.name }
    val diffs = json.obj("diffs").entrySet().mapNotNull { (start, value) ->
        val previous = start.toLongOrNull() ?: return@mapNotNull null
        val blob = value.takeIf { it.isJsonObject }?.asJsonObject?.blob() ?: return@mapNotNull null
        if (previous in 1 until time && blob.bytes < index.bytes) previous to blob else null
    }.toMap()
    IndexEntry(time, index, fingerprint, json.obj("index").number("numPackages").toInt(), diffs)
}

private fun parseRelease(element: JsonObject): Release? {
    if (element.items("releaseChannels").any()) return null
    val blob = element.obj("file").blob() ?: return null
    if (!blob.path.endsWith(".apk", ignoreCase = true) || blob.bytes > MAX_APK) return null
    val m = element.obj("manifest")
    val code = m.number("versionCode")
    if (code < 1) return null
    val signers = m.obj("signer").strings("sha256").map { it.lowercase() }.filter { it.matches(SHA256) }
    val sdk = m.obj("usesSdk")
    val features = m.items("features").mapNotNull {
        if (it.isJsonPrimitive) it.asString else it.asJsonObject.takeUnless { f -> f.text("required") == "false" }?.text("name")
    }.filter { it.isNotBlank() }
    val permissions = (m.items("usesPermission") + m.items("usesPermissionSdk23"))
        .filter { it.isJsonObject }.map { it.asJsonObject.text("name") }
        .filter { it.startsWith("android.permission.") }.map { it.removePrefix("android.permission.") }.distinct()
    return Release(blob, m.text("versionName").singleLine().ifBlank { code.toString() }, code,
        sdk.number("minSdkVersion").toInt().coerceAtLeast(1),
        maxOf(m.number("maxSdkVersion"), sdk.number("maxSdkVersion")).toInt(),
        m.strings("nativecode"), features, signers, element.obj("antiFeatures").keySet().sorted(), permissions)
}

internal fun parseApp(id: String, pkg: JsonObject, locale: Locale): App? {
    if (!id.matches(PACKAGE) || id.length > 255) return null
    val meta = pkg.obj("metadata")
    val releases = pkg.obj("versions").entrySet().mapNotNull { (_, value) ->
        if (value.isJsonObject) parseRelease(value.asJsonObject) else null
    }.sortedByDescending { it.code }
    if (releases.isEmpty()) return null
    val icon = meta.obj("icon").localized(locale)?.takeIf { it.isJsonObject }?.asJsonObject?.blob()
    val tvBanner = meta.obj("tvBanner").localized(locale)?.takeIf { it.isJsonObject }?.asJsonObject?.blob()
    return App(id, meta.lang("name", locale).singleLine(100).ifBlank { id }, meta.lang("summary", locale).plain().singleLine(300),
        meta.number("lastUpdated"), releases, meta.lang("description", locale).plain().take(2400),
        meta.text("authorName").singleLine(100), meta.text("license").singleLine(),
        meta.text("sourceCode").takeIf { it.startsWith("https://") }.orEmpty(), icon,
        meta.strings("categories"), meta.screens("wear", locale), meta.screens("tv", locale).ifEmpty { listOfNotNull(tvBanner) },
        meta.text("preferredSigner").lowercase())
}

/** Parse one package at a time. A full official index is far larger than the heap on some watches. */
fun parseIndex(reader: Reader, locale: Locale = Locale.getDefault(), consume: (App) -> Unit): Long =
    readPackages(reader, diff = false) { id, pkg -> parseApp(id, checkNotNull(pkg), locale)?.let(consume) }

internal fun readPackages(reader: Reader, diff: Boolean, consume: (String, JsonObject?) -> Unit): Long {
    val json = JsonReader(reader).apply { strictness = Strictness.STRICT }
    var timestamp = 0L
    var readPackages = false
    val ids = HashSet<String>()
    json.beginObject()
    while (json.hasNext()) {
        when (json.nextName()) {
            "repo" -> {
                json.beginObject()
                while (json.hasNext()) if (json.nextName() == "timestamp") timestamp = json.nextLong() else json.skipValue()
                json.endObject()
            }
            "packages" -> {
                check(!readPackages)
                readPackages = true
                json.beginObject()
                while (json.hasNext()) {
                    val id = json.nextName()
                    require(ids.size < 100_000 && ids.add(id)) { Issue.INDEX.name }
                    val pkg = JsonParser.parseReader(json)
                    if (diff && pkg.isJsonNull) consume(id, null) else consume(id, pkg.asJsonObject)
                }
                json.endObject()
            }
            else -> json.skipValue()
        }
    }
    json.endObject()
    require((readPackages || diff) && timestamp > 0 && json.peek() == JsonToken.END_DOCUMENT) { Issue.INDEX.name }
    return timestamp
}
