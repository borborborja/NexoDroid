package org.fweardroid.phone

import androidx.compose.foundation.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.fweardroid.core.*
import org.fweardroid.shared.*
import org.fweardroid.shared.R.string as S
import java.util.Locale

@Composable fun AppsScreen(dest: Destination, library: Library, connect: () -> Unit, pick: () -> Unit,
                           details: (Listing) -> Unit, install: (Listing) -> Unit, checkAll: () -> Unit) {
    val link = dest.link
    if (link == null) {
        LinkCard(connect)
        SmallText(t(S.independent), Modifier.padding(22.dp))
        return
    }
    val installed = dest.target.installed
    val known = remember(library.rows) { library.rows.associateBy { it.app.id } }
    val receipt = link.state.receipt.visibleNotice()?.takeUnless { event ->
        event.outcome == Outcome.INSTALLED && event.packageId != dest.target.platform.packageId &&
            (installed.none { it.id == event.packageId } || known[event.packageId]?.hasUpdate == true)
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
        if (!dest.connected) item {
            SmallText(t(S.open_target), Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
        }
        if (receipt != null) item {
            val result = when (receipt.outcome) {
                Outcome.INSTALLED -> t(S.success)
                Outcome.REVIEW -> t(S.review_wait, dest.title)
                Outcome.FAILED -> t((Issue.entries.find { it.name == receipt.message } ?: Issue.INSTALL_FAILED).label())
                Outcome.DECLINED -> t(S.err_cancelled)
                Outcome.INSTALLING -> t(S.stage_install)
            }
            val app = installed.firstOrNull { it.id == receipt.packageId }
            val title = when {
                receipt.packageId == dest.target.platform.packageId -> t(S.app_name)
                receipt.outcome == Outcome.INSTALLED && app != null -> listOfNotNull(app.name,
                    app.dedicated?.let { if (it) dest.target.platform.label else t(S.generic_apk) },
                    app.version.ltr()).joinToString(" · ")
                else -> receipt.packageId.ltr()
            }
            Box(Modifier.padding(16.dp)) { Notice(result + "\n" + title) }
        }
        item {
            ListHeading(t(S.updates), library.updates.size)
            if (dest.sources.repos.none { it.enabled }) {
                SmallText(t(S.no_repos_note), Modifier.padding(horizontal = 20.dp))
            } else if (library.noUpdates(dest.target)) {
                SmallText(t(S.no_updates), Modifier.padding(horizontal = 20.dp))
            }
        }
        appRows(library.updates, dest, details, install)
        if (library.missingApps(dest.target)) item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                SmallText(t(S.full_note))
                TextButton(checkAll, enabled = library.loading == null) { Text(t(S.full_index)) }
            }
        }
        item {
            ListHeading(t(S.installed), installed.size)
            if (installed.isEmpty()) SmallText(t(S.no_installed), Modifier.padding(horizontal = 20.dp))
        }
        items(installed, key = { "local:" + it.id }) { app ->
            val row = known[app.id]
            Row(Modifier.fillMaxWidth().clickable(enabled = row != null) { row?.let(details) }
                .padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                AppIcon(row, 46.dp, app.name)
                Column(Modifier.weight(1f)) {
                    Text(app.name, fontWeight = FontWeight.Medium)
                    app.dedicated?.let { dedicated ->
                        Text(if (dedicated) dest.target.platform.label else t(S.generic_apk),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (dedicated) colors.primary else colors.onSurfaceVariant)
                    }
                    val matching = row?.takeIf { !it.changesVariant && !it.variantTooOld }
                    SmallText(app.version + " · " + (matching?.repo?.title ?: app.id), lines = 2)
                }
                if (row?.hasUpdate == true) Icon(Icons.Rounded.Update, t(S.update), tint = colors.primary)
            }
        }
        item {
            Surface(Modifier.padding(16.dp).fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = colors.surfaceContainer) {
                Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle(t(S.install_apk))
                    SmallText(t(S.apk_note))
                    Button(pick, enabled = dest.connected) {
                        Icon(Icons.Rounded.UploadFile, null); Spacer(Modifier.width(8.dp)); Text(t(S.choose_apk))
                    }
                }
            }
        }
    }
}

