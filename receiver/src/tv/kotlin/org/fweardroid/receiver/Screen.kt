package org.fweardroid.receiver

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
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
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import org.fweardroid.core.*
import org.fweardroid.shared.*
import org.fweardroid.shared.R.string as S

@Composable fun ReceiverScreen(engine: ReceiverEngine) {
    NexoTheme(true) {
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF16362E), Color(0xFF0C1412),
                Color(0xFF0F1715)))).padding(horizontal = 34.dp, vertical = 23.dp)) { Television(engine) }
        }
    }
}

@Composable private fun Television(engine: ReceiverEngine) {
    var page by rememberSaveable { mutableStateOf(Screen.STORE) }
    var prior by rememberSaveable { mutableStateOf(Screen.STORE) }
    var selected by rememberSaveable { mutableStateOf("") }
    var detailSource by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var remove by remember { mutableStateOf<Controller?>(null) }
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
    val review by engine.review.collectAsStateWithLifecycle()
    val receipt = engine.receipt.collectAsStateWithLifecycle().value.visibleNotice()
    val library by engine.catalog.library.collectAsStateWithLifecycle()
    val loading by engine.progress.collectAsStateWithLifecycle()
    val invitation by engine.window.collectAsStateWithLifecycle()
    val waiting by engine.waitingForNetwork.collectAsStateWithLifecycle()
    val address by engine.address.collectAsStateWithLifecycle()
    val error by engine.error.collectAsStateWithLifecycle()
    val prompt by engine.prompt.collectAsStateWithLifecycle()
    val keep by engine.background.collectAsStateWithLifecycle()
    val options = engine.currentSearch(page, repos)
    val all = options.all
    val context = LocalContext.current
    val changeConnection = connectionToggle(engine)
    val installAccess = installAccess(engine)
    val show: (Listing) -> Unit = {
        selected = it.app.id; detailSource = it.repo.key; prior = page; page = Screen.DETAILS
    }
    BackHandler(page != Screen.STORE || prompt != null || invitation != null || waiting || review != null || remove != null || error != null) {
        when {
            error != null -> engine.error.value = null
            prompt != null || invitation != null || waiting -> engine.dismissPairing()
            loading?.stage == Stage.DOWNLOAD -> engine.cancelDownload()
            review != null -> engine.decline()
            removingRepo -> removingRepo = false
            option != null -> reviewOption = null
            managed != null -> selectedRepo = ""
            remove != null -> remove = null
            page == Screen.DETAILS -> page = prior
            page == Screen.SEARCH && options.source != null -> page = Screen.REPOS
            page == Screen.REPO_ADD -> page = Screen.REPOS
            else -> page = Screen.STORE
        }
    }
    val progress = loading
    val question = prompt
    val window = invitation
    val pending = review
    val toRemove = remove
    val warning = error
    when {
        warning != null -> CenterPanel {
            Heading(t(warning.label()))
            TvButton(t(S.close), Icons.Rounded.Close, auto = true) { engine.error.value = null }
        }
        question != null -> {
            WakeWhileShown()
            CenterPanel {
                Heading(t(S.compare))
                Text(question.request.pin.prettyPin(), color = Lime, fontSize = 62.sp, letterSpacing = 6.sp,
                    fontWeight = FontWeight.Bold)
                Text(t(S.compare_target, question.request.phone.name), fontSize = 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TvButton(t(S.allow), Icons.Rounded.Check, auto = true) { question.response.complete(true) }
                    TvButton(t(S.decline), Icons.Rounded.Close) { question.response.complete(false) }
                }
            }
        }
        waiting || window != null && address == null -> {
            CenterPanel {
                Heading(t(S.stage_connect))
                Text(t(S.wifi_step))
                TvButton(t(S.cancel), Icons.Rounded.Close, auto = true) { engine.dismissPairing() }
            }
        }
        window != null -> {
            WakeWhileShown()
            val seconds = expiry(window.expires)
            Row(Modifier.fillMaxSize().padding(28.dp), horizontalArrangement = Arrangement.spacedBy(46.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (seconds > 0) QRCode(address.orEmpty(), window, Modifier.fillMaxHeight(.82f).aspectRatio(1f)
                    .clip(RoundedCornerShape(22.dp)))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(15.dp)) {
                    Heading(t(S.add_phone))
                    if (seconds > 0) {
                        Text(t(S.scan_target), fontSize = 19.sp)
                        Text(t(S.expires, seconds), color = Mint)
                        SectionTitle(t(S.manual_code))
                        Text(window.manualCode.prettyPin(), fontSize = 36.sp, fontWeight = FontWeight.Bold, color = Lime)
                        Text("${address.orEmpty()}:$LINK_PORT".ltr(), fontSize = 18.sp)
                        TvButton(t(S.close), Icons.Rounded.Close, auto = true) { engine.dismissPairing() }
                    } else {
                        Text(t(S.expired))
                        TvButton(t(S.try_again), Icons.Rounded.Refresh, auto = true) { engine.invite() }
                    }
                }
            }
        }
        progress != null -> CenterPanel {
            WakeWhileShown()
            Heading(progress.text())
            ProgressLine(progress)
            if (progress.stage == Stage.DOWNLOAD) {
                TvButton(t(S.cancel), Icons.Rounded.Close, auto = true, click = engine::cancelDownload)
            }
            progress.fraction?.let { Text("${(it * 100).toInt()} %") }
        }
        pending != null && receipt?.outcome == Outcome.INSTALLING -> CenterPanel {
            Heading(t(S.pending_install))
            LinearProgressIndicator()
        }
        pending != null -> CenterPanel(compact = true) {
            val archive = pending.apk
            val alternative = pending.alternative(library.catalog, Platform.TV)
            Column(Modifier.focusable(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                SmallText(t(S.review))
                Heading(archive.app.name)
                Text(if (archive.dedicated) t(S.for_device, Platform.TV.label) else t(S.generic_apk),
                    color = Mint, fontWeight = FontWeight.SemiBold)
                if (!archive.dedicated) Text(t(S.mobile_warning, Platform.TV.label), color = Lime)
                Text(archive.app.id + " · " + archive.versionLabel(device) + " · " + bytes(archive.file.length()))
                Text(pending.repository.ifBlank { t(S.local_apk) } +
                    if (pending.from.isBlank()) "" else " · " + t(S.from_phone, pending.from))
            }
            if (!pending.officialSource) Text(t(S.external_source), color = Lime)
            if (pending.warnings.isNotEmpty()) Text(warningText(pending.warnings), Modifier.focusable(), color = Mint)
            if (alternative != null) Text(alternative.repo.title + " · " + alternative.info())
            else if (!device.canInstall) Text(t(S.permission_help))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (alternative != null) TvButton(t(S.use_variant, Platform.TV.label), Icons.Rounded.Tv, auto = true) {
                    engine.useAlternative(pending, alternative)
                } else if (!device.canInstall) TvButton(t(S.grant_settings), Icons.Rounded.Settings, auto = true, click = installAccess)
                if (archive.dedicated) TvButton(t(S.install), Icons.Rounded.Download, auto = device.canInstall) { engine.install(pending) }
                TvButton(t(S.decline), Icons.Rounded.Close, auto = device.canInstall && !archive.dedicated && alternative == null) { engine.decline() }
                if (!archive.dedicated && alternative == null) {
                    TvButton(t(S.install_anyway), Icons.Rounded.WarningAmber) { engine.install(pending) }
                }
            }
            SmallText(t(S.signer) + " · " + archive.app.signer.chunked(8).joinToString(" ").ltr())
            SmallText(t(S.file_sha) + " · " + archive.hash.chunked(8).joinToString(" ").ltr(), Modifier.focusable())
            if (archive.permissions.isNotEmpty()) SmallText(permissionLabels(archive.permissions).joinToString(" · "), Modifier.focusable())
        }
        option != null -> CenterPanel {
            Heading(option.title)
            Text(option.url.ltr(), color = Mint)
            Text(t(S.external_source), color = Lime)
            SmallText(t(S.repo_trust))
            SmallText(t(S.fingerprint) + " · " + option.pin.chunked(8).joinToString(" ").ltr())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(t(S.cancel), Icons.Rounded.Close, auto = true) { reviewOption = null }
                TvButton(t(S.enable), Icons.Rounded.PowerSettingsNew) {
                    reviewOption = null
                    saveRepos(repos + option.copy(enabled = true))
                }
            }
        }
        managed != null && removingRepo -> CenterPanel {
            Heading(t(S.remove_repo, managed.title))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(t(S.cancel), Icons.Rounded.Close, auto = true) { removingRepo = false }
                TvButton(t(S.remove), Icons.Rounded.DeleteOutline) { saveRepos(repos - managed) }
            }
        }
        managed != null -> CenterPanel {
            Heading(managed.title)
            Text(managed.url.ltr(), color = Mint)
            SmallText(t(S.fingerprint) + " · " + managed.pin.chunked(8).joinToString(" ").ltr())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (managed.enabled) TvButton(t(S.explore), Icons.Rounded.Explore, auto = true) {
                    selectedRepo = ""
                    query = ""
                    engine.searchOptions.value = SearchOptions(source = managed)
                    page = Screen.SEARCH
                }
                TvButton(t(if (managed.enabled) S.disable else S.enable), Icons.Rounded.PowerSettingsNew, auto = !managed.enabled) {
                    saveRepos(repos.map { if (it == managed) it.copy(enabled = !it.enabled) else it })
                }
                if (managed != repos.firstOrNull()) TvButton(t(S.priority), Icons.Rounded.VerticalAlignTop) {
                    saveRepos(listOf(managed) + (repos - managed))
                }
                TvButton(t(S.remove), Icons.Rounded.DeleteOutline) { removingRepo = true }
            }
        }
        toRemove != null -> CenterPanel {
            Heading(t(S.unlink_question, toRemove.name + " · " + toRemove.pin.take(6)))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(t(S.cancel), Icons.Rounded.Close, auto = true) { remove = null }
                TvButton(t(S.unlink), Icons.Rounded.LinkOff) { engine.forget(toRemove.pin); remove = null }
            }
        }
        else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.width(191.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.padding(top = 5.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Mark(36.dp)
                    Text(t(S.app_name), fontWeight = FontWeight.Bold, fontSize = 21.sp, letterSpacing = (-.6).sp)
                }
                RailAction(Screen.STORE, t(S.explore), Icons.Rounded.Explore, page) { page = it }
                RailAction(Screen.SEARCH, t(S.search), Icons.Rounded.Search, page) { page = it }
                RailAction(Screen.APPS, t(S.apps) + if (library.updates.isEmpty()) "" else " · " + library.updates.size,
                    Icons.Rounded.Apps, page) { page = it }
                RailAction(Screen.REPOS, t(S.repositories), Icons.Rounded.Dns, page) { page = it }
                RailAction(Screen.PHONES, t(S.phones), Icons.Rounded.Smartphone, page) { page = it }
                Spacer(Modifier.height(12.dp))
                TvButton(t(S.refresh), Icons.Rounded.Sync, Modifier.fillMaxWidth()) { engine.refreshInventory(); engine.catalog.reload() }
                library.loading?.let {
                    SmallText(it.text())
                    ProgressLine(it)
                }
                if (library.errors.isNotEmpty()) Text(t(library.errors.values.first().label()), color = colors.error, fontSize = 14.sp)
            }
            key(page) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    when (page) {
                        Screen.STORE, Screen.SEARCH -> {
                            if (page == Screen.SEARCH) {
                                Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(query, { query = it }, Modifier.weight(1f), placeholder = { Text(t(S.search_hint)) },
                                        leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true)
                                    TvButton(t(S.all_apps), if (all) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked) {
                                        engine.searchOptions.value = options.copy(all = !all)
                                    }
                                }
                                if (options.source != null) {
                                    TvButton(options.source.title, Icons.Rounded.Close, Modifier.padding(bottom = 10.dp)) {
                                        engine.searchOptions.value = SearchOptions()
                                    }
                                }
                            }
                            val search = page == Screen.SEARCH
                            val catalog = if (search) library.catalog.forSource(options.key) else library.rows
                            val rows = remember(catalog, query, page, options) {
                                if (search) catalog.browse(query, Platform.TV, all, options.key)
                                else catalog.browse("", Platform.TV, all = false)
                            }
                            TvStore(rows, library.ready, search, all, show)
                        }
                        Screen.DETAILS -> {
                            val row = library.catalog.find(selected, detailSource)
                            if (row != null) DetailPanel(row, receipt, engine)
                            else if (library.ready) SmallText(t(S.no_results))
                        }
                        Screen.PHONES -> {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                item { Heading(t(S.phones)) }
                                item {
                                    TvButton(t(S.add_phone), Icons.Rounded.QrCode, auto = true) { engine.invite() }
                                }
                                if (config.controllers.isEmpty()) item { SmallText(t(S.no_phones)) }
                                items(config.controllers) { phone ->
                                    TvButton(phone.name + " · " + phone.pin.take(6) + "   " + t(S.unlink), Icons.Rounded.LinkOff) {
                                        remove = phone
                                    }
                                }
                                item { TvButton(t(S.keep_connected), if (keep) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, click = changeConnection) }
                                item { SmallText(t(S.background_note)) }
                                item { Text(address?.let { "$it:$LINK_PORT".ltr() } ?: t(S.offline), color = Mint) }
                                item { TvButton(t(S.grant), Icons.Rounded.Settings, click = installAccess) }
                                item { SmallText(t(S.privacy)) }
                                item { SmallText(t(S.credits)) }
                                item { TvButton(t(S.licenses), Icons.Rounded.Description) { page = Screen.LICENSES } }
                            }
                        }
                        Screen.REPOS -> {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                                item { Heading(t(S.repositories)) }
                                if (repos.none { it.enabled }) item { SmallText(t(S.no_repos)) }
                                items(repos, key = { it.key }) { repo ->
                                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        TvButton(repo.title, if (repo.enabled) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked) {
                                            selectedRepo = repo.key
                                        }
                                        SmallText(repo.url.ltr())
                                        library.errors[repo.key]?.let { Text(t(it.label()), color = colors.error) }
                                        library.dates[repo.key]?.let { Text(t(S.checked, shortDate(it)), color = Mint) }
                                    }
                                }
                                if (repos.none { it.url == Repo.OFFICIAL.url }) item {
                                    TvButton(t(S.restore), Icons.Rounded.Dns) { saveRepos(repos + Repo.OFFICIAL) }
                                }
                                item { TvButton(t(S.add_repo), Icons.Rounded.Add) { page = Screen.REPO_ADD } }
                                if (alternatives.isNotEmpty()) {
                                    item { Heading(t(S.alternatives)) }
                                    item { SmallText(t(S.alternatives_hint)) }
                                    items(alternatives, key = { "option-" + it.key }) { repo ->
                                        TvButton(repo.title, Icons.Rounded.RadioButtonUnchecked) { reviewOption = repo }
                                    }
                                }
                            }
                        }
                        Screen.REPO_ADD -> {
                            val editor = remember { LocalRepoEditor(engine) }
                            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Heading(t(S.add_repo))
                                SmallText(t(S.repo_help))
                                OutlinedTextField(editor.url, { editor.url = it; editor.found = null }, Modifier.fillMaxWidth(),
                                    label = { Text(t(S.address)) }, singleLine = true)
                                OutlinedTextField(editor.pin, { editor.pin = it; editor.found = null }, Modifier.fillMaxWidth(),
                                    label = { Text(t(S.fingerprint_hint)) }, singleLine = true)
                                if (editor.found == null) TvButton(t(S.verify), Icons.Rounded.Verified) { editor.verify() }
                                if (editor.loading) LinearProgressIndicator()
                                editor.found?.let { repo ->
                                    if (!repo.usesOfficialKey) Text(t(S.external_source), color = Lime)
                                    SmallText(t(S.repo_trust))
                                    Text(repo.pin.chunked(8).joinToString(" ").ltr())
                                    TvButton(t(S.trust), Icons.Rounded.Add) { saveRepos(repos + repo); page = Screen.REPOS }
                                }
                            }
                        }
                        Screen.APPS -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            item { Heading(t(S.updates)) }
                            if (config.sources.repos.none { it.enabled }) item { SmallText(t(S.no_repos_note)) }
                            else if (library.noUpdates(device))
                                item { SmallText(t(S.no_updates)) }
                            if (library.missingApps(device) && library.loading == null) {
                                item { SmallText(t(S.full_note)) }
                                item { TvButton(t(S.full_index), Icons.Rounded.CloudDownload) { engine.catalog.complete() } }
                            }
                            items(library.updates) { row ->
                                val variant = when {
                                    row.changesVariant -> row.actionLabel()
                                    row.variant == null -> t(S.generic_apk)
                                    else -> Platform.TV.label
                                }
                                TvButton(row.app.name + " · " + variant + " · " + row.versionLabel(), Icons.Rounded.Update) { show(row) }
                            }
                            item { Heading(t(S.installed)) }
                            if (device.installed.isEmpty()) item { SmallText(t(S.no_installed)) }
                            items(device.installed) { app ->
                                val row = library.rows.firstOrNull { it.app.id == app.id }
                                val variant = if (app.dedicated == true) Platform.TV.label else t(S.generic_apk)
                                TvButton(app.name + " · " + variant + " · " + app.version, Icons.Rounded.Apps) {
                                    if (row != null) show(row) else context.openPackage(app.id)
                                }
                            }
                        }
                        Screen.LICENSES -> LicenseReader(Platform.TV) { page = Screen.PHONES }
                    }
                }
            }
        }
    }
}

