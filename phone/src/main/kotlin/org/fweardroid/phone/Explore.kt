package org.fweardroid.phone

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import org.fweardroid.core.*
import org.fweardroid.shared.*
import org.fweardroid.shared.R.string as S

data class Filters(val sort: Int = 0, val native: Boolean = false, val category: String = "", val repo: String = "",
                   val all: Boolean = false)

@Composable fun ExploreScreen(dest: Destination, library: Library, vm: PhoneModel, scroll: LazyListState, query: String, onQuery: (String) -> Unit,
                             connect: () -> Unit, details: (Listing) -> Unit, install: (Listing) -> Unit) {
    var filtering by remember { mutableStateOf(false) }
    val filters = dest.filters
    val platform = dest.target.platform
    val native = t(S.for_device, platform.label)
    val catalog = library.catalog.forSource(filters.repo)
    val rows = remember(catalog, query, filters, platform) {
        val filtered = catalog.browse(query, platform, filters.all, filters.repo).filter {
            (filters.category.isBlank() || filters.category in it.app.categories) &&
                (!filters.native || it.support(platform) == Support.NATIVE)
        }
        when (filters.sort) {
            S.alphabetical -> filtered.sortedBy { it.titleKey }
            S.size -> filtered.sortedBy { it.release.file.bytes }
            S.recent -> filtered.sortedByDescending { it.app.updated }
            else -> filtered
        }
    }
    val dedicated = remember(rows, platform) { rows.filter { it.support(platform) == Support.NATIVE } }
    val suggested = remember(rows, platform) { rows.filter { it.support(platform) == Support.SUGGESTED } }
    SearchField(query, onQuery, filters != Filters()) { filtering = true }
    dest.sources.repos.firstOrNull { it.key == filters.repo }?.let { repo ->
        InputChip(selected = true, onClick = { vm.filter(filters.copy(repo = "", all = false)) },
            label = { Text(repo.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Rounded.Dns, null, Modifier.size(18.dp)) },
            trailingIcon = { Icon(Icons.Rounded.Close, t(S.clear), Modifier.size(18.dp)) },
            modifier = Modifier.padding(horizontal = 18.dp))
    }
    LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(bottom = 24.dp)) {
        if (filters.repo.isNotBlank()) item {
            FlowRow(Modifier.padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!filters.all, { vm.filter(filters.copy(all = false)) },
                    label = { Text(platform.label) },
                    leadingIcon = { Icon(platform.icon, null, Modifier.size(18.dp)) })
                FilterChip(filters.all, { vm.filter(filters.copy(all = true, native = false)) },
                    label = { Text(t(S.all_apps)) },
                    leadingIcon = { Icon(Icons.Rounded.Apps, null, Modifier.size(18.dp)) })
            }
        }
        if (dest.link == null) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Platform.entries.forEach { type ->
                        FilterChip(platform == type, { vm.preview(type) }, { Text(type.label) }, shape = CircleShape,
                            leadingIcon = { Icon(type.icon, null, Modifier.size(18.dp)) })
                    }
                }
            }
            if (query.isBlank()) item { LinkCard(connect) }
        } else if (!dest.connected) item {
            OfflineNotice(dest, { vm.synchronize() })
        }
        if (!library.ready) item { Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator() } }
        if (rows.isEmpty() && library.ready) item {
            EmptyBlock(Icons.Rounded.SearchOff, t(if (library.rows.isEmpty()) S.empty_catalog else S.no_results))
            if (filters.repo.isNotBlank() && !filters.all) {
                SmallText(t(S.all_apps) + " · " + t(S.all_note), Modifier.padding(horizontal = 20.dp))
            }
        }
        if (filters.all || query.isNotBlank()) {
            if (rows.isNotEmpty()) item {
                ListHeading(t(if (filters.all) S.all_apps else S.explore), rows.size)
                if (filters.all) SmallText(t(S.all_note), Modifier.padding(horizontal = 20.dp, vertical = 5.dp))
            }
            appRows(rows, dest, details, install)
        } else {
            if (dedicated.isNotEmpty()) item { ListHeading(native, dedicated.size) }
            appRows(dedicated, dest, details, install)
            if (suggested.isNotEmpty()) item {
                ListHeading(t(S.suggested), suggested.size)
                SmallText(t(S.suggested_note, platform.label), Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp))
            }
            appRows(suggested, dest, details, install)
        }
        if (!filters.all && library.ready && !filters.native && filters.repo.isEmpty()) item {
            OutlinedButton({ vm.filter(filters.copy(all = true)) }, Modifier.padding(18.dp).fillMaxWidth()) { Text(t(S.all_apps)) }
        }
    }
    if (filtering) FilterOptions(library, dest, { filtering = false }) { selected ->
        vm.filter(selected)
        filtering = false
    }
}