@Composable fun SendDialog(choice: Selection, dest: Destination, library: Library, vm: PhoneModel) {
    val local = choice.archive
    val row = choice.row
    val hash = row?.release?.file?.hash ?: local!!.hash
    val platform = dest.target.platform
    val dedicated = choice.dedicated(platform)
    val alternative = remember(choice, library.catalog, platform) { choice.alternative(library, platform) }
    var allowGeneric by remember(choice, alternative) { mutableStateOf(false) }
    AlertDialog(onDismissRequest = vm::discardSelection,
        title = { Text(t(S.send_to, dest.title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(remember(choice) { ScrollState(0) }), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val id = row?.app?.id ?: local!!.app.id
                val title = if (choice.companionUpdate) t(S.app_name) else row?.app?.name ?: local!!.app.name.takeUnless { it == id }
                    ?: dest.target.installed.firstOrNull { it.id == id }?.name ?: id
                Text(title, style = if (title == id) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                if (title != id) SmallText(id.ltr())
                if (!dest.connected) Notice(t(S.open_target))
                VariantNotice(platform, dedicated)
                Text((row?.repo?.title ?: t(S.local_apk)) + " · " + (row?.versionLabel() ?: local!!.versionLabel(dest.target)) +
                    " · " + bytes(row?.release?.file?.bytes ?: local!!.file.length()))
                if (alternative != null) {
                    Surface(shape = MaterialTheme.shapes.medium, color = colors.primaryContainer) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(platform.icon, null)
                            Column {
                                Text(t(S.for_device, platform.label), style = MaterialTheme.typography.titleSmall)
                                Text(alternative.repo.title + " · " + alternative.info(), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                } else if (!dedicated) {
                    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                        .toggleable(allowGeneric, role = Role.Checkbox, onValueChange = { allowGeneric = it }),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Checkbox(allowGeneric, onCheckedChange = null, modifier = Modifier.padding(10.dp))
                        Text(t(S.send_anyway), Modifier.weight(1f).padding(vertical = 12.dp))
                    }
                }
                if (choice.companionUpdate) Notice(t(S.companion_note))
                else if (row?.repo?.usesOfficialKey != true) Notice(t(S.external_source))
                if (row?.release?.warnings?.isNotEmpty() == true) SmallText(warningText(row.release.warnings))
                Fingerprint(t(S.file_sha), hash)
                if (local != null) {
                    Fingerprint(t(S.signer), local.app.signer)
                    if (local.permissions.isNotEmpty()) {
                        SectionTitle(t(S.permissions))
                        SmallText(permissionLabels(local.permissions).joinToString("\n") { "• $it" })
                    }
                }
            }
        }, confirmButton = {
            val connected = dest.connected && dest.selected == choice.pin
            if (alternative != null) {
                Button({ vm.choose(alternative) }, enabled = connected) {
                    Text(t(S.use_variant, platform.label))
                }
            } else Button({ vm.send(choice, allowGeneric) }, enabled = connected && (dedicated || allowGeneric)) {
                Text(when {
                    choice.companionUpdate -> t(S.update)
                    row?.hasUpdate == true && !row.changesVariant -> t(S.update)
                    else -> t(S.send)
                })
            }
        }, dismissButton = { TextButton(vm::discardSelection) { Text(t(S.cancel)) } })
}

@Composable fun DeviceScreen(dest: Destination, vm: PhoneModel, connect: () -> Unit, send: () -> Unit, onSelect: (Link) -> Unit) {
    var rename by remember { mutableStateOf<Link?>(null) }
    var forget by remember { mutableStateOf<Link?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (dest.links.isEmpty()) item { LinkCard(connect) }
        item { SmallText(t(S.independent), Modifier.padding(20.dp)) }
        items(dest.links, key = { it.pin }) { link ->
            val active = dest.selected == link.pin
            val online = link.pin in dest.online
            Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                shape = MaterialTheme.shapes.large, color = if (active) colors.primaryContainer else colors.surfaceContainer) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth().clickable { onSelect(link) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(link.state.device.platform.icon, null, Modifier.size(36.dp))
                        Column(Modifier.weight(1f)) {
                            Text(link.name, fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
                            Text(link.state.device.platform.label + " · " + link.endpoint.host, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (active) Icon(Icons.Rounded.CheckCircle, t(S.device))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        StatusDot(online)
                        Text(if (online) t(S.online) else if (link.seen > 0) t(S.last_seen, shortTime(link.seen)) else t(S.offline),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (online && link.state.device.hasCompanionUpdate &&
                        link.state.receipt?.outcome !in listOf(Outcome.REVIEW, Outcome.INSTALLING)) {
                        OutlinedButton({ vm.updateCompanion(link) }, Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.SystemUpdateAlt, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(t(S.update_companion, BuildConfig.VERSION_NAME.ltr()))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (active && online) Button(send) {
                            Icon(Icons.Rounded.UploadFile, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text(t(S.install_apk))
                        } else Button({ onSelect(link) }) { Text(t(S.explore)) }
                        Spacer(Modifier.weight(1f))
                        IconButton({ rename = link }) { Icon(Icons.Rounded.Edit, t(S.edit)) }
                        IconButton({ forget = link }) { Icon(Icons.Rounded.LinkOff, t(S.unlink)) }
                    }
                }
            }
        }
        if (dest.links.isNotEmpty()) item {
            OutlinedButton(connect, Modifier.padding(16.dp).fillMaxWidth().heightIn(min = 50.dp)) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(t(S.connect))
            }
        }
    }
    rename?.let { link ->
        var name by remember(link) { mutableStateOf(link.name) }
        var address by remember(link) { mutableStateOf(link.endpoint.toString()) }
        val invalid = runCatching { Endpoint.parse(address) }.isFailure
        AlertDialog(onDismissRequest = { rename = null }, title = { Text(t(S.edit)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Input(name, { name = it.take(48) }, t(S.rename))
                    Input(address, { address = it.trim().take(24) }, t(S.connect_address), KeyboardType.Ascii)
                    if (invalid) SmallText(t(S.err_bad_address))
                    Fingerprint(t(S.fingerprint), link.pin)
                }
            },
            confirmButton = { TextButton({ vm.edit(link, name, address); rename = null }, enabled = !invalid) { Text(t(S.save)) } },
            dismissButton = { TextButton({ rename = null }) { Text(t(S.cancel)) } })
    }
    forget?.let { link ->
        val online = link.pin in dest.online
        AlertDialog(onDismissRequest = { forget = null }, title = { Text(t(S.unlink_question, link.name)) },
            text = { Text(t(if (online) S.unlink_body else S.forget_note)) },
            confirmButton = { TextButton({ vm.forget(link, !online); forget = null }) { Text(t(if (online) S.unlink else S.forget_local)) } },
            dismissButton = { TextButton({ forget = null }) { Text(t(S.cancel)) } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DevicePicker(dest: Destination, close: () -> Unit, select: (Link) -> Unit, add: () -> Unit,
                             sending: Boolean = false) {
    ModalBottomSheet(onDismissRequest = close) {
        Column(Modifier.padding(horizontal = 18.dp).verticalScroll(rememberScrollState()).padding(bottom = 25.dp)) {
            if (sending) SmallText(t(S.install_apk), Modifier.padding(horizontal = 10.dp))
            Text(t(S.select_device), Modifier.padding(10.dp), style = MaterialTheme.typography.titleLarge)
            dest.links.forEach { link ->
                OptionRow(link.state.device.platform.icon, link.name, link.state.device.platform.label + " · " + link.endpoint.host,
                    selected = link.pin == dest.selected) { select(link) }
            }
            OptionRow(Icons.Rounded.Add, t(S.connect), onClick = add)
            if (sending) TextButton(close) { Text(t(S.cancel)) }
        }
    }
}

@Composable fun OptionRow(icon: ImageVector, title: String, description: String = "", selected: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(48.dp).clip(CircleShape).background(colors.primaryContainer).padding(11.dp), tint = colors.onPrimaryContainer)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (description.isNotBlank()) SmallText(description)
        }
        Icon(if (selected) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.primary)
    }
}

@Composable fun ReposScreen(dest: Destination, library: Library, vm: PhoneModel, connect: () -> Unit,
                            add: () -> Unit, explore: (Repo) -> Unit) {
    val link = dest.link
    val alternatives = remember(dest.sources.repos, dest.target.platform) {
        dest.sources.alternatives(dest.target.platform)
    }
    var review by remember(dest.selected, alternatives) { mutableStateOf<Repo?>(null) }
    review?.let { repo ->
        AlertDialog(onDismissRequest = { review = null }, title = { Text(repo.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (link != null) SmallText(t(S.changes, link.name))
                    Text(repo.url.ltr(), style = MaterialTheme.typography.bodyMedium)
                    Notice(t(S.external_source))
                    SmallText(t(S.repo_trust))
                    Fingerprint(t(S.fingerprint), repo.pin)
                    if (link != null && !dest.connected) OfflineNotice(dest, vm::reconnect, Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button({
                    review = null
                    if (link == null) connect() else vm.enableAlternative(link, repo)
                }) { Text(t(if (link == null) S.connect else S.enable)) }
            },
            dismissButton = { TextButton({ review = null }) { Text(t(S.cancel)) } })
    }
    if (link == null) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp)) {
            item { LinkCard(connect) }
            item { SmallText(t(S.independent), Modifier.padding(20.dp)) }
            item { AlternativeRepos(alternatives, Modifier.padding(horizontal = 16.dp)) { review = it } }
        }
        return
    }
    val repos = dest.sources.repos
    var remove by remember(dest.selected, repos) { mutableStateOf<Repo?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { SmallText(t(S.changes, link.name)) }
        if (!dest.connected) item { OfflineNotice(dest, vm::reconnect, Modifier.fillMaxWidth()) }
        if (repos.none { it.enabled }) item { Notice(t(S.no_repos)) }
        itemsIndexed(repos, key = { _, repo -> repo.key }) { index, repo ->
            var expand by rememberSaveable { mutableStateOf(false) }
            Surface(Modifier.fillMaxWidth(), color = colors.surfaceContainer, shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth().clickable { expand = !expand },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                        Icon(Icons.Rounded.Dns, null, tint = colors.primary)
                        Column(Modifier.weight(1f)) {
                            Text(repo.title, style = MaterialTheme.typography.titleMedium)
                            SmallText(repo.url, lines = 2)
                        }
                        Switch(repo.enabled, { enabled ->
                            vm.applySources(link, repos.map { if (it.key == repo.key) it.copy(enabled = enabled) else it })
                        }, enabled = dest.connected)
                    }
                    library.errors[repo.key]?.let { Text(t(it.label()), color = colors.error) }
                    library.dates[repo.key]?.let { SmallText(t(S.checked, shortDate(it))) }
                    if (expand) {
                        Fingerprint(t(S.fingerprint), repo.pin)
                        if (index > 0) TextButton({ vm.applySources(link, listOf(repo) + (repos - repo)) }, enabled = dest.connected) {
                            Text(t(S.priority))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            if (repo.enabled) TextButton({ explore(repo) }) {
                                Icon(Icons.Rounded.Explore, null, Modifier.size(19.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(t(S.explore))
                            }
                        }
                        IconButton({ expand = !expand }) {
                            Icon(if (expand) Icons.Rounded.ExpandLess else Icons.Rounded.Fingerprint, t(S.fingerprint))
                        }
                        IconButton({ remove = repo }, enabled = dest.connected) { Icon(Icons.Rounded.DeleteOutline, t(S.remove)) }
                    }
                }
            }
        }
        item { Button(add, Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
            Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(7.dp)); Text(t(S.add_repo)) } }
        if (repos.none { it.url == Repo.OFFICIAL.url }) item {
            OutlinedButton({ vm.applySources(link, repos + Repo.OFFICIAL) }, Modifier.fillMaxWidth(), enabled = dest.connected) {
                Text(t(S.restore))
            }
        }
        if (alternatives.isNotEmpty()) item { AlternativeRepos(alternatives) { review = it } }
    }
    remove?.let { repo -> AlertDialog(onDismissRequest = { remove = null }, text = { Text(t(S.remove_repo, repo.title)) },
        confirmButton = { TextButton({ vm.applySources(link, repos - repo); remove = null }) { Text(t(S.remove)) } },
        dismissButton = { TextButton({ remove = null }) { Text(t(S.cancel)) } }) }
}

@Composable private fun AlternativeRepos(options: List<Repo>, modifier: Modifier = Modifier, select: (Repo) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(t(S.alternatives), Modifier.padding(top = 6.dp))
        SmallText(t(S.alternatives_hint))
        Surface(Modifier.fillMaxWidth(), color = colors.surfaceContainer, shape = MaterialTheme.shapes.large) {
            Column {
                options.forEachIndexed { index, repo ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().toggleable(false, role = Role.Switch) { select(repo) }
                        .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(repo.title, style = MaterialTheme.typography.titleMedium)
                            SmallText(repo.url.removePrefix("https://").substringBefore('/').ltr())
                        }
                        Switch(checked = false, onCheckedChange = null)
                    }
                }
            }
        }
    }
}

@Composable fun RepoEditor(dest: Destination, vm: PhoneModel) {
    var scanning by rememberSaveable { mutableStateOf(false) }
    var address by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var pin by rememberSaveable { mutableStateOf("") }
    val info by vm.found.collectAsStateWithLifecycle()
    val link = dest.link ?: return
    BackHandler(scanning) { scanning = false }
    val scroll = key(scanning) { rememberScrollState() }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (scanning) {
            Scanner(vm, t(S.repo_help), manualLabel = S.back, onCode = { value ->
                // QR data only fills the form. It can neither start a connection nor add a repository.
                runCatching { Repo.address(value) }.onSuccess { (url, fingerprint) ->
                    address = url
                    pin = fingerprint
                    name = ""
                    vm.found.value = null
                }.onFailure { vm.error.value = it.issue(Issue.BAD_REPO) }
                scanning = false
            }, manual = { scanning = false })
            return@Column
        }
        SmallText(t(S.changes, link.name))
        SmallText(t(S.repo_help))
        OutlinedButton({ scanning = true }, Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.QrCodeScanner, null)
            Spacer(Modifier.width(8.dp))
            Text(t(S.scan))
        }
        Input(address, { raw ->
            address = raw
            vm.found.value = null
            // Make a pasted fingerprint visible, just like scanning a QR. Never
            // replace a separately supplied fingerprint or hide a conflict.
            if (pin.isBlank() && "?fingerprint=" in raw) {
                runCatching { Repo.address(raw) }.getOrNull()?.let { (base, fingerprint) ->
                    if (fingerprint.isNotBlank()) {
                        address = base
                        pin = fingerprint
                    }
                }
            }
        }, t(S.address), KeyboardType.Uri, "https://example.org/fdroid/repo")
        Input(name, { name = it; vm.found.value = null }, t(S.repo_name))
        Input(pin, { pin = it; vm.found.value = null }, t(S.fingerprint_hint), KeyboardType.Ascii)
        val result = info?.takeIf { it.devicePin == link.pin }
        if (result != null) {
            if (result.provided) SmallText(t(S.matched))
            if (!result.repo.usesOfficialKey) Notice(t(S.external_source))
            Notice(t(S.repo_trust))
            Text(result.repo.title + " · " + t(S.count, result.count))
            Fingerprint(t(S.fingerprint), result.repo.pin)
            if (!dest.connected) {
                OfflineNotice(dest, vm::reconnect, Modifier.fillMaxWidth())
            } else {
                SmallText(link.name + " · " + t(S.online))
            }
            // The status badge reflects a periodic poll. Confirmation always checks
            // the paired receiver again and never queues a write for later.
            Button({ vm.addRepository(result) }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text(t(S.trust)) }
            LaunchedEffect(result, dest.connected) {
                withFrameNanos { }
                scroll.animateScrollTo(scroll.maxValue)
            }
        } else Button({ vm.inspectRepo(address, pin, name) }, Modifier.fillMaxWidth(), enabled = address.isNotBlank()) { Text(t(S.verify)) }
    }
}

