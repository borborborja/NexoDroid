package org.fweardroid.phone

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import org.fweardroid.core.*
import org.fweardroid.shared.*
import java.io.File
import java.net.URI

data class Destination(
    val links: List<Link>,
    val selected: String,
    val preview: Platform,
    val online: Set<String> = emptySet(),
    val filters: Filters = Filters()
) {
    val link: Link? get() = links.firstOrNull { it.pin == selected }
    val target get() = link?.state?.device ?: Device.preview(preview)
    val sources get() = link?.state?.sources ?: Sources()
    val connected get() = selected in online
    val title get() = link?.name ?: target.platform.label
}

data class Selection(val row: Listing? = null, val archive: Archive? = null, val pin: String,
                     val companionUpdate: Boolean = false) {
    fun dedicated(platform: Platform) = archive?.dedicated ?: (row?.variant == platform)

    fun alternative(library: Library, platform: Platform): Listing? {
        if (dedicated(platform)) return null
        val id = archive?.app?.id ?: row?.app?.id ?: return null
        val signer = archive?.app?.signer ?: row?.release?.signers?.singleOrNull() ?: return null
        return library.catalog.alternative(id, signer, platform)
    }
}
data class Found(val repo: Repo, val count: Int, val provided: Boolean, val devicePin: String)

class PhoneModel(private val app: Application) : AndroidViewModel(app) {
    private val preferences = app.getSharedPreferences("phones", Application.MODE_PRIVATE)
    val destination = MutableStateFlow(Destination(
        preferences.getString("links", null)?.let { codec.decodeFromString<List<Link>>(it) }.orEmpty(),
        preferences.getString("selected", "").orEmpty(),
        Platform.valueOf(preferences.getString("preview", Platform.WEAR.name)!!)
    ))
    val catalog = CatalogModel(app, viewModelScope)
    private val remote by lazy { LinkClient(LocalIdentity.instance) }
    val busy = MutableStateFlow<Transfer?>(null)
    val error = MutableStateFlow<Issue?>(null)
    val comparison = MutableStateFlow<String?>(null)
    val selection = MutableStateFlow<Selection?>(null)
    val sharedFile = MutableStateFlow<Uri?>(null)
    val found = MutableStateFlow<Found?>(null)
    val events = MutableSharedFlow<Event>(extraBufferCapacity = 5)
    // A sleeping watch must not block a TV transfer. These locks are indexed on the main thread.
    private val locks = mutableMapOf<String, Mutex>()
    private fun lock(pin: String) = locks.getOrPut(pin) { Mutex() }
    private val overview = MutableStateFlow(false)
    fun deviceListVisible(visible: Boolean) { overview.value = visible }
    private var foregroundJob: Job? = null
    private var action: Job? = null
    private val discovered = MutableStateFlow<Map<String, Endpoint>>(emptyMap())

    enum class Event { PAIRED_ADB, LINKED, SENT, REPOS, REMOVED, SYNCED }

    init {
        viewModelScope.launch {
            destination.map { CatalogQuery(it.target, it.sources, it.filters.all, it.filters.repo) }
                .distinctUntilChanged().collect { catalog.refresh(it) }
        }
        app.cacheDir.listFiles()?.filter { it.name.startsWith("out-") || it.name.startsWith("agent") }?.forEach { it.delete() }
    }

    private fun save(value: Destination) {
        destination.value = value
        preferences.edit().putString("links", codec.encodeToString(value.links))
            .putString("selected", value.selected).putString("preview", value.preview.name).apply()
    }

    private fun remember(link: Link, choose: Boolean = false, online: Boolean = true, alias: String? = null) {
        val old = destination.value
        val existing = old.links.firstOrNull { it.pin == link.pin }
        if (!choose && existing == null) return
        val updated = link.copy(alias = alias ?: existing?.alias ?: link.alias)
        val links = if (existing == null) old.links + updated else old.links.map { if (it.pin == link.pin) updated else it }
        val filterRemoved = old.selected == link.pin && old.filters.repo.isNotEmpty() &&
            link.state.sources.repos.none { it.enabled && it.key == old.filters.repo }
        save(old.copy(links = links,
            selected = if (choose) link.pin else old.selected,
            online = if (online) old.online + link.pin else old.online - link.pin,
            filters = if (choose || filterRemoved) Filters() else old.filters))
    }

    fun select(link: Link) {
        save(destination.value.copy(selected = link.pin, filters = Filters()))
        synchronize(false)
    }

