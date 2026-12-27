package org.fweardroid.phone

import android.content.Context
import android.os.Build
import com.android.apksig.ApkVerifier
import com.android.apksig.apk.ApkUtils
import com.android.apksig.internal.apk.AndroidBinXmlParser
import org.fweardroid.core.*
import org.fweardroid.shared.ApkMetadata
import org.fweardroid.shared.Archive
import org.fweardroid.shared.inspectApk
import org.fweardroid.shared.ownPackage
import java.io.DataInputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.ZipFile

fun Context.inspectForReceiver(file: File, device: Device, expected: Listing? = null, offer: Offer? = null): Archive =
    inspectApk(file, device, expected, offer, ::readNewerApk)

val Device.hasCompanionUpdate: Boolean
    get() = api > 0 && build in 1 until BuildConfig.VERSION_CODE

/** Reuse the bundled installer over the existing link. Never accept a file path from the peer. */
fun Context.prepareCompanionUpdate(device: Device): Archive {
    require(device.hasCompanionUpdate) { Issue.DOWNGRADE.name }
    val path = if (device.platform == Platform.WEAR) "wear.apk" else "tv.apk"
    val file = File.createTempFile("out-", ".apk", cacheDir)
    try {
        assets.open(path).use { it.copyChecked(file, MAX_APK) }
        val apk = inspectForReceiver(file, device)
        val phone = ownPackage()
        require(apk.dedicated && apk.app.id == device.platform.packageId) { Issue.WRONG_DEVICE.name }
        require(apk.app.signer == phone.signer && apk.app.code == phone.code) { Issue.SIGNATURE.name }
        // Android 8 cannot resolve @string/app_name in a newer Wear OS APK. Only
        // use the phone label for a verified companion bundled in this release.
        return if (apk.app.name == apk.app.id) apk.copy(app = apk.app.copy(name = phone.name)) else apk
    } catch (e: Exception) {
        file.delete()
        throw e
    }
}

/**
 * Old versions of PackageManager refuse to read archives whose minSdk exceeds the phone's API.
 * In that case only, verify the signature against the destination Android API using AOSP apksig.
 * The receiving device always repeats its own platform checks and uses the Android installer.
 */
internal fun readNewerApk(file: File, device: Device): ApkMetadata {
    val manifest = runCatching {
        ZipFile(file).use { zip ->
            val entry = requireNotNull(zip.getEntry("AndroidManifest.xml"))
            require(entry.size in 1..4_194_304)
            val bytes = ByteArray(entry.size.toInt())
            DataInputStream(zip.getInputStream(entry)).use {
                it.readFully(bytes)
                require(it.read() == -1)
            }
            ByteBuffer.wrap(bytes)
        }
    }.getOrNull() ?: error(Issue.INVALID_APK.name)
    val minApi = runCatching { ApkUtils.getMinSdkVersionFromBinaryAndroidManifest(manifest.duplicate()) }
        .getOrNull() ?: error(Issue.INVALID_APK.name)
    require(minApi > Build.VERSION.SDK_INT) { Issue.INVALID_APK.name }
    val api = if (device.api == 0) minApi else device.api
    require(api >= minApi) { Issue.INCOMPATIBLE.name }
    val verified = runCatching {
        ApkVerifier.Builder(file).setMinCheckedPlatformVersion(api).setMaxCheckedPlatformVersion(api)
            .build().verify()
    }.getOrNull() ?: error(Issue.SIGNATURE.name)
    val signer = verified.signerCertificates.singleOrNull()
    require(verified.isVerified && signer != null) { Issue.SIGNATURE.name }
    return runCatching {
        val id = ApkUtils.getPackageNameFromBinaryAndroidManifest(manifest.duplicate())
        val code = ApkUtils.getLongVersionCodeFromBinaryAndroidManifest(manifest.duplicate())
        val parser = AndroidBinXmlParser(manifest.duplicate())
        val features = mutableListOf<String>()
        val permissions = mutableListOf<String>()
        var version = code.toString()
        var name = id
        while (parser.next() != AndroidBinXmlParser.EVENT_END_DOCUMENT) {
            if (parser.eventType != AndroidBinXmlParser.EVENT_START_ELEMENT) continue
            if (parser.depth == 1) {
                require(parser.name == "manifest" && parser.attribute("split", android = false) == null)
                parser.attribute("versionName")?.let { version = it }
            }
            if (parser.depth != 2) continue
            when (parser.name) {
                "application" -> {
                    require(!parser.flag("isSplitRequired", false))
                    parser.attribute("label")?.let { name = it }
                }
                "uses-feature" -> if (parser.flag("required", true)) parser.attribute("name")?.let(features::add)
                "uses-permission", "uses-permission-sdk-23" -> parser.attribute("name")?.let(permissions::add)
                "uses-split" -> error(Issue.INVALID_APK.name)
            }
        }
        ApkMetadata(Installed(id, name.singleLine(100).ifBlank { id }, code, version.singleLine(),
            signer.encoded.sha256()), minApi, features, permissions)
    }.getOrElse { error(Issue.INVALID_APK.name) }
}

private fun AndroidBinXmlParser.index(key: String, android: Boolean = true): Int? =
    (0 until attributeCount).firstOrNull {
        getAttributeName(it) == key && getAttributeNamespace(it).orEmpty() ==
            if (android) "http://schemas.android.com/apk/res/android" else ""
    }

private fun AndroidBinXmlParser.attribute(key: String, android: Boolean = true) = index(key, android)
    ?.takeIf { getAttributeValueType(it) == AndroidBinXmlParser.VALUE_TYPE_STRING }?.let(::getAttributeStringValue)

private fun AndroidBinXmlParser.flag(key: String, default: Boolean) = index(key)
    ?.takeIf { getAttributeValueType(it) == AndroidBinXmlParser.VALUE_TYPE_BOOLEAN }?.let(::getAttributeBooleanValue) ?: default
