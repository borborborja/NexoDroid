package org.fweardroid.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.text.Normalizer

const val PRODUCT_NAME = "NexoDroid"
val codec = Json { ignoreUnknownKeys = true }

enum class Platform(val label: String, val packageId: String) {
    WEAR("Wear OS", "org.fweardroid.wear"),
    TV("Android TV", "org.fweardroid.tv")
}

const val WATCH = "android.hardware.type.watch"
const val TV = "android.hardware.type.television"
const val LEANBACK = "android.software.leanback"
const val MAX_APK = 512L * 1024 * 1024
const val OFFICIAL_PIN = "43238d512c1e5eb2d6569f4a3afbf5523418b82e0a3ed1552770abb9a9c9ccab"
val SHA256 = Regex("[0-9a-f]{64}")
val PACKAGE = Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+")

fun Platform.declaredBy(features: Collection<String>) = when (this) {
    Platform.WEAR -> WATCH in features
    Platform.TV -> LEANBACK in features || TV in features
}

fun ByteArray.hex() = joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
fun ByteArray.sha256() = MessageDigest.getInstance("SHA-256").digest(this).hex()
fun File.sha256() = inputStream().use { it.digest() }

fun InputStream.digest(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val n = read(buffer)
        if (n < 0) return digest.digest().hex()
        digest.update(buffer, 0, n)
    }
}

private val controlCharacters = Regex("[\\p{Cc}\\p{Cf}]")
private val combiningMarks = Regex("\\p{Mn}+")
fun String.singleLine(limit: Int = 60) = replace(controlCharacters, " ").trim().take(limit)
fun String.searchKey(): String = Normalizer.normalize(lowercase(), Normalizer.Form.NFD)
    .replace(combiningMarks, "")

@Serializable
data class Installed(
    val id: String, val name: String, val code: Long, val version: String, val signer: String,
    // Relative to the receiver. Older peers and saved inventories have no manifest information.
    val dedicated: Boolean? = null
)

@Serializable
data class Device(
    val name: String,
    val platform: Platform,
    val api: Int = 0,
    val abis: List<String> = emptyList(),
    val features: Set<String> = emptySet(),
    val installed: List<Installed> = emptyList(),
    val canInstall: Boolean = false,
    val build: Int = 1
) {
    companion object {
        fun preview(platform: Platform) = Device(platform.label, platform)
    }
}

@Serializable
data class Repo(val url: String, val pin: String, val title: String, val enabled: Boolean = true) {
    @Transient val key: String = "$url $pin".toByteArray().sha256()
    // Repository names are user editable. Only the pinned index signer identifies F-Droid.
    val usesOfficialKey: Boolean get() = pin == OFFICIAL_PIN
    fun validated(): Repo {
        require(url == address(url).first && pin.matches(SHA256)) { Issue.BAD_REPO.name }
        require(title.isNotBlank() && title == title.singleLine(80)) { Issue.BAD_REPO.name }
        if (url == OFFICIAL.url) require(pin == OFFICIAL_PIN) { Issue.SIGNATURE.name }
        return this
    }

    /** Only relative index paths. No authority, encoded path traversal, queries or fragments. */
    fun resolve(path: String): String {
        val clean = path.removePrefix("/")
        require(clean.isNotBlank() && clean.length <= 2048 &&
            clean.none { it in "%?#\\:" || it.isISOControl() } &&
            clean.split('/').none { it == ".." || it == "." || it.isBlank() }) {
            Issue.BAD_REPO.name
        }
        return url.toHttpUrlOrNull()!!.newBuilder().addPathSegments(clean).build().toString()
    }

