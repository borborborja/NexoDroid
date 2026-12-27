package org.fweardroid.core

import kotlinx.serialization.encodeToString
import java.io.*
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.*

/**
 * mTLS with device-local certificates, not public CAs. Both peers prove possession of a private key.
 * For new connections the QR pins the receiver. The receiver permits an unlisted certificate only
 * while a pairing window is open and rechecks authorization before every operation.
 */
class Identity(private val key: PrivateKey, private val certificate: X509Certificate) {
    val pin: String = certificate.encoded.sha256()
    private val keys = object : X509ExtendedKeyManager() {
        override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = "device"
        override fun chooseServerAlias(type: String?, issuers: Array<out Principal>?, socket: Socket?) =
            "device".takeIf { type?.startsWith(key.algorithm, ignoreCase = true) == true }
        override fun getClientAliases(type: String?, issuers: Array<out Principal>?) = arrayOf("device")
        override fun getServerAliases(type: String?, issuers: Array<out Principal>?) = arrayOf("device")
        override fun getCertificateChain(alias: String?) = arrayOf(certificate)
        override fun getPrivateKey(alias: String?) = key
    }

    fun context(trusted: (String) -> Boolean): SSLContext {
        val trust = object : X509TrustManager {
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = verify(chain)
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = verify(chain)
            private fun verify(chain: Array<out X509Certificate>?) {
                val cert = chain?.singleOrNull() ?: throw CertificateException(Issue.CERTIFICATE.name)
                cert.checkValidity()
                if (!trusted(cert.encoded.sha256())) throw CertificateException(Issue.CERTIFICATE.name)
            }
        }
        return SSLContext.getInstance("TLS").apply { init(arrayOf(keys), arrayOf(trust), null) }
    }
}

fun SSLSocket.peerPin() = session.peerCertificates.single().encoded.sha256()
fun SSLSocket.modernTls() {
    enabledProtocols = supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()
}

private const val MAX_FRAME = 2 * 1024 * 1024
private val deadlines = ScheduledThreadPoolExecutor(1) { r ->
    Thread(r, "FWD-deadlines").apply { isDaemon = true }
}.apply { removeOnCancelPolicy = true }

// SO_TIMEOUT covers reads only. A peer can also stop reading during a large write.
internal fun SSLSocket.closeAfter(seconds: Long) =
    deadlines.schedule({ runCatching { close() } }, seconds, TimeUnit.SECONDS)

class Channel(private val socket: SSLSocket) {
    private val input = DataInputStream(socket.inputStream.buffered(64 * 1024))
    private val output = DataOutputStream(socket.outputStream.buffered(64 * 1024))
    val peer = socket.peerPin()

    private fun read(): String {
        val size = input.readInt()
        require(size in 1..MAX_FRAME) { Issue.PROTOCOL.name }
        val payload = ByteArray(size)
        input.readFully(payload)
        return payload.toString(Charsets.UTF_8)
    }

    private fun write(message: String) {
        val payload = message.toByteArray()
        require(payload.size in 1..MAX_FRAME)
        output.writeInt(payload.size)
        output.write(payload)
        output.flush()
    }

    fun request(frame: RequestFrame) = write(codec.encodeToString(frame.copy(protocol = PROTOCOL)))
    fun request(): RequestFrame = codec.decodeFromString<RequestFrame>(read()).also {
        require(it.protocol == PROTOCOL) { Issue.PROTOCOL.name }
    }
    fun reply(frame: Reply) = write(codec.encodeToString(frame))
    fun reply(): Reply = codec.decodeFromString<Reply>(read()).also {
        if (it.error.isNotBlank()) throw IOException(it.error)
    }

    fun send(file: File, progress: (Long) -> Unit) {
        file.inputStream().use { source ->
            val buffer = ByteArray(64 * 1024)
            var done = 0L
            while (true) {
                val n = source.read(buffer)
                if (n < 0) break
                output.write(buffer, 0, n)
                done += n
                progress(done)
            }
            output.flush()
        }
    }