@Composable fun SearchField(value: String, change: (String) -> Unit, filtered: Boolean, filter: () -> Unit) {
    val focus = LocalFocusManager.current
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(CircleShape)
        .background(colors.surfaceContainerHigh).padding(start = 17.dp, end = 5.dp).heightIn(min = 55.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Search, null, tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(11.dp))
        BasicTextField(value, change, Modifier.weight(1f), singleLine = true,
            cursorBrush = SolidColor(colors.primary), textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            decorationBox = { input ->
                Box(Modifier.padding(vertical = 13.dp)) {
                    if (value.isBlank()) Text(t(S.search_hint), color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    input()
                }
            })
        if (value.isNotEmpty()) IconButton({ change(""); focus.clearFocus() }) { Icon(Icons.Rounded.Close, t(S.clear)) }
        IconButton(filter, colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (filtered) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)) {
            Icon(Icons.Rounded.Tune, t(S.filters))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun FilterOptions(library: Library, dest: Destination, close: () -> Unit, submit: (Filters) -> Unit) {
    var value by remember { mutableStateOf(dest.filters) }
    val categories = remember(library.catalog) {
        (library.rows.asSequence() + library.catalog.focused.asSequence())
            .flatMap { it.app.categories }.distinct().sorted().toList()
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(t(S.filters), style = MaterialTheme.typography.headlineSmall)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t(S.native_only), Modifier.weight(1f))
                Switch(value.native, { value = value.copy(native = it, all = false) })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t(S.all_apps), Modifier.weight(1f))
                Switch(value.all, { value = value.copy(all = it, native = false) })
            }
            SmallText(t(S.all_note))
            SectionTitle(t(S.sort))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(S.recent, S.alphabetical, S.size).forEach { sort ->
                    FilterChip(value.sort == sort || value.sort == 0 && sort == S.recent,
                        { value = value.copy(sort = sort) }, { Text(t(sort)) })
                }
            }
            if (dest.sources.repos.size > 1) {
                SectionTitle(t(S.repositories))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    dest.sources.repos.filter { it.enabled }.forEach { repo ->
                        FilterChip(value.repo == repo.key, { value = value.copy(repo = if (value.repo == repo.key) "" else repo.key) },
                            { Text(repo.title) })
                    }
                }
            }
            if (categories.isNotEmpty()) {
                SectionTitle(t(S.category))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    categories.forEach { category ->
                        FilterChip(value.category == category, { value = value.copy(category = if (value.category == category) "" else category) },
                            { Text(category) })
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton({ submit(Filters()) }) { Text(t(S.clear)) }
                Button({ submit(value) }, Modifier.weight(1f)) { Text(t(S.done)) }
            }
        }
    }
}

@Composable fun LinkCard(connect: () -> Unit) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()
        .clip(RoundedCornerShape(26.dp)).background(Forest).clickable(onClick = connect)
        .padding(start = 18.dp, top = 17.dp, bottom = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t(S.connect_title), color = androidx.compose.ui.graphics.Color.White,
                fontSize = 21.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.5).sp)
            Text(t(S.connect_text), color = Mint, fontSize = 14.sp, lineHeight = 18.sp)
            Button(connect, Modifier.padding(top = 3.dp), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Forest),
                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(5.dp))
                Text(t(S.connect))
            }
        }
        DeviceArt(Modifier.fillMaxWidth(.39f).widthIn(max = 158.dp).aspectRatio(1.05f))
    }
}

@Composable fun OfflineNotice(dest: Destination, retry: () -> Unit, modifier: Modifier = Modifier.padding(16.dp)) {
    Surface(modifier, color = colors.surfaceContainer, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionTitle(dest.title + " · " + t(S.offline))
            SmallText(t(S.open_target))
            dest.link?.seen?.takeIf { it > 0 }?.let { SmallText(t(S.last_seen, shortTime(it))) }
            TextButton(retry) { Text(t(S.try_again)) }
        }
    }
}

@Composable fun ListHeading(title: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 19.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(title, Modifier.weight(1f, fill = false), fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = (-.45).sp, color = colors.onSurface)
        Text(count.toString(), Modifier.clip(CircleShape).background(colors.secondaryContainer).padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium, color = colors.onSecondaryContainer)
    }
}

