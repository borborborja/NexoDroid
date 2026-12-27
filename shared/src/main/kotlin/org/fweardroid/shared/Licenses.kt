package org.fweardroid.shared

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fweardroid.core.Platform
import org.fweardroid.shared.R.string as S

/** License texts ship in the APK so they remain available without a browser or internet. */
@Composable fun LicenseReader(platform: Platform? = null, close: () -> Unit) {
    val context = LocalContext.current
    var file by rememberSaveable { mutableStateOf("") }
    val watch = platform == Platform.WEAR
    val tv = platform == Platform.TV
    BackHandler { if (file.isBlank()) close() else file = "" }
    val documents = remember {
        context.assets.list("licenses").orEmpty().toList().sortedBy {
            when (it) {
                "THIRD_PARTY_NOTICES.md" -> 0
                "LICENSE" -> 1
                else -> 2
            }
        }
    }
    val content by produceState<List<String>>(emptyList(), file) {
        value = emptyList()
        if (file.isNotEmpty()) {
            val name = file
            value = withContext(Dispatchers.IO) {
                context.assets.open("licenses/$name").bufferedReader().use { it.readText() }
                    .split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotBlank() }
            }
        }
    }
    key(file) {
        val focus = remember { FocusRequester() }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = PaddingValues(horizontal = if (watch) 20.dp else 16.dp, vertical = if (watch) 35.dp else 14.dp)) {
            item {
                var focused by remember { mutableStateOf(false) }
                Text(t(S.back), Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { focused = it.hasFocus }
                    .clip(RoundedCornerShape(20.dp)).background(if (focused) Lime else colors.primaryContainer)
                    .clickable { if (file.isBlank()) close() else file = "" }.padding(14.dp),
                    color = if (focused) Forest else colors.onPrimaryContainer)
                LaunchedEffect(Unit) { if (tv) focus.requestFocus() }
            }
            if (file.isEmpty()) itemsIndexed(documents) { _, name ->
                var focused by remember { mutableStateOf(false) }
                val title = when (name) {
                    "LICENSE" -> "CC0 1.0"
                    "THIRD_PARTY_NOTICES.md" -> t(S.app_name) + " · " + t(S.licenses)
                    else -> name.removeSuffix(".txt")
                }
                Text(title, Modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus }
                    .clip(RoundedCornerShape(18.dp)).background(if (focused) Lime else colors.surfaceContainerHigh)
                    .clickable { file = name }.padding(12.dp), color = if (focused) Forest else colors.onSurface,
                    fontSize = (if (watch) 13 else 16).sp)
            } else itemsIndexed(content) { _, paragraph ->
                var focused by remember { mutableStateOf(false) }
                Text(paragraph, Modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus }.focusable(tv),
                    color = if (focused) Lime else colors.onSurface,
                    style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr,
                        fontSize = (if (watch) 12 else 15).sp, lineHeight = (if (watch) 15 else 21).sp))
            }
        }
    }
}
