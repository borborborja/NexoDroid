package org.fweardroid.phone

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.fweardroid.core.*
import org.fweardroid.shared.LocalIdentity
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Opt-in smoke tests for a disposable emulator pair. Only run with explicit -e arguments.
 * The target must have a fresh install for this phone, or an empty data directory.
 */
@RunWith(AndroidJUnit4::class)
class BootstrapTest {
    private val args get() = InstrumentationRegistry.getArguments()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun installAndLink() {
        assumeTrue(args.getString("testTarget") != null)
        val endpoint = Endpoint.parse(args.getString("testTarget")!!, 5555)
        val target = Platform.valueOf(args.getString("platform", "WEAR"))
        args.getString("pairPort")?.let {
            Bootstrap.pair(Endpoint(endpoint.host, it.toInt()), args.getString("code")!!)
        }
        val link = Bootstrap.install(context, target, endpoint, args.getString("installer") == "allow") {}
        assertTrue(link.pin.matches(SHA256))
        val client = LinkClient(LocalIdentity.instance)
        val linked = retry { client.sync(link) }
        assertEquals(target, linked.state.device.platform)
        assertTrue(linked.state.device.api > 0)
        assertTrue(linked.state.sources.repos.any { it.pin == OFFICIAL_PIN })
        if (args.getString("installer") == "allow") assertTrue(linked.state.device.canInstall)
        val testApk = args.getString("send") ?: return
        val file = File(context.filesDir, testApk)
        val verified = context.inspectForReceiver(file, linked.state.device)
        val result = client.send(linked, verified.offer(), file) {}
        assertEquals(Outcome.REVIEW, result.state.receipt?.outcome)
        assertEquals(verified.app.id, result.state.receipt?.packageId)
    }

    @Test fun readFDroidEntry() {
        assumeTrue(args.getString("verifyIndex") == "yes")
        val store = CatalogStore(File(context.cacheDir, "test"))
        val signed = store.inspect(Repo.OFFICIAL.url, OFFICIAL_PIN)
        assertEquals(OFFICIAL_PIN, signed.fingerprint)
        assertTrue(signed.index.bytes > 1_000_000)
    }

    private fun <T> retry(action: () -> T): T {
        repeat(15) {
            try { return action() } catch (_: Exception) { Thread.sleep(800) }
        }
        return action()
    }
}