@Composable private fun TvStore(rows: List<Listing>, ready: Boolean, search: Boolean, all: Boolean, open: (Listing) -> Unit) {
    val native = remember(rows) { rows.filter { it.support(Platform.TV) == Support.NATIVE } }
    val more = remember(rows) { rows.filter { it.support(Platform.TV) != Support.NATIVE } }
    val hero = native.firstOrNull()
    val grid = rememberLazyGridState()
    LazyVerticalGrid(GridCells.Adaptive(182.dp), Modifier.fillMaxSize(), state = grid,
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!search) item(span = { GridItemSpan(maxLineSpan) }) { Heading(t(S.for_device, "Android TV")) }
        if (search && all) item(span = { GridItemSpan(maxLineSpan) }) { SmallText(t(S.all_note)) }
        if (rows.isEmpty() && ready) item(span = { GridItemSpan(maxLineSpan) }) {
            SmallText(t(if (search) S.no_results else S.empty_catalog))
        }
        if (hero != null && !search) item(span = { GridItemSpan(maxLineSpan) }) {
            TvHero(hero) { open(hero) }
        }
        items(if (search) native else native.drop(1), key = { it.app.id }) { row -> Tile(row) { open(row) } }
        if (more.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(t(if (search && all) S.all_apps else S.suggested), fontSize = 23.sp, fontWeight = FontWeight.Medium)
                SmallText(t(S.untested))
            }
        }
        items(more, key = { it.app.id }) { row -> Tile(row) { open(row) } }
    }
}