    fun preview(platform: Platform) = save(destination.value.copy(selected = "", preview = platform, filters = Filters()))
    fun filter(filters: Filters) {
        destination.update { dest ->
            if (filters.repo.isEmpty() || dest.sources.repos.any { it.enabled && it.key == filters.repo }) {
                dest.copy(filters = filters)
            } else dest.copy(filters = Filters())
        }
    }

    fun edit(link: Link, name: String, address: String) {
        val alias = name.singleLine(48)
        val current = destination.value
        if (address.trim() == link.endpoint.toString()) {
            save(current.copy(links = current.links.map { if (it.pin == link.pin) it.copy(alias = alias) else it }))
            return
        }
        // Manual recovery when the router changes an address and multicast is unavailable.
        // Only persist the new endpoint after the saved certificate has authenticated it.
        work(Stage.CONNECT) {
            val endpoint = Endpoint.parse(address)
            lock(link.pin).withLock {
                val verified = withContext(Dispatchers.IO) { remote.sync(link.copy(endpoint = endpoint)) }
                discovered.update { it - link.pin.take(16) }
                remember(verified, alias = alias)
            }
            events.emit(Event.SYNCED)
        }
    }

    fun resume() {
        foregroundJob?.cancel()
        foregroundJob = viewModelScope.launch {
            val discovery = discover(app) { name, endpoint ->
                if (name.startsWith("FWD-") && destination.value.links.any { name.startsWith("FWD-" + it.pin.take(16)) }) {
                    discovered.update { it + (name.removePrefix("FWD-").take(16) to endpoint) }
                }
            }
            launch {
                overview.collectLatest { visible ->
                    if (visible) while (isActive) {
                        syncOthers()
                        delay(25_000)
                    }
                }
            }
            try {
                while (isActive) {
                    if (busy.value == null) {
                        val active = destination.value.link
                        if (active != null) sync(active, silent = true)
                    }
                    delay(if (destination.value.link?.state?.receipt?.outcome in listOf(Outcome.REVIEW, Outcome.INSTALLING)) 3500 else 20_000)
                }
            } finally { discovery.close() }
        }
    }

    fun pause() {
        foregroundJob?.cancel()
        foregroundJob = null
        discovered.value = emptyMap()
    }

    private suspend fun syncOthers() {
        val dest = destination.value
        for (group in dest.links.filterNot { it.pin == dest.selected }.chunked(3)) {
            if (busy.value != null || !overview.value) return
            coroutineScope {
                group.forEach { link ->
                    if (!lock(link.pin).isLocked) launch { sync(link, true) }
                }
            }
        }
    }

    // Only read-only requests may fall back to another address. Each connection
    // authenticates the same paired receiver, even when discovery supplied the IP.
    private suspend fun readStatus(current: Link): Link = withContext(Dispatchers.IO) {
        val address = discovered.value[current.pin.take(16)]
        if (address != null && address != current.endpoint) {
            try {
                return@withContext remote.sync(current.copy(endpoint = address))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ensureActive()
            }
        }
        remote.sync(current)
    }

    private suspend fun sync(link: Link, silent: Boolean) = lock(link.pin).withLock {
        val current = destination.value.links.find { it.pin == link.pin } ?: return@withLock
        try {
            remember(readStatus(current))
            if (!silent) events.tryEmit(Event.SYNCED)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            destination.update { it.copy(online = it.online - link.pin) }
            if (!silent) error.value = e.issue(Issue.CONNECTION)
        }
    }

    fun reconnect() = work(Stage.CONNECT) {
        destination.value.link?.let { sync(it, silent = false) }
    }

    fun synchronize(manual: Boolean = true) {
        val active = destination.value.link
        if (manual) {
            catalog.reload()
            if (overview.value) viewModelScope.launch { syncOthers() }
        }
        if (active != null) viewModelScope.launch { sync(active, silent = !manual) }
    }

    private fun work(stage: Stage, block: suspend () -> Unit) {
        if (action?.isActive == true) return
        error.value = null
        action = viewModelScope.launch {
            busy.value = Transfer(stage)
            try {
                withTimeout(if (stage == Stage.SEND) 1_250_000L else 180_000L) { block() }
            } catch (_: TimeoutCancellationException) {
                error.value = Issue.TIMEOUT
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = e.issue()
                if (error.value == Issue.REPO_CONFLICT) synchronize(false)
            } finally {
                busy.value = null
                comparison.value = null
            }
        }
    }

    fun cancelPair() {
        action?.cancel()
        viewModelScope.launch(Dispatchers.IO) { remote.cancelPairing() }
    }

    fun adbPair(endpoint: String, pin: String) = work(Stage.PAIR) {
        withContext(Dispatchers.IO) { runInterruptible { Bootstrap.pair(Endpoint.parse(endpoint, 0), pin.trim()) } }
        events.emit(Event.PAIRED_ADB)
    }

