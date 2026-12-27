package org.fweardroid.phone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.IntentCompat
import kotlinx.coroutines.launch
import org.fweardroid.core.*
import org.fweardroid.shared.*
import org.fweardroid.shared.R.string as S
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val vm by viewModels<PhoneModel>()
    override fun attachBaseContext(base: Context) {
        val tag = if (Build.VERSION.SDK_INT < 33) base.selectedLanguage() else ""
        if (tag.isBlank()) return super.attachBaseContext(base)
        val locale = Locale.forLanguageTag(tag)
        super.attachBaseContext(base.localized(locale))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) acceptShare(intent)
        vm.catalog.selectLanguage(resources.configuration.locales[0])
        val prefs = getSharedPreferences("ui", MODE_PRIVATE)
        val selected = prefs.getInt("theme", 0)
        setContent {
            var theme by rememberSaveable { mutableIntStateOf(selected) }
            val dark = if (theme == 0) isSystemInDarkTheme() else theme == 2
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.DKGRAY)
                enableEdgeToEdge(style, style)
            }
            NexoTheme(dark) {
                Phone(vm, theme, onTheme = {
                    prefs.edit().putInt("theme", it).apply()
                    theme = it
                }, onLanguage = {
                    chooseLanguage(it)
                    if (Build.VERSION.SDK_INT < 33) recreate()
                })
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        acceptShare(intent)
    }

    private fun acceptShare(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        // Never open a file from another app until the user has chosen the destination.
        val uri = runCatching {
            require(intent.type == "application/vnd.android.package-archive")
            require((intent.clipData?.itemCount ?: 0) <= 1)
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: intent.clipData?.getItemAt(0)?.uri
        }.getOrNull()
        vm.share(uri)
    }
    override fun onStart() { super.onStart(); vm.resume() }
    override fun onStop() { vm.pause(); super.onStop() }
}

enum class Tab(val title: Int, val icon: ImageVector) {
    EXPLORE(S.explore, Icons.Rounded.Explore),
    APPS(S.apps, Icons.Rounded.Apps),
    DEVICES(S.devices, Icons.Rounded.Devices),
    REPOS(S.repos, Icons.Rounded.Dns)
}

enum class Page { HOME, SETUP, DETAILS, SETTINGS, REPO, LICENSES }

