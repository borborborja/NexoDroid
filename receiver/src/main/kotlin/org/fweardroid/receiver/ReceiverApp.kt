package org.fweardroid.receiver

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.encodeToString
import org.fweardroid.core.*
import org.fweardroid.shared.*
import java.io.Closeable
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class ReceiverApp : Application() {
    val engine by lazy { ReceiverEngine(this) }
}

/** Only the shell and other privileged system components can send this explicit broadcast. */
class BootstrapReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        val app = context.applicationContext as ReceiverApp
        app.engine.scope.launch(Dispatchers.IO) {
            try {
                val pin = intent.getStringExtra("pin").orEmpty()
                val encoded = intent.getStringExtra("name").orEmpty()
                val name = Base64.getUrlDecoder().decode(encoded).toString(Charsets.UTF_8).singleLine().ifEmpty { "Android" }
                val publicId = LocalIdentity.instance.pin
                app.engine.bootstrap(Controller(pin, name))
                result.resultData = "FWD1:$publicId"
                result.resultCode = 1
            } catch (e: Exception) {
                result.resultData = "FWD-ERROR:${e.issue().name}"
                result.resultCode = 0
            } finally { result.finish() }
        }
    }
}

data class Prompt(val request: Approval, val response: CompletableFuture<Boolean>)
data class SearchOptions(val all: Boolean = false, val source: Repo? = null) {
    val key get() = source?.key.orEmpty()
}
data class Review(val apk: Archive, val from: String, val repository: String, val warnings: List<String>,
                  val officialSource: Boolean) {
    fun alternative(catalog: CatalogListings, platform: Platform) =
        if (apk.dedicated) null else catalog.alternative(apk.app.id, apk.app.signer, platform)
}

class ReceiverEngine(val app: ReceiverApp) : TargetHost {
    val platform = Platform.entries.single { it.packageId == app.packageName }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val catalog = CatalogModel(app, scope)
    private val prefs = app.getSharedPreferences("receiver", Context.MODE_PRIVATE)
    val config = MutableStateFlow(prefs.getString("config", null)?.let { codec.decodeFromString<ReceiverConfig>(it) } ?: ReceiverConfig())
    val inventory = MutableStateFlow(Device(modelName, platform))
    val searchOptions = MutableStateFlow(SearchOptions())
    override val gate = PairingGate { SystemClock.elapsedRealtime() }
    override val inbox = File(app.filesDir, "inbox").apply { mkdirs() }
    private val staged = inbox.resolve("review.apk")
    val review = MutableStateFlow<Review?>(null)
    val receipt = MutableStateFlow(prefs.getString("receipt", null)?.let { codec.decodeFromString<Receipt>(it) })
    val window = MutableStateFlow<PairingWindow?>(null)
    val prompt = MutableStateFlow<Prompt?>(null)
    val waitingForNetwork = MutableStateFlow(false)
    val address = MutableStateFlow<String?>(null)
    val error = MutableStateFlow<Issue?>(null)
    val progress = MutableStateFlow<Transfer?>(null)
    val confirmation = MutableStateFlow<Intent?>(null)
    val background = MutableStateFlow(false)
    val listening = MutableStateFlow(false)
    private val preparing = AtomicBoolean()
    private val ready = AtomicBoolean()
    private var listener: LinkServer? = null
    private var discovery: Closeable? = null
    private var localNetwork: Closeable? = null
    private var invitationJob: Job? = null
    private var stopJob: Job? = null
    @Volatile private var visible = false