    fun bootstrap(platform: Platform, address: String, grant: Boolean) = work(Stage.INSTALL) {
        val link = withContext(Dispatchers.IO) {
            runInterruptible {
                Bootstrap.install(app, platform, Endpoint.parse(address, 5555), grant) { busy.value = it }
            }
        }
        // Persist both identities before the receiver's UI starts or Wi-Fi changes.
        remember(link, choose = true, online = false)
        busy.value = Transfer(Stage.LINK)
        repeat(5) {
            delay(550)
            sync(link, true)
            if (destination.value.connected) {
                events.emit(Event.LINKED)
                return@work
            }
        }
        events.emit(Event.LINKED)
    }

    fun pair(qr: String? = null, address: String = "", manual: String = "") = work(Stage.LINK) {
        val invitation = qr?.let { runCatching { Invitation.parse(it) }.getOrNull() ?: error(Issue.NEW_QR.name) }
        val link = withContext(Dispatchers.IO) {
            remote.pair(invitation?.endpoint ?: Endpoint.parse(address), invitation?.serverPin, invitation?.ticket ?: manual,
                modelName) { comparison.value = it }
        }
        remember(link, choose = true)
        events.emit(Event.LINKED)
    }

    fun forget(link: Link, local: Boolean) = work(Stage.SYNC) {
        lock(link.pin).withLock {
            if (!local) withContext(Dispatchers.IO) { remote.forget(link) }
            val old = destination.value
            val links = old.links.filterNot { it.pin == link.pin }
            save(old.copy(links = links, selected = if (old.selected == link.pin) links.firstOrNull()?.pin.orEmpty() else old.selected,
                online = old.online - link.pin, filters = Filters()))
        }
        events.emit(Event.REMOVED)
    }

    fun inspectRepo(address: String, fingerprint: String, name: String) = work(Stage.VERIFY) {
        val link = checkNotNull(destination.value.link) { Issue.CONNECTION.name }
        val (url, embedded) = Repo.address(address)
        val external = Repo.normalizedPin(fingerprint)
        require(embedded.isBlank() || external.isBlank() || embedded == external) { Issue.BAD_PIN.name }
        val expected = external.ifEmpty { embedded }.ifEmpty { if (url == Repo.OFFICIAL.url) OFFICIAL_PIN else "" }
        require(link.state.sources.repos.none { it.url == url }) { Issue.DUPLICATE.name }
        val info = withContext(Dispatchers.IO) { catalog.store.inspect(url, expected) }
        val title = name.singleLine(80).ifBlank { if (url == Repo.OFFICIAL.url) "F-Droid" else URI(url).host }
        require(destination.value.selected == link.pin) { Issue.WRONG_DEVICE.name }
        found.value = Found(Repo(url, info.fingerprint, title).validated(), info.count, expected.isNotEmpty(), link.pin)
    }

    fun addRepository(verified: Found) = appendRepository(verified.devicePin, verified.repo) {
        require(found.value == verified) { Issue.BAD_REPO.name }
    }

    fun enableAlternative(link: Link, option: Repo) = appendRepository(link.pin, option.copy(enabled = true)) {
        require(option in link.state.sources.alternatives(link.state.device.platform)) { Issue.BAD_REPO.name }
    }

    private fun appendRepository(pin: String, repo: Repo, checkSelection: () -> Unit) = editSources(pin) { link ->
        // The last heartbeat can have expired while reviewing the fingerprint.
        // Re-read before appending so another phone's changes are preserved.
        checkSelection()
        val fresh = readStatus(link)
        remember(fresh)
        require(destination.value.selected == fresh.pin) { Issue.WRONG_DEVICE.name }
        checkSelection()
        val proposed = fresh.state.sources.proposeAddition(repo) ?: return@editSources fresh
        withContext(Dispatchers.IO) { remote.sync(fresh, proposed) }
    }

    fun applySources(original: Link, repos: List<Repo>) = editSources(original.pin) { link ->
        // Destructive edits must still match the exact revision the user saw.
        val proposed = original.state.sources.propose(repos)
        withContext(Dispatchers.IO) { remote.sync(link, proposed) }
    }

    private fun editSources(pin: String, edit: suspend (Link) -> Link) = work(Stage.SYNC) {
        lock(pin).withLock {
            val link = requireNotNull(destination.value.link?.takeIf { it.pin == pin }) { Issue.WRONG_DEVICE.name }
            try {
                remember(edit(link))
                found.value = null
            } catch (e: Exception) {
                if (e.issue() in listOf(Issue.CONNECTION, Issue.TIMEOUT, Issue.CERTIFICATE)) {
                    destination.update { it.copy(online = it.online - pin) }
                }
                throw e
            }
        }
        events.emit(Event.REPOS)
    }

