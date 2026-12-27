package org.fweardroid.receiver

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.*
import org.fweardroid.core.*
import org.fweardroid.shared.*
import org.fweardroid.shared.R.string as S

@Composable fun ReceiverScreen(engine: ReceiverEngine) {
    NexoTheme(true) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) { Watch(engine) }
    }
}

@Composable private fun Watch(engine: ReceiverEngine) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(Screen.STORE) }
    var prior by rememberSaveable { mutableStateOf(Screen.STORE) }
    var id by rememberSaveable { mutableStateOf("") }
    var detailSource by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var manual by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf("") }
    val config by engine.config.collectAsStateWithLifecycle()
    var selectedRepo by rememberSaveable { mutableStateOf("") }
    var removingRepo by remember { mutableStateOf(false) }
    val managed = config.sources.repos.firstOrNull { it.key == selectedRepo }
    val repos = config.sources.repos
    val alternatives = remember(repos) { config.sources.alternatives(engine.platform) }
    var reviewOption by remember(alternatives) { mutableStateOf<Repo?>(null) }
    val option = reviewOption
    fun saveRepos(next: List<Repo>) {
        engine.localSources(config.sources, next)
        selectedRepo = ""
        removingRepo = false
    }
    LaunchedEffect(managed) { if (managed == null) { selectedRepo = ""; removingRepo = false } }
    val device by engine.inventory.collectAsStateWithLifecycle()
    val progress by engine.progress.collectAsStateWithLifecycle()
    val prompt by engine.prompt.collectAsStateWithLifecycle()
    val invitation by engine.window.collectAsStateWithLifecycle()
    val waiting by engine.waitingForNetwork.collectAsStateWithLifecycle()
    val address by engine.address.collectAsStateWithLifecycle()
    val review by engine.review.collectAsStateWithLifecycle()
    val error by engine.error.collectAsStateWithLifecycle()
    val library by engine.catalog.library.collectAsStateWithLifecycle()
    val options = engine.currentSearch(screen, repos)
    val all = options.all
    val keep by engine.background.collectAsStateWithLifecycle()
    val receipt = engine.receipt.collectAsStateWithLifecycle().value.visibleNotice()
    val toggle = connectionToggle(engine)
    val access = installAccess(engine)
    val showDetail: (Listing) -> Unit = {
        id = it.app.id; detailSource = it.repo.key; prior = screen; screen = Screen.DETAILS
    }
    val back = {
        when {
            error != null -> engine.error.value = null
            prompt != null || invitation != null || waiting -> engine.dismissPairing()
            progress?.stage == Stage.DOWNLOAD -> engine.cancelDownload()
            review != null -> engine.decline()
            removingRepo -> removingRepo = false
            option != null -> reviewOption = null
            managed != null -> selectedRepo = ""
            confirmRemove.isNotBlank() -> confirmRemove = ""
            screen == Screen.DETAILS -> screen = prior
            screen == Screen.SEARCH && options.source != null -> screen = Screen.REPOS
            screen == Screen.REPO_ADD -> screen = Screen.REPOS
            else -> screen = Screen.STORE
        }
    }
    BackHandler(screen != Screen.STORE || prompt != null || invitation != null || waiting || review != null || error != null) { back() }
    val loading = progress
    val question = prompt
    val window = invitation
    val pending = review
    val permissions = permissionLabels(pending?.apk?.permissions.orEmpty())
    val warning = error
    when {
        warning != null -> WristList("error") {
            item { Icon(Icons.Rounded.Info, null, tint = Lime) }
            item { Label(t(warning.label())) }
            item { Chip(t(S.close), Icons.Rounded.Close, primary = true) { engine.error.value = null } }
        }
        question != null -> {
            WakeWhileShown()
            WristList("pin") {
                item { Label(t(S.compare), primary = true) }
                item { Pin(question.request.pin) }
                item { Label(t(S.compare_target, question.request.phone.name)) }
                item { Chip(t(S.allow), Icons.Rounded.Check, primary = true) { question.response.complete(true) } }
                item { Chip(t(S.decline), Icons.Rounded.Close) { question.response.complete(false) } }
            }
        }
        waiting || window != null && address == null -> {
            WakeWhileShown()
            WristList("network") {
                item { Label(t(S.stage_connect), primary = true) }
                item { Label(t(S.wifi_step)) }
                item { Chip(t(S.grant_settings), Icons.Rounded.Wifi) { context.openNetworkSettings() } }
                item { Chip(t(S.cancel), Icons.Rounded.Close) { engine.dismissPairing() } }
            }
        }
        window != null -> {
            WakeWhileShown()
            val seconds = expiry(window.expires)
            if (seconds <= 0 || manual) WristList("manual") {
                if (seconds <= 0) {
                    item { Label(t(S.expired)) }
                    item { Chip(t(S.try_again), Icons.Rounded.Refresh, true) { manual = false; engine.invite() } }
                } else {
                    item { Label(t(S.manual_code), primary = true) }
                    item { Pin(window.manualCode) }
                    item { Label("${address.orEmpty()}:$LINK_PORT".ltr()) }
                    item { Label(t(S.expires, seconds)) }
                    item { Chip(t(S.show_qr), Icons.Rounded.QrCode) { manual = false } }
                }
                item { Chip(t(S.close), Icons.Rounded.Close) { engine.dismissPairing() } }
            } else BoxWithConstraints(Modifier.fillMaxSize()) {
                QRCode(address.orEmpty(), window, Modifier.size(maxWidth * .665f).align(Alignment.Center))
                Text(seconds.toString(), Modifier.align(Alignment.TopCenter).padding(top = 5.dp), color = Mint, fontSize = 12.sp)
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.56f).height(maxHeight * .17f)
                    .clip(CircleShape).clickable { manual = true }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Dialpad, t(S.manual), Modifier.size(21.dp), tint = Mint)
                }
            }
        }
        loading != null -> {
            WakeWhileShown()
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text(loading.text(), Modifier.fillMaxWidth(), color = Mint, textAlign = TextAlign.Center,
                    fontSize = 14.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(9.dp))
                ProgressLine(loading)
                loading.fraction?.let { Label("${(it * 100).toInt()} %") }
                if (loading.stage == Stage.DOWNLOAD) {
                    Chip(t(S.cancel), Icons.Rounded.Close, onClick = engine::cancelDownload)
                }
            }
        }
        pending != null && receipt?.outcome == Outcome.INSTALLING -> WristList("waiting") {
            item { Label(t(S.pending_install), primary = true) }
            item { CircularProgressIndicator(Modifier.size(30.dp)) }
        }
        pending != null -> WristList(pending.apk.hash) {
            val apk = pending.apk
            val alternative = pending.alternative(library.catalog, Platform.WEAR)
            item { Label(t(S.review), primary = true) }
            item { Label(apk.app.name, large = true) }
            item { Label(if (apk.dedicated) t(S.for_device, Platform.WEAR.label) else t(S.generic_apk), primary = true) }
            if (!apk.dedicated) item { Label(t(S.mobile_warning, Platform.WEAR.label)) }
            item { Label(apk.versionLabel(device) + "\n" + bytes(apk.file.length())) }
            item { Label(pending.repository.ifBlank { t(S.local_apk) }) }
            if (pending.from.isNotBlank()) item { Label(t(S.from_phone, pending.from)) }
            if (!pending.officialSource) item { Label(t(S.external_source), primary = true) }
            if (pending.warnings.isNotEmpty()) item { Label(warningText(pending.warnings), primary = true) }
            if (alternative != null) {
                item { Label(alternative.repo.title + " · " + alternative.info()) }
                item { Chip(t(S.use_variant, Platform.WEAR.label), Icons.Rounded.Watch, true) {
                    engine.useAlternative(pending, alternative)
                } }
            } else if (!device.canInstall) {
                item { Label(t(S.permission_help)) }
                item { Chip(t(S.grant_settings), Icons.Rounded.Settings, true, onClick = access) }
            }
            if (apk.dedicated) item { Chip(t(S.install), Icons.Rounded.FileDownload, true) { engine.install(pending) } }
            item { Chip(t(S.decline), Icons.Rounded.Close, !apk.dedicated && alternative == null) { engine.decline() } }
            if (!apk.dedicated && alternative == null) item {
                Chip(t(S.install_anyway), Icons.Rounded.WarningAmber) { engine.install(pending) }
            }
            item { Label(apk.app.id) }
            item { Label(t(S.signer), primary = true) }
            item { Label(apk.app.signer.chunked(8).joinToString(" ").ltr()) }
            item { Label(t(S.file_sha), primary = true) }
            item { Label(apk.hash.chunked(8).joinToString(" ").ltr()) }
            if (apk.permissions.isNotEmpty()) {
                item { Label(t(S.permissions), primary = true) }
                permissions.forEach { permission -> item { Label(permission) } }
            }
        }
        option != null -> WristList(option.key) {
            item { Label(option.title, large = true) }
            item { Label(option.url.ltr()) }
            item { Label(t(S.external_source), primary = true) }
            item { Label(t(S.repo_trust)) }
            item { Label(t(S.fingerprint), primary = true) }
            item { Label(option.pin.chunked(8).joinToString(" ").ltr()) }
            item { Chip(t(S.enable), Icons.Rounded.PowerSettingsNew, true) {
                reviewOption = null
                saveRepos(repos + option.copy(enabled = true))
            } }
            item { Chip(t(S.cancel), Icons.Rounded.Close) { reviewOption = null } }
        }
        managed != null && removingRepo -> WristList("remove-repository") {
            item { Label(t(S.remove_repo, managed.title)) }
            item { Chip(t(S.cancel), Icons.Rounded.Close, true) { removingRepo = false } }
            item { Chip(t(S.remove), Icons.Rounded.DeleteOutline) { saveRepos(repos - managed) } }
        }
        managed != null -> WristList(managed.key) {
            item { Label(managed.title, large = true) }
            item { Label(managed.url.ltr()) }
            library.errors[managed.key]?.let { issue -> item { Label(t(issue.label())) } }
            library.dates[managed.key]?.let { date -> item { Label(t(S.checked, shortDate(date))) } }
            if (managed.enabled) item {
                Chip(t(S.explore), Icons.Rounded.Explore, true) {
                    selectedRepo = ""
                    query = ""
                    engine.searchOptions.value = SearchOptions(source = managed)
                    screen = Screen.SEARCH
                }
            }
            item {
                Chip(t(if (managed.enabled) S.disable else S.enable), Icons.Rounded.PowerSettingsNew, !managed.enabled) {
                    saveRepos(repos.map { if (it == managed) it.copy(enabled = !it.enabled) else it })
                }
            }
            if (managed != repos.firstOrNull()) item {
                Chip(t(S.priority), Icons.Rounded.VerticalAlignTop) { saveRepos(listOf(managed) + (repos - managed)) }
            }
            item { Chip(t(S.remove), Icons.Rounded.DeleteOutline) { removingRepo = true } }
            item { Label(t(S.fingerprint), primary = true) }
            item { Label(managed.pin.chunked(8).joinToString(" ").ltr()) }
            item { Chip(t(S.back), Icons.AutoMirrored.Rounded.ArrowBack) { selectedRepo = "" } }
        }
        else -> key(screen) {
            when (screen) {
                Screen.STORE -> WristList("main") {
                    item { Label(t(S.app_name), large = true) }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Bubble(Icons.Rounded.Search, t(S.search), true) { screen = Screen.SEARCH }
                            Bubble(Icons.Rounded.SystemUpdateAlt, t(S.apps), badge = library.updates.size) { screen = Screen.APPS }
                            Bubble(Icons.Rounded.Phonelink, t(S.phones)) { screen = Screen.PHONES }
                        }
                    }
                    val sync = library.loading
                    if (sync != null) item { ProgressLine(sync) }
                    if (library.errors.isNotEmpty()) item { Label(t(library.errors.values.first().label())) }
                    val native = library.rows.filter { it.support(Platform.WEAR) == Support.NATIVE }
                    val more = library.rows.filter { it.support(Platform.WEAR) == Support.SUGGESTED }
                    appItems(native, showDetail)
                    if (library.ready && native.isEmpty() && more.isEmpty()) item { Label(t(S.empty_catalog)) }
                    item { Chip(t(S.updates), Icons.Rounded.Update, count = library.updates.size) { screen = Screen.APPS } }
                    item { Chip(t(S.repositories), Icons.Rounded.Dns) { screen = Screen.REPOS } }
                    item { Chip(t(S.refresh), Icons.Rounded.Refresh) { engine.catalog.reload() } }
                    if (more.isNotEmpty()) {
                        item { Label(t(S.suggested), primary = true) }
                        item { Label(t(S.untested)) }
                        appItems(more, showDetail)
                    }
                }
                Screen.SEARCH -> {
                    val catalog = library.catalog.forSource(options.key)
                    val results = remember(query, catalog, options) {
                        catalog.browse(query, Platform.WEAR, all, options.key)
                    }
                    WristList("search") {
                        if (options.source == null) item { Label(t(S.search), primary = true) }
                        else item {
                            Chip(options.source.title, Icons.Rounded.Close) { engine.searchOptions.value = SearchOptions() }
                        }
                        item { WristInput(query, t(S.search_hint)) { query = it } }
                        item { Chip(t(S.all_apps), if (all) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked) {
                            engine.searchOptions.value = options.copy(all = !all)
                        } }
                        if (all) item { Label(t(S.all_note)) }
                        library.loading?.let { item { ProgressLine(it) } }
                        if (results.isEmpty() && library.ready) item { Label(t(S.no_results)) }
                        appItems(results, showDetail)
                    }
                }
                Screen.DETAILS -> {
                    val row = library.catalog.find(id, detailSource)
                    WristList(id) {
                        if (row == null) item { Label(t(S.no_results)) }
                        else {
                            item { AppIcon(row, 43.dp) }
                            item { Label(row.app.name, large = true) }
                            item { Label(if (row.variant == Platform.WEAR) t(S.for_device, Platform.WEAR.label)
                                else t(S.generic_apk), primary = true) }
                            item { Label(if (row.hasUpdate) row.versionLabel() + "\n" + bytes(row.release.file.bytes) else row.info()) }
                            if (row.variant == null) item { Label(t(S.mobile_warning, Platform.WEAR.label)) }
                            if (row.variantTooOld) item { Label(t(S.err_downgrade)) }
                            if (!row.repo.usesOfficialKey) item { Label(t(S.external_source), primary = true) }
                            if (row.installed == null || row.hasUpdate) item {
                                Chip(row.actionLabel(), Icons.Rounded.FileDownload, true) { engine.download(row) }
                            }
                            if (row.installed != null) item { Chip(t(S.open), Icons.AutoMirrored.Rounded.OpenInNew, true) { context.openPackage(id) } }
                            if (receipt?.packageId == id && receipt.outcome == Outcome.INSTALLED &&
                                row.installed != null && !row.hasUpdate) item { Label(t(S.success)) }
                            item { Label(row.app.summary) }
                            item { Label(row.repo.title + " · " + row.app.license, primary = true) }
                            if (row.release.warnings.isNotEmpty()) item { Label(warningText(row.release.warnings)) }
                            item { Label(row.app.id) }
                        }
                        item { Chip(t(S.back), Icons.AutoMirrored.Rounded.Undo, onClick = back) }
                    }
                }
                Screen.APPS -> WristList("apps") {
                    item { Label(t(S.updates), large = true) }
                    if (config.sources.repos.none { it.enabled }) item { Label(t(S.no_repos_note)) }
                    else if (library.noUpdates(device))
                        item { Label(t(S.no_updates)) }
                    if (library.missingApps(device) && library.loading == null)
                        item { Chip(t(S.full_index), Icons.Rounded.CloudDownload) { engine.catalog.complete() } }
                    appItems(library.updates, showDetail)
                    item { Chip(t(S.refresh), Icons.Rounded.Sync) { engine.refreshInventory(); engine.catalog.reload() } }
                    item { Label(t(S.installed), primary = true) }
                    if (device.installed.isEmpty()) item { Label(t(S.no_installed)) }
                    items(device.installed.size) { i ->
                        val app = device.installed[i]
                        val row = library.rows.firstOrNull { it.app.id == app.id }
                        if (row != null) AppChip(row) { showDetail(row) }
                        else Chip(app.name, Icons.Rounded.Apps) { context.openPackage(app.id) }
                    }
                }
                Screen.PHONES -> WristList("phones") {
                    item { Label(t(S.phones), large = true) }
                    item { Chip(t(S.add_phone), Icons.Rounded.QrCode, true) { manual = false; engine.invite() } }
                    if (config.controllers.isEmpty()) item { Label(t(S.no_phones)) }
                    items(config.controllers.size) { i ->
                        val phone = config.controllers[i]
                        if (confirmRemove == phone.pin) {
                            Chip(t(S.unlink_question, phone.name + " · " + phone.pin.take(6)), Icons.Rounded.LinkOff, true) {
                                engine.forget(phone.pin); confirmRemove = ""
                            }
                        } else Chip(phone.name + " · " + phone.pin.take(6), Icons.Rounded.Smartphone) { confirmRemove = phone.pin }
                    }
                    item { Chip(t(S.keep_connected), if (keep) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        onClick = toggle) }
                    item { Label(t(S.background_note)) }
                    item { Label(address?.let { "$it:$LINK_PORT".ltr() } ?: t(S.offline)) }
                    if (address == null) item { Chip(t(S.grant_settings), Icons.Rounded.Wifi) { context.openNetworkSettings() } }
                    item { Chip(t(S.grant), Icons.Rounded.Settings, onClick = access) }
                }
                Screen.REPOS -> WristList("repos") {
                    item { Label(t(S.repositories), large = true) }
                    items(repos.size) { i ->
                        val repo = repos[i]
                        Chip(repo.title, if (repo.enabled) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked) {
                            selectedRepo = repo.key
                        }
                    }
                    if (repos.none { it.enabled }) item { Label(t(S.no_repos)) }
                    item { Chip(t(S.add_repo), Icons.Rounded.Add) { screen = Screen.REPO_ADD } }
                    if (repos.none { it.url == Repo.OFFICIAL.url }) item {
                        Chip(t(S.restore), Icons.Rounded.Dns) { saveRepos(repos + Repo.OFFICIAL) }
                    }
                    item { Chip(t(S.refresh), Icons.Rounded.Sync) { engine.catalog.reload() } }
                    if (alternatives.isNotEmpty()) {
                        item { Label(t(S.alternatives), primary = true) }
                        item { Label(t(S.alternatives_hint)) }
                        items(alternatives.size) { i ->
                            val repo = alternatives[i]
                            Chip(repo.title, Icons.Rounded.RadioButtonUnchecked) { reviewOption = repo }
                        }
                    }
                    item { Label(t(S.privacy)) }
                    item { Label(t(S.credits)) }
                    item { Chip(t(S.licenses), Icons.Rounded.Description) { screen = Screen.LICENSES } }
                }
                Screen.REPO_ADD -> {
                    val editor = remember { LocalRepoEditor(engine) }
                    WristList("add") {
                        item { Label(t(S.add_repo), primary = true) }
                        item { WristInput(editor.url, t(S.address)) { editor.url = it; editor.found = null } }
                        item { WristInput(editor.pin, t(S.fingerprint_hint)) { editor.pin = it; editor.found = null } }
                        if (editor.found == null) item { Chip(t(S.verify), Icons.Rounded.Verified, true) { editor.verify() } }
                        if (editor.loading) item { CircularProgressIndicator(Modifier.size(24.dp)) }
                        editor.found?.let { repo ->
                            if (!repo.usesOfficialKey) item { Label(t(S.external_source), primary = true) }
                            item { Label(t(S.repo_trust)) }
                            item { Label(repo.pin.chunked(8).joinToString(" ").ltr()) }
                            item { Chip(t(S.trust), Icons.Rounded.Add, true) {
                                saveRepos(repos + repo); screen = Screen.REPOS
                            } }
                        }
                    }
                }
                Screen.LICENSES -> LicenseReader(Platform.WEAR) { screen = Screen.REPOS }
            }
        }
    }
}