@Composable
private fun Phone(vm: PhoneModel, theme: Int, onTheme: (Int) -> Unit, onLanguage: (String) -> Unit) {
    val dest by vm.destination.collectAsStateWithLifecycle()
    val library by vm.catalog.library.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val compare by vm.comparison.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val sharedFile by vm.sharedFile.collectAsStateWithLifecycle()
    val issue by vm.error.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.EXPLORE) }
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    var detail by rememberSaveable { mutableStateOf("") }
    var detailSource by rememberSaveable { mutableStateOf("") }
    var platform by rememberSaveable { mutableStateOf(Platform.WEAR) }
    var setup by rememberSaveable { mutableStateOf(Step.CHOOSE) }
    var menu by remember { mutableStateOf(false) }
    var success by remember { mutableStateOf(false) }
    var query by rememberSaveable(dest.selected, dest.preview) { mutableStateOf("") }
    val exploreScroll = rememberSaveable(dest.selected, dest.preview, query, dest.filters, saver = LazyListState.Saver) {
        LazyListState()
    }
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val notifications = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::choose) }
    val linkDevice = {
        setup = Step.CHOOSE
        platform = dest.target.platform
        page = Page.SETUP
    }
    val sendApk = {
        if (dest.link == null) linkDevice() else launcher.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream"))
    }
    val details: (Listing) -> Unit = { detail = it.app.id; detailSource = it.repo.key; page = Page.DETAILS }
    val openInstall: (Listing) -> Unit = { if (dest.link == null) linkDevice() else vm.choose(it) }
    val back = {
        when {
            page == Page.SETUP && setup != Step.CHOOSE -> setup = when (setup) {
                Step.CHOOSE, Step.PREPARE, Step.SCAN -> Step.CHOOSE
                Step.MANUAL -> Step.SCAN
                Step.ADB, Step.DIRECT -> Step.PREPARE
                Step.INSTALL -> Step.ADB
            }
            page == Page.LICENSES -> page = Page.SETTINGS
            page != Page.HOME -> {
                vm.found.value = null
                page = Page.HOME
            }
            tab == Tab.EXPLORE && query.isNotEmpty() -> query = ""
            else -> tab = Tab.EXPLORE
        }
    }
    BackHandler(enabled = page != Page.HOME || tab != Tab.EXPLORE || query.isNotEmpty()) { back() }
    LaunchedEffect(tab, page) {
        vm.deviceListVisible(page == Page.HOME && tab == Tab.DEVICES)
        if (page == Page.REPO) snackbar.currentSnackbarData?.dismiss()
    }
    LaunchedEffect(vm, resources) {
        vm.events.collect { event ->
            val message = when (event) {
                PhoneModel.Event.PAIRED_ADB -> { setup = Step.INSTALL; null }
                PhoneModel.Event.LINKED -> {
                    success = setup == Step.INSTALL || setup == Step.DIRECT
                    page = Page.HOME
                    tab = Tab.EXPLORE
                    if (!success) S.linked else null
                }
                PhoneModel.Event.SENT -> { page = Page.HOME; tab = Tab.APPS; S.sent }
                PhoneModel.Event.REPOS -> { page = Page.HOME; S.repo_saved }
                PhoneModel.Event.REMOVED -> S.unlinked
                // The editor already displays the receiver's current state above
                // its confirmation button. A snackbar would cover that button.
                PhoneModel.Event.SYNCED -> if (page == Page.REPO) null else S.synced
            }
            if (message != null) notifications.launch { snackbar.showSnackbar(resources.getString(message)) }
        }
    }
    val selected = if (page == Page.DETAILS) library.catalog.find(detail, detailSource) else null
    Scaffold(
        modifier = Modifier.imePadding(), containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (page == Page.HOME) NavigationBar(containerColor = colors.surfaceContainer, tonalElevation = 0.dp) {
                Tab.entries.forEach { item ->
                    NavigationBarItem(selected = tab == item, onClick = { tab = item },
                        icon = {
                            if (item == Tab.APPS && dest.link != null && library.updates.isNotEmpty()) {
                                BadgedBox(badge = { Badge { Text(library.updates.size.toString()) } }) { Icon(item.icon, null) }
                            } else Icon(item.icon, null)
                        }, label = {
                            Text(t(item.title), maxLines = 2, textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis, fontSize = 12.sp, lineHeight = 14.sp)
                        })
                }
            } else Spacer(Modifier.navigationBarsPadding())
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                if (page == Page.HOME) {
                    Row(Modifier.fillMaxWidth().padding(start = 19.dp, end = 7.dp).heightIn(min = 66.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (tab == Tab.EXPLORE) {
                            Mark(36.dp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(when (tab) {
                            Tab.EXPLORE -> t(S.app_name)
                            Tab.REPOS -> t(S.repositories)
                            else -> t(tab.title)
                        }, Modifier.weight(1f), fontSize = if (tab == Tab.EXPLORE) 23.sp else 26.sp,
                            letterSpacing = (-0.65).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton({ vm.synchronize() }) { Icon(Icons.Rounded.Sync, t(S.refresh)) }
                        IconButton({ page = Page.SETTINGS }) { Icon(Icons.Rounded.Settings, t(S.settings)) }
                    }
                    if (dest.link != null && tab != Tab.DEVICES) {
                        DeviceBar(dest, { menu = true }, sendApk)
                    }
                    library.loading?.let { ProgressLine(it) }
                    if (library.errors.isNotEmpty() && tab != Tab.REPOS) {
                        Text(t(library.errors.values.first().label()), style = MaterialTheme.typography.bodySmall,
                            color = colors.error, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                    }
                    when (tab) {
                        Tab.EXPLORE -> ExploreScreen(dest, library, vm, exploreScroll, query, { query = it },
                            linkDevice, details, openInstall)
                        Tab.APPS -> AppsScreen(dest, library, linkDevice, sendApk, details, openInstall, vm.catalog::complete)
                        Tab.DEVICES -> DeviceScreen(dest, vm, linkDevice, sendApk, onSelect = { vm.select(it); tab = Tab.EXPLORE })
                        Tab.REPOS -> ReposScreen(dest, library, vm, linkDevice, { page = Page.REPO }) { repo ->
                            query = ""
                            vm.filter(Filters(repo = repo.key, all = true))
                            tab = Tab.EXPLORE
                        }
                    }
                } else {
                    val heading = when (page) {
                        Page.SETUP -> if (setup in listOf(Step.CHOOSE, Step.SCAN, Step.MANUAL)) t(S.connect) else t(S.setup, platform.label)
                        Page.DETAILS -> t(S.details)
                        Page.SETTINGS -> t(S.settings)
                        Page.LICENSES -> t(S.licenses)
                        Page.REPO -> t(S.add_repo)
                        else -> ""
                    }
                    SubHeader(heading, back)
                    when (page) {
                        Page.DETAILS -> if (selected != null) DetailScreen(selected, dest) { openInstall(selected) }
                            else if (library.ready) EmptyBlock(Icons.Rounded.SearchOff, t(S.no_results))
                        Page.REPO -> key(dest.selected) { RepoEditor(dest, vm) }
                        Page.SETTINGS -> SettingsScreen(theme, onTheme, onLanguage) { page = Page.LICENSES }
                        Page.LICENSES -> LicenseReader(close = { page = Page.SETTINGS })
                        Page.SETUP -> SetupScreen(vm, setup, platform, { setup = it }, { platform = it })
                        Page.HOME -> Unit
                    }
                }
            }
        }
    }
    val incoming = sharedFile
    if (incoming != null && page != Page.SETUP && !success && busy == null) {
        DevicePicker(dest, { vm.sharedFile.value = null }, { link ->
            vm.sharedFile.value = null
            menu = false
            page = Page.HOME
            tab = Tab.APPS
            vm.select(link)
            vm.choose(incoming)
        }, { menu = false; linkDevice() }, sending = true)
    } else if (menu) DevicePicker(dest, { menu = false }, {
        vm.select(it); menu = false
    }, { menu = false; linkDevice() })
    val progress = busy
    val comparison = compare
    if (progress != null) {
        AlertDialog(onDismissRequest = {}, title = { Text(if (comparison != null) t(S.compare) else progress.text()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (comparison != null) {
                        Text(comparison.prettyPin(), fontSize = 38.sp, letterSpacing = 4.sp, color = colors.primary,
                            fontWeight = FontWeight.Bold)
                        SmallText(t(S.compare_phone))
                    }
                    ProgressLine(progress)
                    progress.fraction?.let { SmallText("${(it * 100).toInt()} %") }
                }
            }, confirmButton = {
                if (progress.stage == Stage.LINK && setup in listOf(Step.MANUAL, Step.SCAN)) {
                    TextButton(vm::cancelPair) { Text(t(S.cancel)) }
                } else if (progress.stage == Stage.DOWNLOAD || progress.stage == Stage.SEND && progress.fraction != 1f) {
                    TextButton(vm::cancelTransfer) { Text(t(S.cancel)) }
                }
            })
    } else selection?.let { choice -> SendDialog(choice, dest, vm) }
    if (success) AlertDialog(onDismissRequest = { success = false }, icon = { Icon(Icons.Rounded.CheckCircle, null) },
        title = { Text(t(S.linked)) }, text = { Text(t(S.turn_off)) },
        confirmButton = { Button({ success = false }) { Text(t(S.done)) } })
    ProblemDialog(issue) { vm.error.value = null }
}

@Composable fun SubHeader(heading: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, t(S.back)) }
        Spacer(Modifier.width(6.dp))
        Text(heading, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
    }
}

@Composable fun DeviceBar(dest: Destination, switch: () -> Unit, send: () -> Unit) {
    Row(Modifier.padding(start = 16.dp, end = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(CircleShape).background(colors.secondaryContainer).clickable(onClick = switch)
            .padding(horizontal = 15.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(dest.target.platform.icon, null, Modifier.size(21.dp), tint = colors.onSecondaryContainer)
            Text(dest.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = colors.onSecondaryContainer)
            StatusDot(dest.connected)
            Icon(Icons.Rounded.ExpandMore, t(S.select_device), tint = colors.onSecondaryContainer)
        }
        FilledTonalIconButton(send, enabled = dest.connected) { Icon(Icons.Rounded.UploadFile, t(S.install_apk)) }
    }
}

@Composable fun EmptyBlock(icon: ImageVector, text: String, extra: String = "") {
    Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, Modifier.size(42.dp), tint = colors.primary)
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (extra.isNotEmpty()) SmallText(extra)
    }
}
