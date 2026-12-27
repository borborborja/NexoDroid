package org.fweardroid.receiver

import android.Manifest
import androidx.activity.compose.LocalActivity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.*
import org.fweardroid.core.*
import org.fweardroid.shared.*
import org.fweardroid.shared.R.string as S

enum class Screen { STORE, SEARCH, DETAILS, APPS, PHONES, REPOS, REPO_ADD, LICENSES }

@Composable fun ReceiverEngine.currentSearch(screen: Screen, repos: List<Repo>): SearchOptions {
    val options by searchOptions.collectAsStateWithLifecycle()
    // Keep the scope while reading app details, clear it on exit or a remote change.
    LaunchedEffect(screen, options.source, repos) {
        if (options.source != null &&
            (options.source !in repos || (screen != Screen.SEARCH && screen != Screen.DETAILS))) {
            searchOptions.value = SearchOptions()
        }
    }
    return options
}

@Composable fun connectionToggle(engine: ReceiverEngine): () -> Unit {
    val context = LocalContext.current
    val intent = remember { Intent(context, ConnectionService::class.java) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        context.startForegroundService(intent)
    }
    return {
        if (engine.background.value) context.stopService(intent)
        else if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else context.startForegroundService(intent)
    }
}

@Composable fun WakeWhileShown() {
    val activity = checkNotNull(LocalActivity.current)
    DisposableEffect(activity) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

@Composable fun expiry(end: Long): Int {
    var seconds by remember(end) { mutableIntStateOf(((end - SystemClock.elapsedRealtime()) / 1000).toInt().coerceAtLeast(0)) }
    LaunchedEffect(end) {
        while (seconds > 0) {
            delay(1000)
            seconds = ((end - SystemClock.elapsedRealtime()) / 1000).toInt().coerceAtLeast(0)
        }
    }
    return seconds
}

@Composable fun QRCode(address: String, window: PairingWindow, modifier: Modifier) {
    if (address.isEmpty()) return
    val image by produceState<Bitmap?>(null, address, window) {
        value = withContext(Dispatchers.Default) {
            val qr = Invitation(Endpoint(address), LocalIdentity.instance.pin, window.ticket).qr()
            val matrix = QRCodeWriter().encode(qr, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 4))
            val pixels = IntArray(matrix.width * matrix.height) {
                if (matrix[it % matrix.width, it / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
            Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        }
    }
    val bmp = image
    if (bmp == null) Box(modifier.background(Color.White))
    else Image(bmp.asImageBitmap(), t(S.scan_target), modifier, filterQuality = FilterQuality.None)
}

fun Context.openNetworkSettings() {
    val actions = listOf("com.google.android.clockwork.settings.connectivity.wifi.ADD_NETWORK_SETTINGS",
        android.provider.Settings.ACTION_WIFI_SETTINGS, android.provider.Settings.ACTION_SETTINGS)
    for (action in actions) {
        if (runCatching { startActivity(Intent(action)) }.isSuccess) return
    }
}

fun Context.openPackage(appId: String) {
    val intent = packageManager.getLeanbackLaunchIntentForPackage(appId) ?: packageManager.getLaunchIntentForPackage(appId)
    runCatching { startActivity(intent ?: Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        android.net.Uri.parse("package:$appId"))) }
}

@Composable fun installAccess(engine: ReceiverEngine): () -> Unit {
    val activity = checkNotNull(LocalActivity.current)
    return {
        if (!activity.requestInstallAccess()) engine.error.value = Issue.NO_INSTALLER
    }
}

class LocalRepoEditor(val engine: ReceiverEngine) {
    var url by mutableStateOf("")
    var pin by mutableStateOf("")
    var found by mutableStateOf<Repo?>(null)
    var loading by mutableStateOf(false)
    fun verify() {
        val raw = url
        val supplied = pin
        if (loading) return
        engine.scope.launch {
            loading = true
            runCatching {
                val (base, embedded) = Repo.address(raw)
                val external = Repo.normalizedPin(supplied)
                require(embedded.isEmpty() || external.isEmpty() || external == embedded) { Issue.BAD_PIN.name }
                val fingerprint = external.ifBlank { embedded }
                val entry = withContext(Dispatchers.IO) { engine.catalog.store.inspect(base, fingerprint) }
                if (url == raw && pin == supplied) {
                    found = Repo(base, entry.fingerprint, java.net.URI(base).host).validated()
                }
            }.onFailure { engine.error.value = it.issue(Issue.INDEX) }
            loading = false
        }
    }
}
