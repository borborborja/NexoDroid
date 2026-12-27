package org.fweardroid.core

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

/** Icons and screenshots must match the signed metadata before reaching Android's image decoder. */
class ArtworkStore(
    private val directory: File,
    private val http: OkHttpClient = OkHttpClient.Builder().connectTimeout(7, TimeUnit.SECONDS)
        .callTimeout(22, TimeUnit.SECONDS).followSslRedirects(false).build(),
    private val capacity: Long = 48L * 1024 * 1024
) {
    private val locks = Array(32) { Any() }

    fun load(repo: Repo, blob: Blob): File {
        require(repo.enabled && blob.hash.matches(SHA256) && blob.bytes in 1..minOf(MAX_IMAGE, capacity))
        val url = repo.validated().resolve(blob.path)
        return synchronized(locks[Math.floorMod(blob.hash.hashCode(), locks.size)]) {
            directory.mkdirs()
            val dest = directory.resolve(blob.hash)
            if (dest.isFile && dest.length() == blob.bytes && dest.sha256() == blob.hash) {
                dest.setLastModified(System.currentTimeMillis())
                return@synchronized dest
            }
            dest.delete()
            val temp = File.createTempFile("img", ".tmp", directory)
            try {
                val request = Request.Builder().url(url).header("User-Agent", "$PRODUCT_NAME/1").build()
                http.newCall(request).execute().use { response ->
                    check(response.isSuccessful && response.request.url.isHttps)
                    checkNotNull(response.body).byteStream().use {
                        it.copyChecked(temp, MAX_IMAGE, blob.bytes, blob.hash)
                    }
                }
                Files.move(temp.toPath(), dest.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                trim(dest)
                dest
            } finally { temp.delete() }
        }
    }

    @Synchronized private fun trim(keep: File) {
        val files = directory.listFiles().orEmpty().filter { it.name.matches(SHA256) && it != keep }
        var excess = files.sumOf { it.length() } + keep.length() - capacity
        if (excess <= 0) return
        for (old in files.sortedBy { it.lastModified() }) {
            val size = old.length()
            if (old.delete()) excess -= size
            if (excess <= 0) break
        }
    }

    private companion object { const val MAX_IMAGE = 8L * 1024 * 1024 }
}