@Composable private fun WristList(key: String, items: ScalingLazyListScope.() -> Unit) {
    key(key) {
        ScalingLazyColumn(Modifier.fillMaxSize(), state = rememberScalingLazyListState(initialCenterItemIndex = 0),
            contentPadding = PaddingValues(start = 11.dp, end = 11.dp, top = 23.dp, bottom = 36.dp),
            autoCentering = null, verticalArrangement = Arrangement.spacedBy(6.dp),
            scalingParams = ScalingLazyColumnDefaults.scalingParams(edgeScale = .77f, edgeAlpha = .45f),
            content = items)
    }
}

@Composable private fun Label(text: String, primary: Boolean = false, large: Boolean = false) {
    Text(text, Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 2.dp),
        color = if (primary) Mint else if (large) Color.White else colors.onSurfaceVariant,
        fontWeight = if (large || primary) FontWeight.SemiBold else FontWeight.Normal,
        fontSize = if (large) 18.sp else 14.sp, lineHeight = if (large) 21.sp else 17.sp, textAlign = TextAlign.Center)
}

@Composable private fun Pin(pin: String) {
    Text(pin.prettyPin(), color = Lime, fontSize = 29.sp, fontWeight = FontWeight.Bold)
}

@Composable private fun Bubble(icon: ImageVector, label: String, main: Boolean = false, badge: Int = 0, onClick: () -> Unit) {
    Box(Modifier.size(46.dp)) {
        Box(Modifier.matchParentSize().clip(CircleShape).background(if (main) Lime else colors.primaryContainer)
            .clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, if (badge > 0) "$label · $badge" else label, tint = if (main) Forest else Mint)
        }
        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp)
            .size(10.dp).background(Lime, CircleShape))
    }
}

