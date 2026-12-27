package org.fweardroid.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

private const val MAGIC = 0x46574431
private const val LIMIT = 1024 * 1024
@Serializable
data class CatalogHeader(val timestamp: Long, val hash: String, val complete: Boolean)
data class Catalog(val header: CatalogHeader, val apps: List<App>)

private fun header(input: DataInputStream): CatalogHeader {
    require(input.readInt() == MAGIC)
    return CatalogHeader(input.readLong(), input.readUTF(), input.readBoolean())
}

private fun File.records() = DataInputStream(GZIPInputStream(inputStream().buffered(), 65536).buffered(65536))
fun File.readHeader(): CatalogHeader = records().use(::header)

fun File.readCatalog(target: Device, all: Boolean): Catalog = records().use { input ->
    val header = header(input)
    val mask = if (target.platform == Platform.WEAR) 1 else 2
    val installed = target.installed.associateBy { it.id }
    val entries = mutableListOf<App>()
    while (true) {
        val flags = input.readUnsignedByte()
        if (flags == 255) break
        val id = input.readUTF()
        val size = input.readInt()
        require(size in 1..LIMIT)
        if (!all && flags and mask == 0 && id !in installed) {
            require(input.skipBytes(size) == size)
        } else {
            val bytes = ByteArray(size)
            input.readFully(bytes)
            val app = codec.decodeFromString<App>(bytes.toString(Charsets.UTF_8))
            require(id == app.id)
            // Keep just the matching release in RAM, even in the full catalog view.
            val best = app.best(target, installed[id]) ?: continue
            entries.add(if (app.releases.size == 1) app else app.copy(releases = listOf(best)))
        }
    }
    require(input.read() == -1)
    Catalog(header, entries)
}

fun App.platformMask(): Int {
    val wear = wearShots.isNotEmpty() || releases.any { it.dedicated(Platform.WEAR) }
    val tv = tvShots.isNotEmpty() || releases.any { it.dedicated(Platform.TV) }
    return (if (wear) 1 else 0) or (if (tv) 2 else 0)
}

internal data class Record(val flags: Int, val id: String, val data: ByteArray)

internal fun App.record() = Record(platformMask(), id, codec.encodeToString(this).toByteArray())

/** Copy unchanged records byte for byte without materializing thousands of Kotlin objects. */
internal fun File.visitRecords(expected: CatalogHeader, maxRecord: Int = LIMIT, visit: (Record) -> Unit) {
    records().use { input ->
        require(header(input) == expected) { Issue.INDEX.name }
        while (true) {
            val flags = input.readUnsignedByte()
            if (flags == 255) break
            val id = input.readUTF()
            val size = input.readInt()
            require(size in 1..maxRecord)
            visit(Record(flags, id, ByteArray(size).also { input.readFully(it) }))
        }
        // Verify the gzip trailer, too.
        require(input.read() == -1)
    }
}