@Composable private fun TvHero(row: Listing, click: () -> Unit) {
    var focus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(25.dp)
    Box(Modifier.fillMaxWidth().height(158.dp).onFocusChanged { focus = it.hasFocus }.clip(shape)
        .background(Forest).border(if (focus) 3.dp else 0.dp, if (focus) Lime else Color.Transparent, shape)
        .clickable(onClick = click)) {
        val shot = row.app.shots(Platform.TV).firstOrNull()
        if (shot != null) AsyncImage(verifiedImage(row.repo, shot), null,
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.56f), contentScale = ContentScale.Crop)
        else DeviceArt(Modifier.fillMaxHeight().width(217.dp).align(Alignment.CenterEnd))
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Forest, .45f to Forest, 1f to Color.Transparent)))
        Row(Modifier.align(Alignment.CenterStart).padding(20.dp).fillMaxWidth(.7f),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            AppIcon(row, 74.dp)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(row.app.name, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(row.app.summary, fontSize = 16.sp, lineHeight = 19.sp, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(row.info(), color = Lime, fontSize = 14.sp)
            }
        }
    }
}

@Composable private fun Tile(row: Listing, click: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus }.clip(shape)
        .background(if (focused) Lime else Color(0xFF23302D)).clickable(onClick = click).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppIcon(row, 40.dp)
            Text(row.app.name, Modifier.weight(1f), fontSize = 17.sp, lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold, color = if (focused) Forest else Color.White, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
        }
        Text(when {
            row.hasUpdate -> row.actionLabel()
            row.variant == null || row.variantTooOld -> t(S.generic_apk)
            row.installed != null -> t(S.up_to_date)
            else -> row.info()
        },
            color = if (focused) Forest else Mint, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable private fun DetailPanel(row: Listing, receipt: Receipt?, engine: ReceiverEngine) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            AppIcon(row, 68.dp)
            Column { Heading(row.app.name); SmallText(row.app.id) }
        }
        Text(row.app.summary, fontSize = 19.sp)
        Text(row.repo.title + "   ·   " + row.info() + "   ·   " + row.app.license, color = Mint)
        if (!row.repo.usesOfficialKey) Text(t(S.external_source), color = Lime)
        if (row.variant == null) Text(t(S.mobile_warning, Platform.TV.label), color = Lime)
        else Text(t(S.for_device, Platform.TV.label), color = Mint)
        if (row.variantTooOld) Text(t(S.err_downgrade), color = Lime)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (row.installed == null || row.hasUpdate) TvButton(row.actionLabel(),
                Icons.Rounded.Download, auto = true) { engine.download(row) }
            if (row.installed != null) TvButton(t(S.open), Icons.Rounded.Apps, auto = !row.hasUpdate) { context.openPackage(row.app.id) }
        }
        if (receipt?.packageId == row.app.id && receipt.outcome == Outcome.INSTALLED &&
            row.installed != null && !row.hasUpdate) Text(t(S.success), color = Mint)
        if (row.release.warnings.isNotEmpty()) SmallText(t(S.warnings) + " · " + warningText(row.release.warnings))
        val shots = row.app.shots(Platform.TV)
        if (shots.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(shots) {
                var focus by remember { mutableStateOf(false) }
                AsyncImage(verifiedImage(row.repo, it), t(S.screenshots),
                    Modifier.height(158.dp).aspectRatio(16/9f).clip(MaterialTheme.shapes.medium)
                        .onFocusChanged { state -> focus = state.hasFocus }.border(2.dp, if (focus) Mint else Color.Transparent,
                            MaterialTheme.shapes.medium).focusable(), contentScale = ContentScale.Crop)
            }
        }
        if (row.app.description.isNotBlank()) Text(row.app.description, Modifier.focusable(), style = MaterialTheme.typography.bodyMedium)
        Text(t(S.file_sha) + " · " + row.release.file.hash.chunked(8).joinToString(" ").ltr(), Modifier.focusable(), color = Mint)
    }
}