@Composable private fun Chip(text: String, icon: ImageVector, primary: Boolean = false, count: Int = 0, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(if (primary) Lime else colors.surfaceContainerHigh)
        .clickable(onClick = onClick).heightIn(min = 49.dp).padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (primary) Forest else Mint)
        Text(if (count > 0) "$text · $count" else text, fontSize = 14.sp, lineHeight = 16.sp,
            color = if (primary) Forest else Color.White, fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

private fun ScalingLazyListScope.appItems(rows: List<Listing>, show: (Listing) -> Unit) {
    items(rows.size) { i -> AppChip(rows[i]) { show(rows[i]) } }
}

@Composable private fun AppChip(row: Listing, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(29.dp)).background(colors.surfaceContainer)
        .clickable(onClick = click).heightIn(min = 54.dp).padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(row, 33.dp)
        Column(Modifier.weight(1f)) {
            Text(row.app.name, fontSize = if (row.app.name.length > 12 && ' ' !in row.app.name) 12.sp else 14.sp,
                lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            Text(when {
                row.hasUpdate -> row.actionLabel()
                row.variant == null || row.variantTooOld -> t(S.generic_apk)
                row.installed != null -> t(S.up_to_date)
                else -> Platform.WEAR.label + " · " + bytes(row.release.file.bytes)
            }, color = if (row.variant == null) Lime else Mint, fontSize = 12.sp, lineHeight = 15.sp)
        }
    }
}

@Composable private fun WristInput(value: String, hint: String, update: (String) -> Unit) {
    val focus = LocalFocusManager.current
    BasicTextField(value, update, modifier = Modifier.fillMaxWidth().clip(CircleShape).background(colors.primaryContainer)
        .padding(horizontal = 14.dp, vertical = 14.dp), singleLine = true,
        cursorBrush = SolidColor(Lime), textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        decorationBox = { input -> Box { if (value.isBlank()) Text(hint, fontSize = 13.sp, color = Mint, maxLines = 1); input() } })
}
