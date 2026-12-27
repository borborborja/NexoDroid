package org.fweardroid.core

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

interface TargetHost {
    val gate: PairingGate
    val inbox: File
    fun controller(pin: String): Controller?
    fun approve(request: Approval): Boolean
    fun authorize(request: Approval)
    fun forget(pin: String)
    fun status(): Snapshot
    fun changeSources(phone: Controller, sources: Sources)
    fun canReceive(offer: Offer)
    fun receive(phone: Controller, offer: Offer, file: File)
    fun receiving(progress: Transfer?) {}
}

/** One bounded request per authenticated connection. No shell, arbitrary URL or filesystem operations. */
class LinkServer(
    identity: Identity,
    private val host: TargetHost,
    port: Int = LINK_PORT,
    bindHost: String = "0.0.0.0"
) : Closeable {
    private val pin = identity.pin
    private val executor = ThreadPoolExecutor(0, 5, 15, TimeUnit.SECONDS, SynchronousQueue())
    private val sockets = ConcurrentHashMap.newKeySet<SSLSocket>()
    private val transfer = AtomicBoolean()
    private val listener = (identity.context { host.controller(it) != null || host.gate.isOpen() }
        .serverSocketFactory.createServerSocket() as SSLServerSocket).apply {
        needClientAuth = true
        reuseAddress = true
        bind(InetSocketAddress(bindHost, port), 5)
    }
    val actualPort = listener.localPort

    init {
        thread(name = "FWD-listener", isDaemon = true) {
            while (!listener.isClosed) {
                val socket = try { listener.accept() as SSLSocket } catch (_: IOException) { break }
                sockets += socket
                try {
                    executor.execute {
                        val expiry = socket.closeAfter(620)
                        try {
                            socket.use {
                                it.soTimeout = 12_000
                                it.modernTls()
                                it.startHandshake()
                                val channel = Channel(it)
                                try {
                                    serve(channel, socket)
                                } catch (e: Exception) {
                                    val reason = when (e) {
                                        is IllegalArgumentException, is IllegalStateException -> e.message?.singleLine(220)
                                        else -> null
                                    }
                                    channel.reply(Reply(error = reason ?: Issue.CONNECTION.name))
                                }
                            }
                        } catch (_: Exception) {
                            // Dropped client, failed TLS handshake or malformed frame. No private data is logged.
                        } finally {
                            expiry.cancel(false)
                            sockets -= socket
                        }
                    }
                } catch (_: RejectedExecutionException) {
                    sockets -= socket
                    socket.close()
                }
            }
        }
    }

    private fun serve(channel: Channel, socket: SSLSocket) {
        val frame = channel.request()
        if (frame.action == Action.PAIR) {
            val phone = Controller(channel.peer, frame.name.singleLine().ifBlank { "Android" })
            val proof = PairingProof(channel.peer, pin)
            require(frame.commitment.matches(SHA256)) { Issue.PROTOCOL.name }
            val expires = host.gate.consume(frame.ticket)
            val challenge = randomToken()
            channel.reply(Reply(challenge = challenge))
            val reveal = channel.request()
            require(reveal.action == Action.REVEAL && proof.commit(reveal.ticket) == frame.commitment) { Issue.CERTIFICATE.name }
            val approval = Approval(phone, proof.compare(reveal.ticket, challenge), expires)
            check(host.approve(approval)) { Issue.DECLINED.name }
            // A cancelled or disconnected phone must not acquire access if the user later taps Allow.
            channel.reply(Reply())
            check(channel.request().action == Action.CONFIRM) { Issue.DECLINED.name }
            host.authorize(approval)
            check(host.controller(channel.peer) != null) { Issue.DECLINED.name }
        } else {
            val phone = checkNotNull(host.controller(channel.peer)) { Issue.CERTIFICATE.name }
            when (frame.action) {
                Action.SOURCES -> host.changeSources(phone, requireNotNull(frame.sources))
                Action.SEND -> {
                    val offer = requireNotNull(frame.offer).also { it.validate() }
                    check(transfer.compareAndSet(false, true)) { Issue.BUSY.name }
                    try {
                        host.canReceive(offer)
                        val file = File.createTempFile("inbox-", ".apk", host.inbox)
                        try {
                            socket.soTimeout = 45_000
                            channel.reply(Reply())
                            channel.receive(file, offer) {
                                host.receiving(Transfer(Stage.RECEIVE, it, offer.size, item = phone.name))
                            }
                            check(host.controller(channel.peer) != null) { Issue.CERTIFICATE.name }
                            host.receive(phone, offer, file)
                        } finally { file.delete() }
                    } finally {
                        host.receiving(null)
                        transfer.set(false)
                    }
                }
                Action.FORGET -> {
                    host.forget(channel.peer)
                    channel.reply(Reply())
                    return
                }
                Action.STATUS -> Unit
                Action.PAIR, Action.REVEAL, Action.CONFIRM -> error(Issue.PROTOCOL.name)
            }
        }
        check(host.controller(channel.peer) != null) { Issue.CERTIFICATE.name }
        channel.reply(Reply(host.status()))
    }

    override fun close() {
        listener.close()
        sockets.forEach { runCatching { it.close() } }
        executor.shutdownNow()
    }
}