/** A failed parse never replaces the last good copy. */
internal fun writeRecords(output: File, header: CatalogHeader, maxRecord: Int = LIMIT,
                          produce: ((Record) -> Unit) -> Unit) {
    val temporary = File.createTempFile("catalog", ".tmp", output.parentFile)
    try {
        val stream = object : GZIPOutputStream(temporary.outputStream().buffered(), 65536) {
            init { if (maxRecord > LIMIT) def.setLevel(1) }
        }
        DataOutputStream(stream.buffered(65536)).use { out ->
            out.writeInt(MAGIC)
            out.writeLong(header.timestamp)
            out.writeUTF(header.hash)
            out.writeBoolean(header.complete)
            produce { record ->
                require(record.data.size in 1..maxRecord)
                out.writeByte(record.flags)
                out.writeUTF(record.id)
                out.writeInt(record.data.size)
                out.write(record.data)
            }
            out.writeByte(255)
        }
        Files.move(temporary.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally { temporary.delete() }
}

fun compactIndex(source: File, entry: IndexEntry, output: File, locale: Locale = Locale.getDefault(),
                 baseline: File? = null, progress: (Int) -> Unit = {}) {
    require(source.length() == entry.index.bytes && source.sha256() == entry.index.hash) { Issue.HASH.name }
    val header = CatalogHeader(entry.timestamp, entry.index.hash, true)
    writeRecords(output, header) { add ->
        fun build(save: ((Record) -> Unit)?) {
            var seen = 0
            val timestamp = source.bufferedReader().use { reader ->
                readPackages(reader, diff = false) { id, raw ->
                    if (++seen % 75 == 0) progress(seen)
                    val pkg = checkNotNull(raw)
                    save?.invoke(Record(0, id, pkg.toString().toByteArray()))
                    parseApp(id, pkg, locale)?.let { add(it.record()) }
                }
            }
            require(timestamp == entry.timestamp) { Issue.HASH.name }
        }
        if (baseline == null) build(null)
        else writeRecords(baseline, header, RAW_PACKAGE_LIMIT, ::build)
    }
}

data class Transfer(val stage: Stage, val done: Long = 0, val total: Long = 0, val item: String = "") {
    val fraction get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
}

/** Shared by HTTPS, APKs selected via SAF and the authenticated transfer channel. */
fun InputStream.copyChecked(output: File, limit: Long, size: Long? = null, hash: String? = null,
                            progress: (Long) -> Unit = {}): String {
    require(size == null || size in 1..limit) { Issue.TOO_LARGE.name }
    val md = MessageDigest.getInstance("SHA-256")
    var written = 0L
    val buffer = ByteArray(64 * 1024)
    try {
        output.outputStream().buffered().use { dest ->
            while (true) {
                val n = read(buffer)
                if (n < 0) break
                written += n
                require(written <= (size ?: limit)) { Issue.TOO_LARGE.name }
                md.update(buffer, 0, n)
                dest.write(buffer, 0, n)
                progress(written)
            }
        }
        check(written > 0 && (size == null || size == written)) { Issue.HASH.name }
        val actual = md.digest().hex()
        require(hash == null || hash == actual) { Issue.HASH.name }
        return actual
    } catch (e: Exception) {
        output.delete()
        throw e
    }
}

class CatalogStore(val directory: File, private val http: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(12, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS).callTimeout(10, TimeUnit.MINUTES)
    .followSslRedirects(false).build(), private val locale: Locale = Locale.getDefault(),
    private val baselines: File = File(directory, "baselines")) {
    init { directory.mkdirs() }
    fun file(repo: Repo) = File(directory, repo.key + ".fwd")
    /** The audited, APK-bundled seed is plain JSON Lines containing technical metadata only. */
    fun seed(input: () -> InputStream) {
        val target = file(Repo.OFFICIAL)
        val current = runCatching { target.readHeader() }.getOrNull()
        input().bufferedReader().use { reader ->
            val header = codec.decodeFromString<CatalogHeader>(reader.readLine())
            require(!header.complete && header.hash.matches(SHA256))
            if (current == null || header.timestamp > current.timestamp) {
                writeRecords(target, header) { add ->
                    reader.forEachLine { add(codec.decodeFromString<App>(it).record()) }
                }
            }
        }
    }

    private fun fetch(url: String, file: File, limit: Long, blob: Blob? = null,
                      stop: TransferStop? = null, progress: (Long) -> Unit = {}) {
        val request = Request.Builder().url(url).header("User-Agent", "$PRODUCT_NAME/1").build()
        require(request.url.isHttps)
        val call = http.newCall(request)
        stop?.attach(call::cancel)
        try {
            call.execute().use { response ->
                check(response.isSuccessful) { Issue.CONNECTION.name }
                val body = checkNotNull(response.body)
                body.byteStream().use { it.copyChecked(file, limit, blob?.bytes, blob?.hash, progress) }
            }
        } catch (e: Exception) {
            stop?.checkActive()
            throw e
        } finally { stop?.detach() }
    }

    fun inspect(url: String, pin: String? = null): IndexEntry {
        val jar = File.createTempFile("entry", ".jar", directory)
        return try {
            fetch("$url/entry.jar", jar, 1_048_576)
            signedEntry(jar, pin)
        } finally { jar.delete() }
    }

    @Synchronized
    fun sync(repo: Repo, needFull: Boolean = false, progress: (Transfer) -> Unit = {}): Boolean {
        require(repo.enabled)
        repo.validated()
        val cache = file(repo)
        val cached = if (cache.exists()) cache.readHeader() else null
        progress(Transfer(Stage.VERIFY, item = repo.title))
        val signed = inspect(repo.url, repo.pin)
        if (cached != null) {
            signed.checkFresh(cached.timestamp, cached.hash)
            if (signed.index.hash == cached.hash && (!needFull || cached.complete)) return false
        }
        val temp = File.createTempFile("index", ".json", directory)
        try {
            val index = signed.index
            val base = File(baselines, repo.key + ".base")
            fun processing(seen: Int) = progress(Transfer(Stage.PROCESS, seen.toLong(), signed.count.toLong(), item = repo.title))
            val diff = cached?.takeIf { it.complete }?.let { signed.diffs[it.timestamp] }
            if (cached != null && diff != null && diff.bytes <= DIFF_LIMIT &&
                runCatching { base.readHeader() == cached }.getOrDefault(false)) {
                check(directory.usableSpace > diff.bytes + base.length() + 16 * 1024 * 1024) { Issue.NO_SPACE.name }
                try {
                    fetch(repo.resolve(diff.path), temp, diff.bytes, diff) {
                        progress(Transfer(Stage.INDEX, it, diff.bytes, item = repo.title))
                    }
                    processing(0)
                    applyIndexDiff(temp, signed, cached, base, cache, locale, ::processing)
                    return true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Fail closed on bad digests. A missing, malformed or evicted baseline
                    // can instead be rebuilt from the complete, separately verified index.
                    if (e.issue() == Issue.HASH || e.issue() == Issue.SIGNATURE) throw e
                }
            }
            check(directory.usableSpace > index.bytes + 16 * 1024 * 1024) { Issue.NO_SPACE.name }
            fetch(repo.resolve(index.path), temp, index.bytes, index) {
                progress(Transfer(Stage.INDEX, it, index.bytes, item = repo.title))
            }
            progress(Transfer(Stage.PROCESS, item = repo.title))
            val keepBase = signed.diffs.isNotEmpty() && index.bytes <= 128L * 1024 * 1024 &&
                directory.usableSpace > index.bytes + 32 * 1024 * 1024 && (baselines.isDirectory || baselines.mkdirs())
            try {
                compactIndex(temp, signed, cache, locale, base.takeIf { keepBase }, ::processing)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!keepBase || e.issue() == Issue.HASH) throw e
                // Losing the disposable cache or a very large single package must not prevent sync.
                base.delete()
                compactIndex(temp, signed, cache, locale, progress = ::processing)
            }
            if (!keepBase) base.delete()
            trimBaselines()
            return true
        } finally { temp.delete() }
    }

    private fun trimBaselines() {
        var total = 0L
        baselines.listFiles()?.filter { it.extension == "base" }?.sortedByDescending { it.lastModified() }
            ?.forEach {
                total += it.length()
                if (total > 96L * 1024 * 1024) it.delete()
            }
    }

    fun download(row: Listing, file: File, stop: TransferStop? = null, progress: (Transfer) -> Unit = {}) {
        val apk = row.release.file
        require(row.repo.enabled && apk.bytes in 1..MAX_APK)
        check(file.parentFile.usableSpace > apk.bytes + 16 * 1024 * 1024) { Issue.NO_SPACE.name }
        progress(Transfer(Stage.DOWNLOAD, 0, apk.bytes, item = row.app.name))
        fetch(row.repo.validated().resolve(apk.path), file, MAX_APK, apk, stop) {
            progress(Transfer(Stage.DOWNLOAD, it, apk.bytes, item = row.app.name))
        }
    }
}