    fun receive(file: File, offer: Offer, progress: (Long) -> Unit) {
        offer.validate()
        val bounded = object : FilterInputStream(input) {
            var remaining = offer.size
            override fun read(bytes: ByteArray, off: Int, len: Int): Int {
                if (remaining == 0L) return -1
                val count = super.read(bytes, off, minOf(remaining, len.toLong()).toInt())
                if (count > 0) remaining -= count
                return count
            }
        }
        bounded.copyChecked(file, MAX_APK, offer.size, offer.hash, progress)
    }
}

class LinkClient(private val identity: Identity) {
    private val pairing = AtomicReference<SSLSocket?>()
    fun cancelPairing() { pairing.getAndSet(null)?.let { runCatching { it.close() } } }

    private enum class Mode(val readTimeout: Int, val deadline: Long = readTimeout / 1000L + 15L) {
        PAIR(75_000), STATUS(15_000), FORGET(10_000), SEND(90_000, 600L)
    }

    private fun <T> connect(to: Endpoint, pin: String?, mode: Mode, stop: TransferStop? = null, block: (Channel) -> T): T {
        to.checkLocal()
        if (pin != null) require(pin.matches(SHA256))
        val tls = identity.context { pin == null || it == pin }
        return (tls.socketFactory.createSocket() as SSLSocket).use { socket ->
            val isPairing = mode == Mode.PAIR
            if (isPairing) check(pairing.compareAndSet(null, socket)) { Issue.BUSY.name }
            val expiry = socket.closeAfter(mode.deadline)
            try {
                stop?.attach { socket.close() }
                socket.useClientMode = true
                socket.modernTls()
                socket.connect(InetSocketAddress(to.host, to.port), 4500)
                socket.soTimeout = 10_000
                socket.startHandshake()
                socket.soTimeout = mode.readTimeout
                val channel = Channel(socket)
                require(pin == null || channel.peer == pin) { Issue.CERTIFICATE.name }
                block(channel)
            } catch (e: Exception) {
                stop?.checkActive()
                throw e
            } finally {
                stop?.detach()
                expiry.cancel(false)
                if (isPairing) pairing.compareAndSet(socket, null)
            }
        }
    }

    fun pair(to: Endpoint, serverPin: String?, ticket: String, name: String, displayPin: (String) -> Unit): Link {
        require(if (serverPin == null) ticket.matches(Regex("[0-9]{6}")) else ticket.length == 22) { Issue.WRONG_CODE.name }
        return connect(to, serverPin, Mode.PAIR) { channel ->
            val proof = PairingProof(identity.pin, channel.peer)
            val nonce = randomToken()
            channel.request(RequestFrame(Action.PAIR, ticket = ticket, name = name.singleLine(), commitment = proof.commit(nonce)))
            val challenge = channel.reply().challenge
            val number = proof.compare(nonce, challenge)
            channel.request(RequestFrame(Action.REVEAL, ticket = nonce))
            displayPin(number)
            channel.reply()
            channel.request(RequestFrame(Action.CONFIRM))
            Link(channel.peer, to, requireNotNull(channel.reply().state))
        }
    }

    fun sync(link: Link, sources: Sources? = null) = connect(link.endpoint, link.pin, Mode.STATUS) { channel ->
        channel.request(RequestFrame(if (sources == null) Action.STATUS else Action.SOURCES, sources = sources))
        link.copy(state = requireNotNull(channel.reply().state), seen = System.currentTimeMillis())
    }

    fun forget(link: Link) = connect(link.endpoint, link.pin, Mode.FORGET) { channel ->
        channel.request(RequestFrame(Action.FORGET))
        channel.reply()
    }

    fun send(link: Link, offer: Offer, file: File, stop: TransferStop? = null, progress: (Long) -> Unit): Link {
        offer.validate()
        require(file.length() == offer.size)
        return connect(link.endpoint, link.pin, Mode.SEND, stop) { channel ->
            channel.request(RequestFrame(Action.SEND, offer = offer))
            channel.reply()
            channel.send(file, progress)
            link.copy(state = requireNotNull(channel.reply().state), seen = System.currentTimeMillis())
        }
    }
}
