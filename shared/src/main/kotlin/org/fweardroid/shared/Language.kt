package org.fweardroid.shared

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import org.fweardroid.core.App
import org.fweardroid.shared.R.string as S
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

fun Context.supportedLanguages() = buildList {
    resources.getXml(R.xml.locales_config).use { xml ->
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == XmlPullParser.START_TAG && xml.name == "locale") {
                add(xml.getAttributeValue("http://schemas.android.com/apk/res/android", "name"))
            }
        }
    }
}

fun Context.selectedLanguage(): String = if (Build.VERSION.SDK_INT >= 33) {
    getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags().substringBefore(',')
} else getSharedPreferences("ui", Context.MODE_PRIVATE).getString("locale", "").orEmpty()

fun Context.chooseLanguage(tag: String) {
    if (Build.VERSION.SDK_INT >= 33) {
        getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
    } else {
        getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("locale", tag).apply()
    }
}

fun Context.localized(locale: Locale) = createConfigurationContext(Configuration(resources.configuration).apply {
    setLocale(locale)
    setLayoutDirection(locale)
})

/** Original summaries for the small built-in index. Upstream metadata belongs to its authors. */
internal fun Context.withSummary(app: App): App {
    val summary = when (app.id) {
        "fi.nikosavola.clockifywear.fdroid" -> S.summary_clockify
        "fi.nikosavola.immichwear" -> S.summary_immich
        "io.github.antonkulaga.glucowatch" -> S.summary_gluco
        "com.weenas.castbay" -> S.summary_cast
        "com.tvlauncher", "com.conreo.couchytv", "com.luncher.launcher",
        "com.odiousapps.mx3launcher", "com.rws.kittylauncher" -> S.summary_launcher
        "com.odiousapps.mx3buttonmapper" -> S.summary_remote
        "net.asksakis.massdroidv2.tv" -> S.summary_mass
        "com.github.shadowsocks.tv" -> S.summary_proxy
        "org.jellyfin.androidtv" -> S.summary_jellyfin
        else -> null
    }
    if (summary != null) return app.copy(summary = getString(summary))
    if (app.summary.isNotBlank()) return app
    return app.copy(summary = app.categories.take(3).joinToString(" · ").ifBlank { app.id })
}

// Isolate left-to-right technical data when surrounded by Arabic or other RTL text.
fun String.ltr() = "\u2066$this\u2069"
