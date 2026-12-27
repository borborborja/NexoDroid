package org.fweardroid.shared

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.fweardroid.core.*
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

data class Library(
    val catalog: CatalogListings = CatalogListings(),
    val dates: Map<String, Long> = emptyMap(),
    val errors: Map<String, Issue> = emptyMap(),
    val loading: Transfer? = null,
    val ready: Boolean = false,
    val complete: Boolean = false
) {
    val rows get() = catalog.preferred

    /** A starter index cannot answer questions about unrelated installed apps. */
    fun missingApps(device: Device) = !complete && ready && device.installed.any { app -> rows.none { it.app.id == app.id } }
    fun noUpdates(device: Device) = ready && updates.isEmpty() && errors.isEmpty() && loading == null && !missingApps(device)

    val updates get() = rows.filter { it.hasUpdate }
}

data class CatalogQuery(val target: Device, val sources: Sources, val all: Boolean = false, val focus: String = "") {
    // Opening one repository must not require replacing unrelated starter indexes.
    fun needsFull(repo: Repo) = all && (focus.isEmpty() || focus == repo.key)
}

class CatalogModel(private val context: Context, private val scope: CoroutineScope) {
    private var locale = context.resources.configuration.locales[0]
    private fun catalogStore() = CatalogStore(File(context.filesDir, "catalogs/${locale.toLanguageTag()}"),
        locale = locale, baselines = File(context.cacheDir, "index-bases"))
    var store = catalogStore()
        private set
    fun selectLanguage(next: Locale) {
        if (next == locale) return
        locale = next
        store = catalogStore()
        seeded = false
        current?.let { query ->
            current = null
            refresh(query)
        }
    }
    private val lastChecked = context.getSharedPreferences("last-check", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    val library = MutableStateFlow(Library())
    private var seeded = false
    private var load: Job? = null
    private var current: CatalogQuery? = null

    /** All UI callers run on the main thread. A switch of receiver must never show the previous inventory. */
    fun refresh(key: CatalogQuery, force: Boolean = false, full: Boolean = false) {
        val (target, sources, all) = key
        if (!force && key == current && (library.value.ready || load?.isActive == true)) return
        // A publisher may have added a device-specific APK since the last background check.
        val opening = key.focus.takeIf { it.isNotEmpty() && it != current?.focus }
        if (key != current) library.value = Library()
        current = key
        load?.cancel()
        val selected = store
        val language = locale
        load = scope.launch(Dispatchers.IO) {
            mutex.withLock {
                val task = coroutineContext
                val resources = context.localized(language)
                val repos = sources.enabled
                if (!seeded) {
                    runCatching { selected.seed { context.assets.open("official.jsonl") } }
                    task.ensureActive()
                    seeded = selected.file(Repo.OFFICIAL).isFile
                }
                val errors = mutableMapOf<String, Issue>()
                val results = linkedMapOf<Repo, Catalog>()
                fun publish(busy: Transfer? = null) {
                    task.ensureActive()
                    // A focused source may finish first. Preserve the configured priority.
                    val available = repos.mapNotNull { repo -> results[repo]?.let { repo to it.apps } }
                    library.value = Library(rankCatalogs(available, target, key.focus),
                        results.mapKeys { it.key.key }.mapValues { it.value.header.timestamp },
                        errors.toMap(), busy, true, results.size == repos.size && results.values.all { it.header.complete })
                }
                fun read(repo: Repo) {
                    val cache = selected.file(repo)
                    if (cache.isFile) {
                        try {
                            val source = cache.readCatalog(target, all)
                            results[repo] = if (repo.url == Repo.OFFICIAL.url) {
                                source.copy(apps = source.apps.map(resources::withSummary))
                            } else source
                        } catch (_: Exception) {
                            cache.delete()
                            errors[repo.key] = Issue.INDEX
                        }
                    }
                }
                for (repo in repos) read(repo)
                publish()
                for (repo in repos.sortedByDescending { it.key == key.focus }) {
                    val now = System.currentTimeMillis()
                    val needFull = full || key.needsFull(repo)
                    val missing = results[repo] == null || needFull && results[repo]?.header?.complete != true
                    if (!force && !missing && repo.key != opening &&
                        now - lastChecked.getLong(repo.key, 0) in 0 until TimeUnit.HOURS.toMillis(6)) continue
                    task.ensureActive()
                    try {
                        val changed = selected.sync(repo, needFull) { transfer ->
                            task.ensureActive()
                            library.update { it.copy(loading = transfer) }
                        }
                        task.ensureActive()
                        errors.remove(repo.key)
                        if (changed) read(repo)
                        lastChecked.edit().putLong(repo.key, now).apply()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        errors[repo.key] = e.issue(Issue.INDEX)
                    }
                    publish()
                }
            }
        }
    }

    fun reload() { current?.let { refresh(it, force = true) } }
    fun complete() { current?.let { refresh(it, force = true, full = true) } }
}