fun LazyListScope.appRows(rows: List<Listing>, dest: Destination, details: (Listing) -> Unit, install: (Listing) -> Unit) {
    items(rows, key = { it.app.id }) { row ->
        Row(Modifier.fillMaxWidth().clickable { details(row) }.padding(start = 19.dp, end = 13.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AppIcon(row)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(row.app.name, fontSize = 17.sp, lineHeight = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Medium, letterSpacing = (-.2).sp)
                SmallText(row.app.summary.ifEmpty { row.app.id }, lines = 2)
                val variant = row.variant
                val tint = if (variant == null) colors.error else colors.primary
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(variant?.icon ?: Icons.Rounded.WarningAmber, null, Modifier.size(16.dp), tint = tint)
                    val info = when {
                        variant == null -> t(S.generic_apk) + " · " + row.versionLabel()
                        row.changesVariant -> t(S.use_variant, variant.label) + " · " + row.versionLabel()
                        else -> variant.label + " · " + row.info()
                    }
                    Text(info, style = MaterialTheme.typography.labelMedium, color = tint,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (dest.link == null || row.variant == null || row.canReinstall || row.variantTooOld) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, t(S.details), tint = colors.outline)
            } else if (row.installed != null && !row.hasUpdate) {
                Icon(Icons.Rounded.CheckCircle, t(S.up_to_date), tint = colors.primary)
            } else {
                FilledTonalIconButton({ install(row) }, enabled = dest.connected) {
                    Icon(if (row.hasUpdate) Icons.Rounded.Update else Icons.Rounded.FileDownload,
                        row.actionLabel())
                }
            }
        }
    }
}

@Composable fun VariantNotice(platform: Platform, dedicated: Boolean) {
    Surface(color = if (dedicated) colors.primaryContainer else colors.errorContainer, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(if (dedicated) platform.icon else Icons.Rounded.WarningAmber, null, Modifier.size(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (dedicated) t(S.for_device, platform.label) else t(S.generic_apk),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (!dedicated) Text(t(S.mobile_warning, platform.label), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable fun DetailScreen(row: Listing, dest: Destination, install: () -> Unit) {
    val app = row.app
    val uri = LocalUriHandler.current
    val shots = app.shots(dest.target.platform)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(row, 82.dp)
            Column(Modifier.weight(1f)) {
                Text(app.name, fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold)
                if (app.author.isNotBlank()) Text(app.author, color = colors.primary)
                SmallText(app.id)
            }
        }
        Text(app.summary, style = MaterialTheme.typography.bodyLarge)
        VariantNotice(dest.target.platform, row.variant == dest.target.platform)
        if (row.variantTooOld) Notice(t(S.err_downgrade))
        if (dest.link != null && !dest.connected) SmallText(t(S.open_target))
        if (dest.link != null) SmallText(t(S.send_to, dest.title))
        Button(install, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = dest.link == null ||
            dest.connected && (row.installed == null || row.hasUpdate || row.canReinstall)) {
            Icon(if (dest.link == null) Icons.Rounded.AddLink else Icons.Rounded.FileDownload, null)
            Spacer(Modifier.width(10.dp))
            Text(when {
                dest.link == null -> t(S.connect)
                row.variantTooOld -> t(S.install)
                row.hasUpdate || row.canReinstall -> row.actionLabel()
                row.installed != null -> t(S.up_to_date)
                else -> t(S.install) + "  ·  " + bytes(row.release.file.bytes)
            })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(t(S.version) to row.versionLabel(), t(S.size) to bytes(row.release.file.bytes),
                "Android" to "API ${row.release.minApi}+").forEach { (key, value) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    SmallText(key)
                    Text(value, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (shots.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(shots) {
                AsyncImage(verifiedImage(row.repo, it), t(S.screenshots),
                    Modifier.height(175.dp).aspectRatio(if (dest.target.platform == Platform.TV) 16/9f else 1f)
                        .clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainer), contentScale = ContentScale.Fit)
            }
        }
        if (app.description.isNotBlank()) {
            SectionTitle(t(S.about))
            Text(app.description, style = MaterialTheme.typography.bodyMedium)
        }
        if (row.release.warnings.isNotEmpty()) Notice(t(S.warnings) + " · " + warningText(row.release.warnings))
        if (row.release.permissions.isNotEmpty()) {
            SectionTitle(t(S.permissions))
            SmallText(permissionLabels(row.release.permissions).joinToString("\n") { "• $it" })
        }
        SectionTitle(row.repo.title)
        SmallText(row.repo.url)
        if (app.license.isNotBlank()) SmallText(t(S.license) + " · " + app.license)
        Fingerprint(t(S.file_sha), row.release.file.hash)
        row.release.signers.forEach { Fingerprint(t(S.signer), it) }
        if (app.source.isNotEmpty()) OutlinedButton({ runCatching { uri.openUri(app.source) } }) {
            Text(t(S.source_code))
        }
    }
}

@Composable fun Fingerprint(title: String, pin: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val context = LocalContext.current
        val copied = t(S.copied)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colors.primary)
            IconButton({
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(title, pin))
                if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
            }, Modifier.size(36.dp)) { Icon(Icons.Rounded.ContentCopy, t(S.copy), Modifier.size(18.dp), tint = colors.primary) }
        }
        SelectionContainer { Text(pin.uppercase().chunked(4).joinToString(" ").ltr(), fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            fontSize = 12.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant) }
    }
}
@Composable fun Notice(text: String) {
    Surface(color = colors.tertiaryContainer, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().padding(15.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Info, null, Modifier.size(21.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