    fun choose(row: Listing) {
        val link = destination.value.link ?: return
        selection.value?.archive?.file?.delete()
        selection.value = Selection(row, pin = link.pin)
    }

    fun updateCompanion(link: Link) = work(Stage.VALIDATE) {
        val current = destination.value
        val peer = checkNotNull(current.links.firstOrNull { it.pin == link.pin && it.pin in current.online }) {
            Issue.CONNECTION.name
        }
        if (current.selected != peer.pin) save(current.copy(selected = peer.pin, filters = Filters()))
        val archive = withContext(Dispatchers.IO) { app.prepareCompanionUpdate(peer.state.device) }
        selection.value = Selection(archive = archive, pin = peer.pin, companionUpdate = true)
    }

    fun share(uri: Uri?) {
        when {
            busy.value != null || selection.value != null || sharedFile.value != null -> error.value = Issue.BUSY
            uri == null || uri.scheme != "content" || uri.authority.isNullOrBlank() -> error.value = Issue.INVALID_APK
            else -> sharedFile.value = uri
        }
    }

    fun choose(uri: Uri) = work(Stage.VALIDATE) {
        val link = checkNotNull(destination.value.link) { Issue.CONNECTION.name }
        val archive = withContext(Dispatchers.IO) {
            val file = File.createTempFile("out-", ".apk", app.cacheDir)
            try {
                require(uri.scheme == "content") { Issue.INVALID_APK.name }
                app.contentResolver.openInputStream(uri)?.use { it.copyChecked(file, MAX_APK) }
                    ?: error(Issue.INVALID_APK.name)
                app.inspectForReceiver(file, link.state.device)
            } catch (e: Exception) {
                file.delete()
                throw e
            }
        }
        selection.value = Selection(archive = archive, pin = link.pin)
    }

    fun discardSelection() {
        selection.value?.archive?.file?.delete()
        selection.value = null
    }

    private var transfer: TransferStop? = null
    fun cancelTransfer() {
        val token = transfer ?: return
        viewModelScope.launch(Dispatchers.IO) { token.cancel() }
    }

    fun send(chosen: Selection, allowGeneric: Boolean) = work(Stage.SEND) {
        require(selection.value == chosen) { Issue.REPO_CONFLICT.name }
        val link = checkNotNull(destination.value.link) { Issue.CONNECTION.name }
        require(link.pin == chosen.pin) { Issue.WRONG_DEVICE.name }
        val platform = link.state.device.platform
        require(chosen.dedicated(platform) || allowGeneric) { Issue.INCOMPATIBLE.name }
        val row = chosen.row
        val file = chosen.archive?.file ?: File.createTempFile("out-", ".apk", app.cacheDir)
        val stop = TransferStop()
        transfer = stop
        try {
            val archive = chosen.archive ?: withContext(Dispatchers.IO) {
                checkNotNull(row)
                require(row.repo in link.state.sources.repos && row.repo.enabled) { Issue.REPO_CONFLICT.name }
                catalog.store.download(row, file, stop) { busy.value = it }
                stop.checkActive()
                busy.value = Transfer(Stage.VALIDATE)
                app.inspectForReceiver(file, link.state.device, row)
            }
            // A refresh can finish during review or download. Never substitute APKs after
            // confirmation. Require a fresh review when a matching build became available.
            if (!archive.dedicated) {
                val latest = catalog.library.value.catalog
                require(latest.alternative(archive.app.id, archive.app.signer, platform) == null &&
                    (row == null || latest.find(row.app.id, row.repo.key)?.release?.file?.hash == archive.hash)) {
                    Issue.REPO_CONFLICT.name
                }
            }
            lock(link.pin).withLock {
                val updated = withContext(Dispatchers.IO) {
                    val recipient = if (chosen.companionUpdate) {
                        val fresh = remote.sync(link)
                        require(fresh.state.device.platform.packageId == archive.app.id) { Issue.WRONG_DEVICE.name }
                        require(fresh.state.device.hasCompanionUpdate) { Issue.DOWNGRADE.name }
                        fresh
                    } else link
                    remote.send(recipient, archive.offer(row?.repo?.key.orEmpty()), file, stop) {
                        busy.value = Transfer(Stage.SEND, it, file.length(), link.name)
                    }
                }
                remember(updated)
            }
            events.emit(Event.SENT)
        } finally {
            transfer = null
            file.delete()
            selection.value = null
        }
    }
}
