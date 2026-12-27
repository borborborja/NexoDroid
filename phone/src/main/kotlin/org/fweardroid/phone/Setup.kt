package org.fweardroid.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.journeyapps.barcodescanner.BarcodeView
import com.journeyapps.barcodescanner.CameraPreview
import com.journeyapps.barcodescanner.DefaultDecoderFactory
import kotlinx.coroutines.*
import org.fweardroid.core.*
import org.fweardroid.shared.*
import org.fweardroid.shared.R.string as S

enum class Step { CHOOSE, PREPARE, ADB, INSTALL, DIRECT, SCAN, MANUAL }

@Composable fun SetupScreen(vm: PhoneModel, step: Step, platform: Platform, advance: (Step) -> Unit, select: (Platform) -> Unit) {
    var pair by rememberSaveable { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var manualAddress by rememberSaveable { mutableStateOf("") }
    var grant by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var detected by remember(step) { mutableStateOf<List<Endpoint>>(emptyList()) }
    DisposableEffect(step) {
        val discovery = if (step == Step.ADB || step == Step.INSTALL) {
            discover(context, if (step == Step.ADB) "_adb-tls-pairing._tcp." else "_adb-tls-connect._tcp.") { _, endpoint ->
                scope.launch {
                    if (step == Step.ADB || endpoint.host == pair.substringBefore(':')) {
                        detected = (detected + endpoint).distinct().take(6)
                    }
                }
            }
        } else null
        onDispose { discovery?.close() }
    }
    LaunchedEffect(step) {
        code = ""
        if (step == Step.INSTALL) address = pair.substringBefore(':') + ":"
        if (step == Step.DIRECT) address = ""
    }
    key(step) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (step in listOf(Step.PREPARE, Step.ADB, Step.INSTALL, Step.DIRECT)) {
                val index = if (step == Step.PREPARE) 1 else if (step == Step.ADB) 2 else 3
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    repeat(3) { i -> Box(Modifier.weight(1f).height(5.dp).clip(CircleShape)
                        .background(if (i < index) colors.primary else colors.surfaceContainerHighest)) }
                }
            }
            when (step) {
                Step.CHOOSE -> {
                    Surface(color = Forest, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                        DeviceArt(Modifier.height(166.dp).padding(10.dp))
                    }
                    SectionTitle(t(S.new_device))
                    SmallText(t(S.new_note))
                    Column(Modifier.clip(MaterialTheme.shapes.large).background(colors.surfaceContainer).padding(7.dp)) {
                        Platform.entries.forEach { type ->
                            OptionRow(type.icon, type.label, t(if (type == Platform.TV) S.tv else S.watch)) {
                                select(type); advance(Step.PREPARE)
                            }
                        }
                    }
                    SectionTitle(t(S.existing))
                    OptionRow(Icons.Rounded.QrCodeScanner, t(S.scan), t(S.scan_hint)) { advance(Step.SCAN) }
                    TextButton({ advance(Step.MANUAL) }) { Text(t(S.manual)) }
                }
                Step.PREPARE -> {
                    Text(t(S.prepare), style = MaterialTheme.typography.headlineSmall)
                    listOf(S.wifi_step, if (platform == Platform.WEAR) S.wear_step else S.tv_step, S.debug_step)
                        .forEachIndexed { index, text ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Box(Modifier.size(32.dp).clip(CircleShape).background(colors.secondaryContainer),
                                    contentAlignment = Alignment.Center) {
                                    Text((index + 1).toString(), color = colors.onSecondaryContainer, fontWeight = FontWeight.SemiBold)
                                }
                                Text(t(text))
                            }
                        }
                    Notice(t(S.adb_warning))
                    ActionButton(t(S.pair_wifi)) { advance(Step.ADB) }
                    TextButton({ advance(Step.DIRECT) }, Modifier.align(Alignment.CenterHorizontally)) { Text(t(S.direct_adb)) }
                }
                Step.ADB -> {
                    Text(t(S.pair_wifi), style = MaterialTheme.typography.headlineSmall)
                    Text(t(S.pair_instructions))
                    Input(pair, { pair = it.trim() }, t(S.pair_address), KeyboardType.Ascii, "192.168.1.25:37173")
                    Endpoints(detected) { pair = it }
                    CodeInput(code, t(S.pair_code)) { code = it }
                    ActionButton(t(S.pair_adb), code.length == 6 && ':' in pair) { vm.adbPair(pair, code) }
                }
                Step.DIRECT, Step.INSTALL -> {
                    Text(t(S.install_link), style = MaterialTheme.typography.headlineSmall)
                    Text(t(if (step == Step.DIRECT) S.legacy_help else S.connection_help))
                    Input(address, { address = it.trim() }, t(S.connect_address), KeyboardType.Ascii, "192.168.1.25:38761")
                    Endpoints(detected) { address = it }
                    if (platform == Platform.WEAR) {
                        Row(Modifier.fillMaxWidth().clickable { grant = !grant }, verticalAlignment = Alignment.CenterVertically) {
                            Text(t(S.grant), Modifier.weight(1f), fontWeight = FontWeight.Medium)
                            Switch(grant, { grant = it })
                        }
                        SmallText(t(S.grant_note))
                    }
                    val valid = address.isNotBlank() && (step == Step.DIRECT || ':' in address && address != pair && !address.endsWith(':'))
                    ActionButton(t(S.install_link), valid) { vm.bootstrap(platform, address, grant) }
                }
                Step.SCAN -> Scanner(vm, t(S.scan_hint), onCode = { vm.pair(qr = it) }) { advance(Step.MANUAL) }
                Step.MANUAL -> {
                    Text(t(S.manual), style = MaterialTheme.typography.headlineSmall)
                    SmallText(t(S.scan_hint) + " " + t(S.ip_hint))
                    Input(manualAddress, { manualAddress = it.trim() }, t(S.connect_address), KeyboardType.Ascii, "192.168.1.25:$LINK_PORT")
                    CodeInput(code, t(S.manual_code)) { code = it }
                    ActionButton(t(S.link), code.length == 6 && manualAddress.isNotBlank()) {
                        vm.pair(address = manualAddress, manual = code)
                    }
                }
            }
        }
    }
}