@Composable private fun RailAction(tab: Screen, label: String, icon: ImageVector, active: Screen, go: (Screen) -> Unit) {
    TvButton(label, icon, Modifier.fillMaxWidth(), active == tab, tab == Screen.STORE) { go(tab) }
}

@Composable private fun TvButton(label: String, icon: ImageVector, modifier: Modifier = Modifier,
                                selected: Boolean = false, auto: Boolean = false, click: () -> Unit) {
    var focus by remember { mutableStateOf(false) }
    val request = remember { FocusRequester() }
    LaunchedEffect(auto) { if (auto) request.requestFocus() }
    val ink = if (focus) Forest else if (selected) Lime else colors.onSurface
    Row(modifier.focusRequester(request).onFocusChanged { focus = it.hasFocus }
        .clip(CircleShape).background(if (focus) Lime else if (selected) colors.primaryContainer else Color(0x662B4038))
        .clickable(onClick = click).heightIn(min = 49.dp).padding(horizontal = 15.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Icon(icon, null, Modifier.size(22.dp), tint = ink)
        Text(label, color = ink, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable private fun Heading(title: String) {
    Text(title, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-.6).sp, fontWeight = FontWeight.SemiBold)
}

@Composable private fun CenterPanel(compact: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 690.dp).clip(RoundedCornerShape(30.dp)).background(colors.surfaceContainer)
            .verticalScroll(rememberScrollState()).padding(if (compact) 24.dp else 34.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 11.dp else 17.dp), content = content)
    }
}
