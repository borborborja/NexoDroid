package org.fweardroid.phone

import android.content.Context
import android.os.SystemClock
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbStream
import okhttp3.tls.HeldCertificate
import org.fweardroid.core.*
import org.fweardroid.shared.LocalIdentity
import org.fweardroid.shared.modelName
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.SocketTimeoutException
import java.util.Base64
import java.util.concurrent.TimeUnit

/** The ADB key is deliberately process-local. Only the mTLS identity survives a restart. */
private class BootstrapConnection : AbsAdbConnectionManager() {
    private val ephemeral = HeldCertificate.Builder().rsa2048().commonName("F-WearDroid")
        .duration(24, TimeUnit.HOURS).build()
    init {
        setApi(30)
        setTimeout(40, TimeUnit.SECONDS)
    }
    override fun getPrivateKey() = ephemeral.keyPair.private
    override fun getCertificate() = ephemeral.certificate
    override fun getDeviceName() = "F-WearDroid"
}

private const val END = "__FWD_COMMAND_COMPLETE__"

/**
 * An ADB CLSE packet can arrive while there is still queued output. Waiting for one
 * more blocking read in that case can hang the setup wizard. Use explicit completion
 * records and only read data that is already buffered by the ADB connection thread.
 */
private fun AdbStream.result(install: Boolean = false): String {
    val deadline = SystemClock.elapsedRealtime() + if (install) 90_000L else 20_000L
    val buffer = ByteArray(65536)
    val result = ByteArrayOutputStream()
    while (SystemClock.elapsedRealtime() < deadline) {
        if (isClosed) break
        val ready = available()
        if (ready == 0) {
            Thread.sleep(24)
            continue
        }
        val n = read(buffer, 0, minOf(ready, buffer.size))
        if (n < 0) break
        result.write(buffer, 0, n)
        require(result.size() <= 65536) { Issue.PROTOCOL.name }
        val text = result.toString("UTF-8")
        if (install) {
            if (text.lineSequence().any { it.trim() == "Success" }) return "Success"
            if ("Failure" in text || "Error:" in text) error(Issue.ADB_INSTALL.name)
        } else if (END in text) return text.substringBefore(END).trim()
    }
    if (SystemClock.elapsedRealtime() >= deadline) throw SocketTimeoutException()
    error(if (install) Issue.ADB_INSTALL.name else Issue.ADB_CONNECT.name)
}

object Bootstrap {
    private val adb by lazy { BootstrapConnection() }
    private fun shell(command: String) = adb.openStream("shell:$command; echo $END").use { it.result() }

    @Synchronized fun pair(endpoint: Endpoint, code: String) {
        endpoint.checkLocal()
        require(code.matches(Regex("[0-9]{6}"))) { Issue.WRONG_CODE.name }
        runCatching { check(adb.pair(endpoint.host, endpoint.port, code)) }
            .getOrElse { throw IllegalStateException(Issue.ADB_PAIR.name, it) }
    }

    /** Fixed Android services only. Never pass user-entered strings or remote frames to the shell. */
    @Synchronized fun install(
        context: Context, target: Platform, endpoint: Endpoint, allowInstaller: Boolean,
        progress: (Transfer) -> Unit
    ): Link {
        endpoint.checkLocal()
        val pkg = target.packageId
        val artifact = if (target == Platform.WEAR) "wear.apk" else "tv.apk"
        val file = File.createTempFile("agent", ".apk", context.cacheDir)
        try {
            progress(Transfer(Stage.CONNECT))
            context.assets.open(artifact).use { it.copyChecked(file, MAX_APK) }
            runCatching { check(adb.connect(endpoint.host, endpoint.port)) }
                .getOrElse { throw IllegalStateException(Issue.ADB_CONNECT.name, it) }
            val features = shell("pm list features")
            require(if (target == Platform.WEAR) WATCH in features else LEANBACK in features || TV in features) {
                Issue.WRONG_DEVICE.name
            }
            progress(Transfer(Stage.INSTALL))
            val install = adb.openStream("exec:cmd package install -r -S ${file.length()}").use { stream ->
                val buffer = ByteArray(minOf(adb.adbConnection!!.maxData, 65536))
                file.inputStream().use { input ->
                    var sent = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        stream.write(buffer, 0, n)
                        stream.flush()
                        sent += n
                        progress(Transfer(Stage.INSTALL, sent, file.length()))
                    }
                }
                stream.result(install = true)
            }
            check("Success" in install) { Issue.ADB_INSTALL.name }
            progress(Transfer(Stage.LINK))
            val name = Base64.getUrlEncoder().withoutPadding().encodeToString(modelName.toByteArray())
            val key = LocalIdentity.instance.pin
            val response = shell("am broadcast --receiver-foreground -n $pkg/org.fweardroid.receiver.BootstrapReceiver --es pin $key --es name $name")
            require("FWD-ERROR:CLAIMED" !in response) { Issue.CLAIMED.name }
            val peer = Regex("FWD1:([a-f0-9]{64})").find(response)?.groupValues?.get(1)
                ?: error(Issue.PROTOCOL.name)
            // Opt-in on the setup screen for wearable builds without an unknown-sources settings UI.
            if (allowInstaller && target == Platform.WEAR) {
                shell("appops set $pkg REQUEST_INSTALL_PACKAGES allow")
            }
            shell("am start -n $pkg/org.fweardroid.receiver.MainActivity")
            return Link(peer, Endpoint(endpoint.host), Snapshot(Device.preview(target), Sources()), seen = 0)
        } finally {
            runCatching { adb.disconnect() }
            file.delete()
        }
    }
}
