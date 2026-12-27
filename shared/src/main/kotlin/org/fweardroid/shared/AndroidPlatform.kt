package org.fweardroid.shared

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.fweardroid.core.*
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import java.util.zip.ZipFile
import javax.security.auth.x500.X500Principal

object LocalIdentity {
    private const val ALIAS = "fwd-transport-v1"
    val instance by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!store.containsAlias(ALIAS)) {
            val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
            generator.initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                // TLS signs a precomputed transcript digest via the platform Keystore.
                .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256)
                .setCertificateSubject(X500Principal("CN=$PRODUCT_NAME"))
                .setCertificateNotBefore(Date(0))
                .setCertificateNotAfter(Date(System.currentTimeMillis() + 30L * 365 * 86400000))
                .build())
            generator.generateKeyPair()
        }
        Identity(store.getKey(ALIAS, null) as PrivateKey, store.getCertificate(ALIAS) as X509Certificate)
    }
}

@Suppress("DEPRECATION")
fun Context.lanAddress(): String? {
    val cm = getSystemService(ConnectivityManager::class.java)
    // A watch can have both a phone proxy and a direct WLAN. The phone needs a routable LAN address.
    cm.allNetworks.sortedByDescending {
        cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }.forEach { network ->
        val caps = cm.getNetworkCapabilities(network) ?: return@forEach
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return@forEach
        cm.getLinkProperties(network)?.linkAddresses?.map { it.address }?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { it.isSiteLocalAddress }?.hostAddress?.let { return it }
    }
    return runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter {
            it.isUp && (it.name.startsWith("wlan") || it.name.startsWith("eth"))
        }.flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()
}

val modelName: String get() = Build.MODEL.orEmpty().singleLine().ifBlank { "Android" }

@Suppress("DEPRECATION")
private val signingFlag: Int get() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
    else PackageManager.GET_SIGNATURES

@Suppress("DEPRECATION")
fun Context.ownPackage(): Installed = packageManager.getPackageInfo(packageName, signingFlag).details(packageManager)

@Suppress("DEPRECATION")
fun PackageInfo.details(pm: PackageManager): Installed {
    val sig = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures
    val code = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()
    val name = runCatching { applicationInfo?.loadLabel(pm)?.toString() }.getOrNull()
    return Installed(packageName, name.orEmpty().singleLine(100).ifBlank { packageName }, code,
        versionName.orEmpty().singleLine(), sig?.singleOrNull()?.toByteArray()?.sha256().orEmpty())
}

@Suppress("DEPRECATION")
private fun PackageInfo.requiredFeatures() = reqFeatures.orEmpty()
    .filter { it.flags and FeatureInfo.FLAG_REQUIRED != 0 }.mapNotNull { it.name }

@Suppress("DEPRECATION")
fun Context.inventory(platform: Platform): Device {
    val pm = packageManager
    val installed = pm.getInstalledPackages(signingFlag or PackageManager.GET_CONFIGURATIONS).asSequence()
        .filter { it.packageName != packageName &&
            (it.applicationInfo?.flags?.and(ApplicationInfo.FLAG_SYSTEM) ?: 0) == 0 }
        .map { it.details(pm).copy(dedicated = platform.declaredBy(it.requiredFeatures())) }
        .sortedBy { it.name.lowercase() }.toList()
    val features = pm.systemAvailableFeatures.mapNotNull { it.name }.toSet()
    return Device(modelName, platform, Build.VERSION.SDK_INT, Build.SUPPORTED_ABIS.toList(),
        features, installed, pm.canRequestPackageInstalls(), pm.getPackageInfo(packageName, 0).versionCode)
}

data class Archive(val file: File, val app: Installed, val hash: String, val permissions: List<String>, val dedicated: Boolean) {
    fun offer(key: String = "") = Offer(app.id, app.code, file.length(), hash, app.signer, key)
}

data class ApkMetadata(
    val app: Installed, val minApi: Int, val features: List<String>, val permissions: List<String>
)

@Suppress("DEPRECATION")
private fun PackageInfo.metadata(pm: PackageManager, file: File): ApkMetadata {
    val info = requireNotNull(applicationInfo) { Issue.INVALID_APK.name }
    info.sourceDir = file.absolutePath
    info.publicSourceDir = file.absolutePath
    require(splitNames.isNullOrEmpty()) { Issue.INVALID_APK.name }
    return ApkMetadata(details(pm), info.minSdkVersion, requiredFeatures(), requestedPermissions.orEmpty().toList())
}

@Suppress("DEPRECATION")
fun Context.inspectApk(
    file: File, device: Device, expected: Listing? = null, offer: Offer? = null,
    newerAndroid: ((File, Device) -> ApkMetadata)? = null
): Archive {
    val pm = packageManager
    require(file.length() in 1..MAX_APK) { Issue.TOO_LARGE.name }
    val hash = file.sha256()
    if (expected != null) require(expected.release.file.hash == hash) { Issue.HASH.name }
    val metadata = pm.getPackageArchiveInfo(file.absolutePath,
        signingFlag or PackageManager.GET_CONFIGURATIONS or PackageManager.GET_PERMISSIONS)?.metadata(pm, file)
        ?: newerAndroid?.invoke(file, device) ?: error(Issue.INVALID_APK.name)
    val entry = metadata.app
    require(entry.signer.matches(SHA256) && entry.id.matches(PACKAGE) && entry.id.length <= 255) {
        Issue.INVALID_APK.name
    }
    if (expected != null) {
        require(expected.app.id == entry.id && expected.release.code == entry.code &&
            (expected.release.signers.isEmpty() || entry.signer in expected.release.signers)) { Issue.SIGNATURE.name }
    }
    if (offer != null) require(entry.id == offer.id && entry.signer == offer.signer &&
        entry.code == offer.code && offer.hash == hash) { Issue.HASH.name }
    // The receiver omits itself from its user-app inventory, including for self-updates.
    val before = if (packageName == entry.id) ownPackage() else device.installed.find { it.id == entry.id }
    if (before != null) {
        require(before.signer == entry.signer) { Issue.SIGNATURE.name }
        require(entry.code >= before.code) { Issue.DOWNGRADE.name }
    }
    val abis = ZipFile(file).use { zip ->
        zip.entries().asSequence().map { it.name }.filter { it.startsWith("lib/") && it.endsWith(".so") }
            .map { it.substringAfter('/').substringBefore('/') }.distinct().toList()
    }
    val build = Release(Blob("", hash, file.length()), entry.version, entry.code, minApi = metadata.minApi,
        abis = abis, features = metadata.features)
    require(build.compatible(device)) { Issue.INCOMPATIBLE.name }
    val dedicated = build.dedicated(device.platform)
    // Neither a misleading index nor an old controller can silently replace a native app.
    require(dedicated || expected?.variant == null) { Issue.INCOMPATIBLE.name }
    require(dedicated || before?.dedicated != true) { Issue.WRONG_VARIANT.name }
    return Archive(file, entry, hash, metadata.permissions
        .filter { it.startsWith("android.permission.") }.map { it.removePrefix("android.permission.") },
        dedicated)
}
