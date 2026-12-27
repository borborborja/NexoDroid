@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package org.fweardroid.core

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.Serializable
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

const val LINK_PORT = 42381
const val PAIR_SECONDS = 120L
const val PROTOCOL = 2

@Serializable
data class Endpoint(val host: String, val port: Int = LINK_PORT) {
    fun checkLocal(): Endpoint {
        val parts = host.split(".").map { it.toIntOrNull() }
        require(parts.size == 4 && parts.all { it != null && it in 0..255 } && parts.joinToString(".") == host &&
            (parts[0] == 10 || parts[0] == 172 && parts[1] in 16..31 || parts[0] == 192 && parts[1] == 168 ||
                parts[0] == 169 && parts[1] == 254 || parts[0] == 127) && port in 1..65535) {
            Issue.BAD_ADDRESS.name
        }
        return this
    }

    override fun toString() = "$host:$port"
    companion object {
        fun parse(input: String, default: Int = LINK_PORT): Endpoint {
            val value = input.trim()
            return Endpoint(value.substringBefore(':'), value.substringAfter(':', default.toString()).toIntOrNull() ?: 0).checkLocal()
        }
    }
}

private val random = SecureRandom()
private val b64 = Base64.getUrlEncoder().withoutPadding()
fun randomToken() = b64.encodeToString(ByteArray(16).also { random.nextBytes(it) })
fun newPin() = random.nextInt(1_000_000).toString().padStart(6, '0')
// Keep the order of digit groups unambiguous in right-to-left layouts.
fun String.prettyPin() = "\u2066" + chunked(3).joinToString(" ") + "\u2069"
private fun String.packHash() = b64.encodeToString(chunked(2).map { it.toInt(16).toByte() }.toByteArray())

/** Short enough to scan from a circular display. The long-term private key never leaves Android Keystore. */
data class Invitation(val endpoint: Endpoint, val serverPin: String, val ticket: String) {
    fun qr(): String = "FWD1|${endpoint.checkLocal()}|${serverPin.packHash()}|$ticket"
    companion object {
        fun parse(qr: String): Invitation {
            val fields = qr.split('|')
            require(qr.length < 200 && fields.size == 4 && fields[0] == "FWD1") { Issue.NEW_QR.name }
            val pin = Base64.getUrlDecoder().decode(fields[2]).hex()
            require(pin.matches(SHA256) && fields[3].matches(Regex("[a-zA-Z0-9_-]{22}"))) { Issue.NEW_QR.name }
            return Invitation(Endpoint.parse(fields[1]), pin, fields[3])
        }
    }
}

@Serializable
data class Controller(val pin: String, val name: String, @EncodeDefault val since: Long = System.currentTimeMillis())

@Serializable
data class ReceiverConfig(
    val controllers: List<Controller> = emptyList(),
    val sources: Sources = Sources(),
    val claimed: Boolean = false
) {
    /** This operation is exposed *only* to the permission-protected ADB bootstrap receiver. */
    fun bootstrap(controller: Controller): ReceiverConfig {
        require(controller.pin.matches(SHA256))
        if (controllers.any { it.pin == controller.pin }) return this
        require(!claimed && controllers.isEmpty()) { Issue.CLAIMED.name }
        return authorize(controller)
    }

    fun authorize(controller: Controller): ReceiverConfig {
        require(controller.pin.matches(SHA256) && controller.name.isNotBlank() && controller.name == controller.name.singleLine())
        val others = controllers.filterNot { it.pin == controller.pin }
        require(others.size < 12) { Issue.LIMIT.name }
        return copy(controllers = others + controller, claimed = true)
    }

    fun forget(pin: String) = copy(controllers = controllers.filterNot { it.pin == pin })
}

enum class Outcome { REVIEW, INSTALLING, INSTALLED, DECLINED, FAILED }

@Serializable
data class Receipt(val packageId: String, val outcome: Outcome, val message: String = "", @EncodeDefault val time: Long = System.currentTimeMillis())

@Serializable
data class Snapshot(val device: Device, val sources: Sources, val receipt: Receipt? = null)

@Serializable
data class Link(
    val pin: String,
    val endpoint: Endpoint,
    val state: Snapshot,
    @EncodeDefault val seen: Long = System.currentTimeMillis(),
    val alias: String = ""
) {
    val name get() = alias.ifBlank { state.device.name }
}

@Serializable
data class Offer(
    val id: String,
    val code: Long,
    val size: Long,
    val hash: String,
    val signer: String,
    val repoKey: String = ""
) {
    fun validate() {
        require(id.matches(PACKAGE) && id.length <= 255 && code >= 0 && size in 1..MAX_APK &&
            hash.matches(SHA256) && signer.matches(SHA256) && (repoKey.isEmpty() || repoKey.matches(SHA256))) {
            Issue.INVALID_APK.name
        }
    }
}

enum class Action { PAIR, REVEAL, CONFIRM, STATUS, SOURCES, SEND, FORGET }

@Serializable
data class RequestFrame(
    val action: Action,
    val protocol: Int = 0,
    val ticket: String = "",
    val name: String = "",
    val commitment: String = "",
    val sources: Sources? = null,
    val offer: Offer? = null
)

@Serializable
data class Reply(val state: Snapshot? = null, val challenge: String = "", val error: String = "")

data class PairingWindow(val ticket: String, val manualCode: String, val expires: Long)
data class Approval(val phone: Controller, val pin: String, val expires: Long)

/** Both screens derive their comparison number from the TLS identities and fresh nonces.
 * The controller commits before the receiver sends its nonce. No displayed PIN goes over the wire.
 * The QR path additionally verifies the full certificate fingerprint before sending the ticket.
 */
internal class PairingProof(private val phone: String, private val receiver: String) {
    private val context = "FWD-PAIR-$PROTOCOL|$phone|$receiver|"
    private fun valid(nonce: String) = require(nonce.matches(Regex("[a-zA-Z0-9_-]{22}"))) { Issue.PROTOCOL.name }

    fun commit(nonce: String): String {
        valid(nonce)
        return (context + nonce).toByteArray().sha256()
    }

    fun compare(nonce: String, challenge: String): String {
        valid(nonce)
        valid(challenge)
        val digest = (context + nonce + "|" + challenge).toByteArray().sha256()
        return (digest.take(12).toLong(16) % 1_000_000).toString().padStart(6, '0')
    }
}

/** Single-use invitation, monotonic expiry, at most one approval on the receiver at any time. */
class PairingGate(private val now: () -> Long = { TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) }) {
    private var window: PairingWindow? = null
    private var misses = 0

    @Synchronized fun open(): PairingWindow {
        misses = 0
        return PairingWindow(randomToken(), newPin(), now() + PAIR_SECONDS * 1000).also { window = it }
    }

    @Synchronized fun close() { window = null }
    @Synchronized fun isOpen() = window?.let { now() < it.expires } == true

    @Synchronized fun consume(ticket: String): Long {
        val current = window
        require(current != null && now() < current.expires) { Issue.NEW_QR.name }
        if (ticket != current.ticket && ticket != current.manualCode) {
            if (++misses >= 4) close()
            error(Issue.WRONG_CODE.name)
        }
        close()
        return now() + 60_000
    }
}