    init {
        scope.launch(Dispatchers.IO) {
            inbox.listFiles()?.filter { it != staged }?.forEach { it.delete() }
            val device = app.inventory(platform)
            inventory.value = device
            if (staged.exists()) {
                runCatching {
                    val apk = app.inspectApk(staged, device)
                    check(prefs.getString("hash", "") == apk.hash)
                    // A self-update can restart the process before PackageInstaller delivers the result.
                    val installed = if (apk.app.id == app.packageName) app.ownPackage()
                        else device.installed.firstOrNull { it.id == apk.app.id }
                    if (installed != null && installed.code >= apk.app.code && installed.signer == apk.app.signer &&
                        (installed.dedicated == null || installed.dedicated == apk.dedicated) &&
                        receipt.value?.outcome == Outcome.INSTALLING) {
                        finishInstall(true)
                    } else {
                        if (receipt.value?.outcome == Outcome.INSTALLING && confirmation.value == null) {
                            // An interrupted session cannot be recommitted. Let the user review and try again.
                            clearSession(abandon = true)
                            record(Receipt(apk.app.id, Outcome.REVIEW))
                        }
                        check(receipt.value?.outcome in listOf(Outcome.REVIEW, Outcome.FAILED, Outcome.INSTALLING))
                        review.value = Review(apk, prefs.getString("from", "").orEmpty(), prefs.getString("repo", "").orEmpty(),
                            prefs.getStringSet("warnings", emptySet()).orEmpty().sorted(), prefs.getBoolean("officialSource", false))
                    }
                }.onFailure {
                    if (receipt.value?.outcome in listOf(Outcome.REVIEW, Outcome.INSTALLING)) {
                        finishInstall(false, it.issue(Issue.INVALID_APK))
                    }
                    staged.delete()
                }
            } else if (receipt.value?.outcome in listOf(Outcome.REVIEW, Outcome.INSTALLING)) {
                finishInstall(false, Issue.CANCELLED)
            }
            ready.set(true)
        }
        scope.launch {
            combine(inventory, config.map { it.sources }, searchOptions) { target, sources, search ->
                CatalogQuery(target, sources, search.all, search.key)
            }.distinctUntilChanged().collect { query ->
                if (query.target.api > 0) catalog.refresh(query)
            }
        }
    }

    fun foreground(active: Boolean) {
        visible = active
        manageConnection()
        if (!active) dismissPairing()
    }

    fun keepAlive(active: Boolean) {
        background.value = active
        manageConnection()
    }

    private fun manageConnection() {
        stopJob?.cancel()
        if (visible || background.value) {
            scope.launch(Dispatchers.IO) {
                runCatching { startListening() }.onFailure { error.value = it.issue(Issue.CONNECTION) }
                address.value = app.lanAddress()
            }
        } else {
            stopJob = scope.launch {
                delay(20_000)
                while (progress.value != null) delay(1000)
                withContext(Dispatchers.IO) { stopListening() }
            }
        }
    }

    @Synchronized private fun startListening() {
        if (listener != null) return
        if (!visible && !background.value) return
        val identity = LocalIdentity.instance
        listener = LinkServer(identity, this)
        discovery = register(app, identity.pin, LINK_PORT)
        listening.value = true
        if (config.value.controllers.isNotEmpty() || platform == Platform.TV) maintainLan()
    }

    @Synchronized private fun maintainLan() {
        if (listener == null || localNetwork != null) return
        localNetwork = app.watchLan(platform) {
            scope.launch(Dispatchers.IO) {
                val current = app.lanAddress()
                if (listening.value) address.value = current
            }
        }
    }

    @Synchronized private fun stopListening() {
        if (visible || background.value) return
        localNetwork?.close()
        localNetwork = null
        discovery?.close()
        listener?.close()
        listener = null
        discovery = null
        listening.value = false
    }

    fun refreshInventory() {
        scope.launch(Dispatchers.IO) { inventory.value = app.inventory(platform) }
    }

    @Synchronized private fun update(change: (ReceiverConfig) -> ReceiverConfig) {
        val next = change(config.value)
        check(prefs.edit().putString("config", codec.encodeToString(next)).commit())
        config.value = next
    }

    fun bootstrap(phone: Controller) = update { it.bootstrap(phone) }
    override fun controller(pin: String) = config.value.controllers.firstOrNull { it.pin == pin }
    override fun forget(pin: String) = update { it.forget(pin) }