@Composable fun Input(text: String, change: (String) -> Unit, label: String, keyboard: KeyboardType = KeyboardType.Text,
                      example: String? = null) {
    OutlinedTextField(text, change, Modifier.fillMaxWidth(), label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        textStyle = LocalTextStyle.current.copy(textDirection = if (keyboard == KeyboardType.Text)
            androidx.compose.ui.text.style.TextDirection.Content else androidx.compose.ui.text.style.TextDirection.Ltr),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), singleLine = true, shape = RoundedCornerShape(16.dp),
        placeholder = { if (example != null) Text(example) })
}

@Composable fun SettingsScreen(theme: Int, onTheme: (Int) -> Unit, onLanguage: (String) -> Unit, licenses: () -> Unit) {
    val context = LocalContext.current
    val language = context.selectedLanguage()
    val languages = remember { context.supportedLanguages() }
    val phoneId by produceState("") {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { LocalIdentity.instance.pin.take(6) }
    }
    var choose by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionTitle(t(S.theme))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(S.system, S.light, S.dark).forEachIndexed { index, value ->
                FilterChip(theme == index, { onTheme(index) }, { Text(t(value)) }, shape = CircleShape)
            }
        }
        OptionRow(Icons.Rounded.Language, t(S.language), if (language.isEmpty()) t(S.system) else Locale.forLanguageTag(language).displayLanguage) {
            choose = true
        }
        HorizontalDivider()
        SectionTitle(t(S.about))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Mark(44.dp)
            Text(t(S.app_name) + " " + BuildConfig.VERSION_NAME,
                style = MaterialTheme.typography.titleMedium)
        }
        if (phoneId.isNotBlank()) SectionTitle(t(S.phone_id, phoneId))
        SmallText(t(S.privacy))
        SmallText(t(S.credits))
        TextButton(licenses) { Text(t(S.licenses)) }
    }
    if (choose) AlertDialog(onDismissRequest = { choose = false }, title = { Text(t(S.language)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            (listOf("") + languages).forEach { tag ->
                val locale = Locale.forLanguageTag(tag)
                Row(Modifier.fillMaxWidth().clickable { choose = false; onLanguage(tag) }.heightIn(min = 47.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(language == tag, null)
                    Spacer(Modifier.width(12.dp))
                    Text(if (tag.isEmpty()) t(S.system) else locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) })
                }
            }
        }
    }, confirmButton = { TextButton({ choose = false }) { Text(t(S.close)) } })
}