@Composable fun ActionButton(title: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled) { Text(title) }
}

@Composable private fun Endpoints(values: List<Endpoint>, onSelect: (String) -> Unit) {
    if (values.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { endpoint -> AssistChip({ onSelect(endpoint.toString()) }, { Text(endpoint.toString()) },
            leadingIcon = { Icon(Icons.Rounded.Wifi, null, Modifier.size(18.dp)) }) }
    }
}

@Composable private fun CodeInput(code: String, label: String, change: (String) -> Unit) {
    Input(code, { text -> change(text.filter { it.isDigit() }.take(6).map { it.digitToInt() }.joinToString("")) },
        label, KeyboardType.NumberPassword, "000000")
}

@Composable fun Scanner(vm: PhoneModel, hint: String, manualLabel: Int = S.manual,
                        onCode: (String) -> Unit, manual: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        requested = true
    }
    val handleCode by rememberUpdatedState(onCode)
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val value = withContext(Dispatchers.IO) { runCatching { decodeImage(context, uri) }.getOrNull() }
            if (value != null) handleCode(value) else vm.error.value = Issue.NEW_QR
        }
    }
    val busy by vm.busy.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (hasCamera && !granted && !requested) ask.launch(Manifest.permission.CAMERA) }
    Text(t(S.scan), style = MaterialTheme.typography.headlineSmall)
    SmallText(hint)
    if (hasCamera && granted && !cameraError && busy == null && error == null) {
        val scanner = remember {
            BarcodeView(context).apply {
                decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
                addStateListener(object : CameraPreview.StateListener {
                    override fun previewSized() = Unit
                    override fun previewStarted() = Unit
                    override fun previewStopped() = Unit
                    override fun cameraClosed() = Unit
                    override fun cameraError(e: Exception) { cameraError = true }
                })
                decodeSingle { result -> handleCode(result.text) }
            }
        }
        DisposableEffect(owner, scanner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> scanner.resume()
                    Lifecycle.Event.ON_PAUSE -> scanner.pause()
                    else -> Unit
                }
            }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer); scanner.pause() }
        }
        AndroidView(factory = { scanner }, modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(32.dp)))
    } else if (!hasCamera || !granted && requested || cameraError) {
        Notice(t(S.err_no_camera))
        if (hasCamera) TextButton({
            cameraError = false
            if (!granted) ask.launch(Manifest.permission.CAMERA)
        }) { Text(t(if (granted) S.try_again else S.allow)) }
    }
    OutlinedButton({ photo.launch(arrayOf("image/*")) }, Modifier.fillMaxWidth()) { Text(t(S.scan_image)) }
    TextButton(manual, Modifier.fillMaxWidth()) { Text(t(manualLabel)) }
}

private fun decodeImage(context: Context, uri: Uri): String {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    require(options.outWidth > 0 && options.outHeight > 0)
    options.inJustDecodeBounds = false
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > 1800) {
        options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
    }
    val bitmap = requireNotNull(context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) })
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
    bitmap.recycle()
    return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
}