    fun invite() {
        dismissPairing()
        if (!visible) return
        invitationJob = scope.launch {
            waitingForNetwork.value = true
            try {
                withContext(Dispatchers.IO) {
                    startListening()
                    maintainLan()
                    address.value = app.lanAddress()
                }
                // A sleeping Wi-Fi radio may take a few seconds. Do not spend ticket lifetime here.
                withTimeoutOrNull(12_000) { address.filterNotNull().first() }
                    ?: error(Issue.CONNECTION.name)
                if (visible) window.value = gate.open()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = e.issue(Issue.CONNECTION)
            } finally {
                waitingForNetwork.value = false
            }
        }
    }

    fun dismissPairing() {
        invitationJob?.cancel()
        invitationJob = null
        gate.close()
        window.value = null
        prompt.value?.response?.complete(false)
    }

    override fun approve(request: Approval): Boolean {
        val question = Prompt(request, CompletableFuture())
        check(prompt.compareAndSet(null, question)) { Issue.BUSY.name }
        window.value = null
        return try {
            val accepted = question.response.get(60, TimeUnit.SECONDS) && SystemClock.elapsedRealtime() < request.expires
            accepted
        } catch (_: java.util.concurrent.TimeoutException) {
            false
        } finally { prompt.compareAndSet(question, null) }
    }

    override fun authorize(request: Approval) = update {
        check(visible && SystemClock.elapsedRealtime() < request.expires) { Issue.DECLINED.name }
        it.authorize(request.phone)
    }

    override fun status(): Snapshot {
        val now = app.inventory(platform)
        inventory.value = now
        return Snapshot(now, config.value.sources, receipt.value)
    }

    override fun changeSources(phone: Controller, sources: Sources) = update {
        check(phone in it.controllers) { Issue.CERTIFICATE.name }
        it.copy(sources = it.sources.change(sources.revision, sources.repos))
    }

    fun localSources(original: Sources, repos: List<Repo>) {
        // Use the revision the person actually saw, not whatever another phone just wrote.
        val revision = original.revision
        scope.launch(Dispatchers.IO) {
            runCatching { update { it.copy(sources = it.sources.change(revision, repos)) } }
                .onFailure { error.value = it.issue() }
        }
    }

    override fun canReceive(offer: Offer) {
        check(ready.get() && review.value == null && !preparing.get()) { Issue.BUSY.name }
        check(inbox.usableSpace > offer.size + 16 * 1024 * 1024) { Issue.NO_SPACE.name }
        if (offer.repoKey.isNotEmpty()) require(config.value.sources.repos.any { it.enabled && it.key == offer.repoKey }) {
            Issue.REPO_CONFLICT.name
        }
    }

    override fun receiving(progress: Transfer?) { this.progress.value = progress }

    override fun receive(phone: Controller, offer: Offer, file: File) {
        canReceive(offer)
        val apk = app.inspectApk(file, app.inventory(platform), offer = offer)
        val verified = catalog.library.value.catalog.find(offer.id, offer.repoKey)
            ?.takeIf { it.release.file.hash == offer.hash }
        stage(apk, phone, verified, offer.repoKey)
    }

    @Synchronized private fun stage(apk: Archive, phone: Controller?, verified: Listing?, repoKey: String) {
        check(review.value == null) { Issue.BUSY.name }
        if (phone != null) check(controller(phone.pin) == phone) { Issue.CERTIFICATE.name }
        if (repoKey.isNotEmpty()) check(config.value.sources.repos.any { it.key == repoKey && it.enabled }) {
            Issue.REPO_CONFLICT.name
        }
        val sender = phone?.name.orEmpty()
        val source = verified?.repo?.title.orEmpty()
        // A sender-provided name or repository key alone cannot vouch for the APK.
        val officialSource = verified?.repo?.usesOfficialKey == true
        val warnings = verified?.release?.warnings.orEmpty().map { it.singleLine(80) }.distinct()
        val next = Receipt(apk.app.id, Outcome.REVIEW)
        Files.move(apk.file.toPath(), staged.toPath(), StandardCopyOption.REPLACE_EXISTING)
        check(prefs.edit().putString("from", sender).putString("repo", source).putString("hash", apk.hash)
            .putBoolean("officialSource", officialSource)
            .putStringSet("warnings", warnings.toSet()).putString("receipt", codec.encodeToString(next))
            .remove("session").commit()) { Issue.NO_SPACE.name }
        receipt.value = next
        review.value = Review(apk.copy(file = staged), sender, source, warnings, officialSource)
        if (!visible && background.value) runCatching { ConnectionService.notifyReview(app) }
    }

