package org.fweardroid.shared

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fweardroid.core.singleLine
import java.util.Locale

/** Resolve the platform's own permission labels in the UI locale, including a phone override.
 * A newer destination may know permissions that the controller does not yet have.
 */
@Suppress("DEPRECATION")
internal fun Context.permissionLabel(name: String): String {
    val fallback = name.singleLine(200).lowercase(Locale.ROOT).replace('_', ' ')
    return runCatching {
        val permission = packageManager.getPermissionInfo("android.permission.$name", 0)
        if (permission.packageName != "android" || permission.labelRes == 0) return fallback
        resources.getString(permission.labelRes).singleLine(200).ifBlank { fallback }
    }.getOrDefault(fallback)
}

@Composable fun permissionLabels(names: List<String>): List<String> {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val fallback = remember(names) { names.map { it.lowercase(Locale.ROOT).replace('_', ' ') } }
    return key(names, locale) {
        produceState(fallback) {
            value = withContext(Dispatchers.IO) { names.map { context.permissionLabel(it) } }
        }.value
    }
}
