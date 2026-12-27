package org.fweardroid.core

import kotlinx.serialization.encodeToString
import okhttp3.tls.HeldCertificate
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.*

class LinkTest {
    private fun identity() = HeldCertificate.Builder().commonName("FWD").build().let {
        Identity(it.keyPair.private, it.certificate)
    }
    private class FakeHost : TargetHost {
        var config = ReceiverConfig()
        val requests = CopyOnWriteArrayList<Approval>()
        var allowed = true
        var body = ""
        override val gate = PairingGate()
        override val inbox = Files.createTempDirectory("fwd").toFile()
        override fun controller(pin: String) = config.controllers.find { it.pin == pin }
        override fun approve(request: Approval): Boolean {
            requests.add(request)
            return allowed
        }
        override fun authorize(request: Approval) { config = config.authorize(request.phone) }
        override fun forget(pin: String) { config = config.forget(pin) }
        override fun status() = Snapshot(Device.preview(Platform.TV), config.sources)
        override fun changeSources(phone: Controller, sources: Sources) {
            config = config.copy(sources = config.sources.change(sources.revision, sources.repos))
        }
        override fun canReceive(offer: Offer) {}
        override fun receive(phone: Controller, offer: Offer, file: File) { body = file.readText() }
    }

    @Test fun persistedTimesMustSurviveAProcessRestart() {
        val status = Snapshot(Device.preview(Platform.WEAR), Sources(), Receipt("com.example.app", Outcome.REVIEW))
        val peer = Controller(identity().pin, "Another phone")
        val link = Link(identity().pin, Endpoint("10.0.2.20"), status)
        val serialized = codec.encodeToString(link)
        val config = codec.encodeToString(ReceiverConfig().authorize(peer))
        assertContains(serialized, "\"seen\"")
        assertContains(serialized, "\"time\"")
        assertContains(config, "\"since\"")
        assertEquals(link, codec.decodeFromString<Link>(serialized))
        assertEquals(peer, codec.decodeFromString<ReceiverConfig>(config).controllers.single())
    }

    @Test fun twoControllersSyncConflictsTransferAndRevoke() {
        val tv = identity()
        val a = identity()
        val b = identity()
        val host = FakeHost()
        host.config = host.config.bootstrap(Controller(a.pin, "Móvil A"))
        val clientA = LinkClient(a)
        val clientB = LinkClient(b)
        LinkServer(tv, host, port = 0, bindHost = "127.0.0.1").use { server ->
            val to = Endpoint("127.0.0.1", server.actualPort)
            val linkedA = clientA.sync(Link(tv.pin, to, host.status()))
            assertFails { clientB.sync(linkedA) }
            val ticket = host.gate.open().ticket
            val invite = Invitation.parse(Invitation(to, tv.pin, ticket).qr())
            val code = AtomicReference("")
            val linkedB = clientB.pair(invite.endpoint, invite.serverPin, invite.ticket, "Móvil B", code::set)
            assertEquals(host.requests.last().pin, code.get())
            assertEquals(2, host.config.controllers.size)
            assertFails { clientB.pair(to, tv.pin, ticket, "Repetido") {} }
            val empty = Sources(repos = emptyList())
            assertEquals(1L, clientB.sync(linkedB, empty).state.sources.revision)
            assertTrue(clientA.sync(linkedA).state.sources.repos.isEmpty())
            assertFails { clientA.sync(linkedA, empty) }
            val file = File(host.inbox, "test.apk").apply { writeText("dato verificado".repeat(12_000)) }
            val offer = Offer("org.example.test", 9, file.length(), file.sha256(), "a".repeat(64))
            assertFails { clientA.send(linkedA, offer.copy(hash = "0".repeat(64)), file) {} }
            assertEquals("", host.body)
            clientA.send(linkedA, offer, file) {}
            assertEquals(file.readText(), host.body)
            clientB.forget(linkedB)
            assertFails { clientB.sync(linkedB) }
            assertEquals(Platform.TV, clientA.sync(linkedA).state.device.platform)
            assertFails { clientA.sync(linkedA.copy(pin = b.pin)) }
            assertEquals(1, host.config.controllers.size)
        }
        host.inbox.deleteRecursively()
    }

    @Test fun cancelledPhoneGetsNoAccessAfterApproval() {
        val host = FakeHost()
        val phone = LinkClient(identity())
        LinkServer(identity(), host, 0, "127.0.0.1").use { server ->
            val to = Endpoint("127.0.0.1", server.actualPort)
            val manual = host.gate.open().manualCode
            assertFails { phone.pair(to, null, manual, "Android") { phone.cancelPairing() } }
        }
        assertTrue(host.config.controllers.isEmpty())
        host.inbox.deleteRecursively()
    }

    @Test fun bothIdentitiesContributeToThePin() {
        val phone = identity()
        val server = identity()
        val replacement = identity()
        val nonce = randomToken()
        val challenge = randomToken()
        val proof = PairingProof(phone.pin, server.pin)
        val pin = proof.compare(nonce, challenge)
        assertTrue(pin.matches(Regex("[0-9]{6}")))
        assertEquals(pin, PairingProof(phone.pin, server.pin).compare(nonce, challenge))
        assertNotEquals(proof.commit(nonce), PairingProof(replacement.pin, server.pin).commit(nonce))
        assertNotEquals(proof.commit(nonce), PairingProof(phone.pin, replacement.pin).commit(nonce))
        assertFails { proof.compare(nonce, "0") }
    }

    @Test fun manualInvitationDeclined() {
        val host = FakeHost().apply { allowed = false }
        LinkServer(identity(), host, 0, "127.0.0.1").use { server ->
            val to = Endpoint("127.0.0.1", server.actualPort)
            val manual = host.gate.open().manualCode
            assertFails { LinkClient(identity()).pair(to, null, manual, "Nuevo") {} }
            assertTrue(host.config.controllers.isEmpty())
            assertFalse(host.gate.isOpen())
        }
        host.inbox.deleteRecursively()
    }

    @Test fun ticketsAreEphemeralAndBounded() {
        var now = 0L
        val gate = PairingGate { now }
        val controller = Controller("a".repeat(64), "Teléfono")
        val first = gate.open()
        assertTrue(gate.isOpen())
        now += 121_000
        assertFails { gate.consume(first.ticket) }
        val next = gate.open()
        repeat(4) { assertFails { gate.consume("otro") } }
        assertFalse(gate.isOpen())
        assertFails { gate.consume(next.manualCode) }
        val qr = Invitation(Endpoint("192.168.10.11"), controller.pin, gate.open().ticket)
        assertEquals(qr, Invitation.parse(qr.qr()))
        listOf("https://example.com", qr.qr().replace("192.168.10.11", "1.1.1.1"),
            qr.qr().replace("192.168.10.11", "127.1"), "FWD1|a|x|1").forEach { assertFails { Invitation.parse(it) } }
    }

    @Test fun adbBootstrapOnlyOnce() {
        val a = Controller("a".repeat(64), "A")
        val b = Controller("b".repeat(64), "B")
        val first = ReceiverConfig().bootstrap(a)
        assertEquals(first, first.bootstrap(a))
        assertFails { first.bootstrap(b) }
        assertFails { first.forget(a.pin).bootstrap(a) }
        assertEquals(listOf(a, b), first.authorize(b).controllers)
    }
}