    @Volatile private var downloadStop: TransferStop? = null
    fun cancelDownload() {
        val stop = downloadStop ?: return
        scope.launch(Dispatchers.IO) { stop.cancel() }
    }

    fun download(row: Listing) {
        if (!ready.get() || review.value != null || !preparing.compareAndSet(false, true)) return
        val stop = TransferStop()
        downloadStop = stop
        scope.launch(Dispatchers.IO) {
            var file: File? = null
            try {
                file = File.createTempFile("get-", ".apk", inbox)
                require(row.repo in config.value.sources.repos && row.repo.enabled) { Issue.REPO_CONFLICT.name }
                catalog.store.download(row, file, stop) { progress.value = it }
                stop.checkActive()
                progress.value = Transfer(Stage.VALIDATE)
                val archive = app.inspectApk(file, app.inventory(platform), row)
                stage(archive, null, row, row.repo.key)
            } catch (e: Exception) {
                error.value = e.issue(Issue.INVALID_APK)
            } finally {
                file?.delete()
                downloadStop = null
                progress.value = null
                preparing.set(false)
            }
        }
    }

    private fun record(item: Receipt) {
        prefs.edit().putString("receipt", codec.encodeToString(item)).apply()
        receipt.value = item
    }

    @Synchronized fun decline() {
        val item = review.value ?: return
        if (preparing.get() || receipt.value?.outcome == Outcome.INSTALLING) return
        clearSession()
        record(Receipt(item.apk.app.id, Outcome.DECLINED))
        staged.delete()
        review.value = null
    }

    fun trackSession(id: Int) { check(prefs.edit().putInt("session", id).commit()) { Issue.NO_SPACE.name } }
    fun matchesSession(action: String?): Boolean {
        val id = prefs.getInt("session", -1)
        return id >= 0 && action == "${app.packageName}.INSTALL_$id" && receipt.value?.outcome == Outcome.INSTALLING
    }

    private fun clearSession(abandon: Boolean = false) {
        val id = prefs.getInt("session", -1)
        prefs.edit().remove("session").apply()
        confirmation.value = null
        if (abandon && id >= 0) runCatching { app.packageManager.packageInstaller.abandonSession(id) }
    }

    @Synchronized fun useAlternative(item: Review, row: Listing) {
        if (review.value != item || item.alternative(catalog.library.value.catalog, platform) != row) return
        decline()
        download(row)
    }

    @Synchronized fun install(item: Review) {
        if (review.value != item || item.alternative(catalog.library.value.catalog, platform) != null) return
        if (receipt.value?.outcome == Outcome.INSTALLING || !preparing.compareAndSet(false, true)) return
        progress.value = Transfer(Stage.INSTALL)
        scope.launch(Dispatchers.IO) {
            try {
                require(staged.sha256() == item.apk.hash) { Issue.HASH.name }
                record(Receipt(item.apk.app.id, Outcome.INSTALLING))
                app.startSession(item.apk)
            } catch (e: Exception) {
                finishInstall(false, e.issue(Issue.INSTALL_FAILED))
            } finally {
                progress.value = null
                preparing.set(false)
            }
        }
    }

    @Synchronized fun finishInstall(ok: Boolean, issue: Issue = Issue.INSTALL_FAILED) {
        val id = review.value?.apk?.app?.id ?: receipt.value?.packageId ?: return
        clearSession(abandon = issue == Issue.NO_INSTALLER && !ok)
        if (ok) {
            record(Receipt(id, Outcome.INSTALLED))
            review.value = null
            staged.delete()
            error.value = null
            refreshInventory()
        } else {
            record(Receipt(id, Outcome.FAILED, issue.name))
            error.value = issue
        }
    }
}
