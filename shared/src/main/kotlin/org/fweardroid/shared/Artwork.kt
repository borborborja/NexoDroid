package org.fweardroid.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fweardroid.core.ArtworkStore
import org.fweardroid.core.Blob
import org.fweardroid.core.Repo
import java.io.File

private object Artwork {
    private var instance: ArtworkStore? = null
    val io = Dispatchers.IO.limitedParallelism(4)

    @Synchronized fun store(cache: File): ArtworkStore =
        instance ?: ArtworkStore(cache.resolve("artwork")).also { instance = it }
}

@Composable fun verifiedImage(repo: Repo, blob: Blob?): File? {
    if (blob == null) return null
    val context = LocalContext.current.applicationContext
    return key(repo.key, blob.hash) {
        produceState<File?>(null) {
            value = withContext(Artwork.io) {
                runCatching { Artwork.store(context.cacheDir).load(repo, blob) }.getOrNull()
            }
        }.value
    }
}