    companion object {
        val OFFICIAL = Repo("https://f-droid.org/repo", OFFICIAL_PIN, "F-Droid")

        fun address(raw: String): Pair<String, String> {
            require(raw.length <= 2048) { Issue.BAD_REPO.name }
            val value = raw.trim().replaceFirst(Regex("^fdroidrepos://", RegexOption.IGNORE_CASE), "https://")
            val parsed = value.toHttpUrlOrNull() ?: error(Issue.BAD_REPO.name)
            require(parsed.isHttps && parsed.username.isEmpty() && parsed.password.isEmpty() &&
                parsed.fragment == null && parsed.queryParameterNames.all { it == "fingerprint" } &&
                parsed.querySize <= 1) { Issue.BAD_REPO.name }
            val pin = normalizedPin(parsed.queryParameter("fingerprint").orEmpty())
            val base = parsed.newBuilder().query(null).build().toString().trimEnd('/')
            return when {
                base == "https://f-droid.org" || base == "https://f-droid.org/fdroid/repo" -> OFFICIAL.url
                parsed.encodedPath == "/" -> "$base/fdroid/repo"
                else -> base
            } to pin
        }

        fun normalizedPin(value: String): String {
            val result = value.lowercase().replace(Regex("[:\\s]"), "")
            require(result.isEmpty() || result.matches(SHA256)) { Issue.BAD_PIN.name }
            return result
        }
    }
}

@Serializable
data class Sources(val revision: Long = 0, val repos: List<Repo> = listOf(Repo.OFFICIAL)) {
    val enabled: List<Repo> get() = repos.filter { it.enabled }

    /** A controller validates its proposal, but only the receiver advances the revision. */
    fun propose(next: List<Repo>) = change(revision, next).copy(revision = revision)

    /** A lost reply can leave an already committed addition on the receiver. Never
     * replace a different key, change priority or re-enable a disabled source on retry. */
    fun proposeAddition(repo: Repo): Sources? {
        repo.validated()
        val existing = repos.firstOrNull { it.url == repo.url }
        if (existing != null && existing.pin == repo.pin && existing.enabled) return null
        return propose(repos + repo)
    }

    fun change(previousRevision: Long, next: List<Repo>): Sources {
        require(revision == previousRevision) { Issue.REPO_CONFLICT.name }
        require(next.size <= 32 && next.distinctBy { it.url }.size == next.size) {
            Issue.DUPLICATE.name
        }
        return Sources(revision + 1, next.map(Repo::validated))
    }
}

@Serializable
data class Blob(val path: String, val hash: String, val bytes: Long)

@Serializable
data class Release(
    val file: Blob,
    val version: String,
    val code: Long,
    val minApi: Int = 1,
    val maxApi: Int = 0,
    val abis: List<String> = emptyList(),
    val features: List<String> = emptyList(),
    val signers: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val permissions: List<String> = emptyList()
) {
    fun dedicated(platform: Platform) = platform.declaredBy(features)

    fun compatible(target: Device): Boolean {
        if (target.platform == Platform.TV && dedicated(Platform.WEAR)) return false
        if (target.platform == Platform.WEAR && dedicated(Platform.TV)) return false
        if (target.api > 0 && (target.api < minApi || maxApi > 0 && target.api > maxApi)) return false
        if (target.abis.isNotEmpty() && abis.isNotEmpty() && abis.none { it in target.abis }) return false
        return target.features.isEmpty() || features.all { it in target.features }
    }
}

@Serializable
data class App(
    val id: String,
    val name: String,
    val summary: String,
    val updated: Long,
    val releases: List<Release>,
    val description: String = "",
    val author: String = "",
    val license: String = "",
    val source: String = "",
    val icon: Blob? = null,
    val categories: List<String> = emptyList(),
    val wearShots: List<Blob> = emptyList(),
    val tvShots: List<Blob> = emptyList(),
    val preferredSigner: String = ""
) {
    fun shots(platform: Platform) = if (platform == Platform.WEAR) wearShots else tvShots

    fun best(target: Device, installed: Installed? = null): Release? {
        // A phone build can have a higher version code than its watch counterpart.
        val dedicated = installed?.dedicated == true || releases.any { it.dedicated(target.platform) }
        return releases.asSequence()
            .filter { (!dedicated || it.dedicated(target.platform)) && it.compatible(target) }
            .filter { installed == null || installed.signer.isNotEmpty() && installed.signer in it.signers }
            .maxWithOrNull(compareBy<Release> { preferredSigner in it.signers }.thenBy { it.code })
    }
}

enum class Support { NATIVE, SUGGESTED, OTHER }

