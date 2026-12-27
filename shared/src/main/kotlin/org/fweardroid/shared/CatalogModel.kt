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
    val rows: List<Listing> = emptyList(),
    val dates: Map<String, Long> = emptyMap(),
    val errors: Map<String, Issue> = emptyMap(),
    val loading: Transfer? = null,
    val ready: Boolean = false,
    val complete: Boolean = false
) {
    /** A starter index cannot answer questions about unrelated installed apps. */
    fun missingApps(device: Device) = !complete && ready && device.installed.any { app -> rows.none { it.app.id == app.id } }
    fun noUpdates(device: Device) = ready && updates.isEmpty() && errors.isEmpty() && loading == null && !missingApps(device)

    val updates get() = rows.filter { it.hasUpdate }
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
        current?.let { (device, sources, all) ->
            current = null
            refresh(device, sources, all)
        }
    }
    private val lastChecked = context.getSharedPreferences("last-check", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    val library = MutableStateFlow(Library())
    private var seeded = false
    private var load: Job? = null
    private var current: Triple<Device, Sources, Boolean>? = null

    /** All UI callers run on the main thread. A switch of receiver must never show the previous inventory. */
    fun refresh(target: Device, sources: Sources, all: Boolean = false, force: Boolean = false, full: Boolean = all) {
        val key = Triple(target, sources, all)
        if (!force && key == current && (library.value.ready || load?.isActive == true)) return
        if (key != current) library.value = Library()
        current = key
        load?.cancel()
        val selected = store
        val language = locale
        load = scope.launch(Dispatchers.IO) {
            mutex.withLock {
                val task = coroutineContext
                val resources = context.localized(language)
                val repos = sources.repos.filter { it.enabled }
                if (!seeded) {
                    runCatching { selected.seed { context.assets.open("official.jsonl") } }
                    task.ensureActive()
                    seeded = selected.file(Repo.OFFICIAL).isFile
                }
                val errors = mutableMapOf<String, Issue>()
                val results = linkedMapOf<Repo, Catalog>()
                fun publish(busy: Transfer? = null) {
                    task.ensureActive()
                    library.value = Library(listings(results.map { it.key to it.value.apps }, target),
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
                for (repo in repos) {
                    val now = System.currentTimeMillis()
                    val missing = results[repo] == null || full && results[repo]?.header?.complete != true
                    if (!force && !missing && now - lastChecked.getLong(repo.key, 0) in 0 until TimeUnit.HOURS.toMillis(6)) continue
                    task.ensureActive()
                    try {
                        val changed = selected.sync(repo, full) { transfer ->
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

    fun reload() { current?.let { refresh(it.first, it.second, it.third, force = true) } }
    fun complete() { current?.let { refresh(it.first, it.second, it.third, force = true, full = true) } }
}