data class Listing(val app: App, val repo: Repo, val release: Release, val installed: Installed?) {
    // Built on the catalog worker. Typing and sorting must not normalize the entire index per key.
    val titleKey = app.name.searchKey()
    internal val searchText = "$titleKey ${app.id} ${app.summary} ${app.author} ${app.categories.joinToString()}".searchKey()
    val variant = Platform.entries.firstOrNull(release::dedicated)
    // Some publishers give both APKs the same version code. Offer repair once, only when
    // the receiver actually reported an Android build without the target declaration.
    val changesVariant get() = variant != null && installed?.dedicated == false && release.code >= installed.code
    val variantTooOld get() = variant != null && installed?.dedicated == false && release.code < installed.code
    val hasUpdate get() = installed != null && (release.code > installed.code || changesVariant)
    val canReinstall get() = variant != null && installed != null && installed.dedicated == null && release.code == installed.code
    fun support(platform: Platform) = when {
        release.dedicated(platform) -> Support.NATIVE
        app.shots(platform).isNotEmpty() -> Support.SUGGESTED
        else -> Support.OTHER
    }
}

fun List<Listing>.search(query: String): List<Listing> {
    val terms = query.trim().searchKey().split(" ").filter { it.isNotBlank() }
    if (terms.isEmpty()) return this
    return filter { row -> terms.all(row.searchText::contains) }
}

/** Filter already ranked, compatible releases. */
fun List<Listing>.browse(query: String, platform: Platform, all: Boolean, repoKey: String = "") =
    search(query).filter {
        (repoKey.isEmpty() || it.repo.key == repoKey) && (all || it.support(platform) != Support.OTHER)
    }

data class CatalogListings(
    val preferred: List<Listing> = emptyList(),
    val focused: List<Listing> = emptyList()
) {
    fun forSource(key: String) = when {
        key.isEmpty() -> preferred
        focused.firstOrNull()?.repo?.key == key -> focused
        else -> emptyList()
    }

    // Never switch publishers underneath an open details screen after a refresh.
    fun find(id: String, key: String) = focused.firstOrNull { it.app.id == id && it.repo.key == key }
        ?: preferred.firstOrNull { it.app.id == id && it.repo.key == key }

    /** A local APK and a repository build can share a name without sharing a publisher. */
    fun alternative(id: String, signer: String, platform: Platform): Listing? {
        if (!signer.matches(SHA256)) return null
        return (preferred.asSequence() + focused.asSequence()).firstOrNull {
            it.app.id == id && it.variant == platform && it.release.signers.singleOrNull() == signer &&
                (it.installed == null || it.release.code >= it.installed.code)
        }
    }
}

fun listings(catalogs: List<Pair<Repo, List<App>>>, target: Device) =
    rankCatalogs(catalogs, target).preferred

fun rankCatalogs(catalogs: List<Pair<Repo, List<App>>>, target: Device, focus: String = ""): CatalogListings {
    val installed = target.installed.associateBy { it.id }
    val result = linkedMapOf<String, Listing>()
    val focused = mutableListOf<Listing>()
    for ((repo, catalog) in catalogs) {
        if (!repo.enabled) continue
        for (app in catalog) {
            val local = installed[app.id]
            val release = app.best(target, local) ?: continue
            val previous = result[app.id]
            val row = Listing(app, repo, release, local)
            if (repo.key == focus) focused.add(row)
            // Within one publisher a matching screen takes precedence over a generic APK,
            // even if the generic file is newer. Preserve source priority across publishers.
            val signer = release.signers.singleOrNull()
            val betterVariant = previous != null && previous.variant == null && row.variant == target.platform &&
                (local != null || signer != null && signer.matches(SHA256) && signer == previous.release.signers.singleOrNull())
            if (previous == null || betterVariant || (local != null && release.code > previous.release.code &&
                    row.support(target.platform) <= previous.support(target.platform))) {
                result[app.id] = row
            }
        }
    }
    val order = compareBy<Listing> { it.support(target.platform) }
        .thenByDescending { it.app.updated }.thenBy { it.app.name.lowercase() }
    // The same package ID can be a phone build upstream and a dedicated watch
    // build in another repo. Explicit browsing can show that repo's new apps.
    // Keep a single update candidate for an installed package in every view.
    val visible = focused.filter { it.installed == null || result[it.app.id] === it }
    return CatalogListings(result.values.sortedWith(order), visible.sortedWith(order))
}
