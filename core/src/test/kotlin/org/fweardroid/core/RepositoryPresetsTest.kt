package org.fweardroid.core

import kotlinx.serialization.encodeToString
import okhttp3.OkHttpClient
import java.nio.file.Files
import kotlin.test.*

class RepositoryPresetsTest {
    @Test fun optionsAreOfflineAndAbsentFromLegacySnapshots() {
        val sources = codec.decodeFromString<Sources>("{}")
        for (platform in Platform.entries) {
            val options = sources.alternatives(platform)
            assertTrue(options.size >= 5)
            val personal = options.single { it.url == "https://borborborja.github.io/fdroid/repo" }
            assertEquals("Borja · Apps", personal.title)
            assertEquals("d4d0019541d8043e98534a6ce28688bc205c8585eeda401dca66aa3de4134d5d", personal.pin)
            assertEquals(options.size, options.distinctBy { it.url }.size)
            for (repo in options) {
                assertFalse(repo.enabled)
                assertFalse(repo.usesOfficialKey)
                assertEquals(repo, repo.validated())
                assertEquals(repo.url to "", Repo.address(repo.url))
            }
        }
        assertEquals(listOf(Repo.OFFICIAL), sources.enabled)
        assertEquals("{}", codec.encodeToString(sources))
        val empty = codec.decodeFromString<Sources>("""{"revision":7,"repos":[]}""")
        assertTrue(empty.enabled.isEmpty())
        assertEquals(sources.alternatives(Platform.TV), empty.alternatives(Platform.TV))
        assertEquals(7, empty.revision)
    }

    @Test fun disabledSourcesCannotFetchOrSupplyApps() {
        val directory = Files.createTempDirectory("nexo-offline-").toFile()
        try {
            val http = OkHttpClient.Builder().addInterceptor { fail("Unexpected request to ${it.request().url}") }.build()
            val store = CatalogStore(directory, http)
            val options = Platform.entries.flatMap { Sources().alternatives(it) }.distinct()
            val sources = Sources().change(0, listOf(Repo.OFFICIAL) + options)
            assertEquals(listOf(Repo.OFFICIAL), sources.enabled)
            val app = App("org.example.app", "App", "", 0, listOf(Release(Blob("/app.apk", "a".repeat(64), 1), "1", 1)))
            for (repo in options) {
                assertFailsWith<IllegalArgumentException> { store.sync(repo, needFull = true) }
                assertTrue(listings(listOf(repo to listOf(app)), Device.preview(Platform.TV)).isEmpty())
            }
            assertTrue(directory.listFiles()!!.isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun enablingOneKeepsExistingPriorityAndOnlyChangesTheSelectedDevice() {
        val watch = Sources()
        val tv = Sources()
        val watchOnly = watch.alternatives(Platform.WEAR).single { it.url.contains("/wear/") }
        assertFalse(watchOnly in tv.alternatives(Platform.TV))
        val option = tv.alternatives(Platform.TV).first()
        val selected = option.copy(enabled = true)
        val proposal = assertNotNull(tv.proposeAddition(selected))
        val saved = tv.change(proposal.revision, proposal.repos)
        val otherPhone = codec.decodeFromString<Sources>(codec.encodeToString(saved))
        assertEquals(listOf(Repo.OFFICIAL, selected), otherPhone.enabled)
        assertNull(otherPhone.proposeAddition(selected))
        assertFalse(option in otherPhone.alternatives(Platform.TV))
        assertTrue(option in watch.alternatives(Platform.WEAR))
        assertEquals(listOf(Repo.OFFICIAL), watch.enabled)
        assertFails { saved.change(tv.revision, tv.repos) }
        val removed = saved.change(saved.revision, saved.repos - selected)
        assertTrue(option in removed.alternatives(Platform.TV))
        assertEquals(listOf(Repo.OFFICIAL), removed.enabled)
    }

    @Test fun existingAddressAlwaysWinsAndPresetsDoNotConsumeSlots() {
        val option = Sources().alternatives(Platform.TV).first()
        for (pin in listOf(option.pin, "1".repeat(64))) for (enabled in listOf(false, true)) {
            val custom = option.copy(title = "My repo", pin = pin, enabled = enabled)
            val configured = Sources(8, listOf(custom, Repo.OFFICIAL))
            assertTrue(configured.alternatives(Platform.TV).none { it.url == option.url })
            assertEquals(listOf(custom, Repo.OFFICIAL), configured.repos)
            if (!enabled || pin != option.pin) assertFails { configured.proposeAddition(option.copy(enabled = true)) }
        }
        val full = Sources().change(0, List(32) { option.copy(url = "https://example.org/repo/$it") })
        assertTrue(option in full.alternatives(Platform.TV))
        assertFails { full.proposeAddition(option.copy(enabled = true)) }
        assertEquals(32, full.repos.size)
    }

    @Test fun browsingAnAlternativePreservesPriorityAcrossPublishers() {
        val device = Device.preview(Platform.WEAR)
        val option = Sources().alternatives(Platform.WEAR).single { it.url.contains("/wear/") }
        val repo = option.copy(enabled = true)
        val signer = "a".repeat(64)
        val apk = Blob("/app.apk", "b".repeat(64), 100)
        val general = Release(apk, "1.0", 1, signers = listOf(signer))
        val watch = general.copy(code = 2, features = listOf(WATCH), signers = listOf("c".repeat(64)))
        val app = App("org.example.watch", "Phone", "", 0, listOf(general))
        val dedicated = app.copy(name = "Watch", releases = listOf(watch))
        val catalogs = listOf(Repo.OFFICIAL to listOf(app), repo to listOf(dedicated))
        val view = rankCatalogs(catalogs, device, repo.key)
        assertEquals(Repo.OFFICIAL, view.preferred.single().repo)
        assertEquals(dedicated, view.forSource(repo.key).single().app)
        assertTrue(view.forSource(Repo.OFFICIAL.key).isEmpty())
        assertEquals(watch, view.find(app.id, repo.key)?.release)
        assertEquals(general, view.find(app.id, Repo.OFFICIAL.key)?.release)
        assertNull(rankCatalogs(catalogs.take(1), device, repo.key).find(app.id, repo.key))
        assertTrue(rankCatalogs(catalogs, device).focused.isEmpty())
        assertTrue(rankCatalogs(catalogs, Device.preview(Platform.TV), repo.key).focused.isEmpty())
        assertTrue(rankCatalogs(listOf(option to listOf(dedicated)), device, option.key).focused.isEmpty())

        val installed = Installed(app.id, "Installed", 1, "1.0", watch.signers.single())
        val target = device.copy(installed = listOf(installed))
        val update = rankCatalogs(catalogs, target, repo.key)
        assertTrue(update.preferred.single().hasUpdate)
        assertSame(update.preferred.single(), update.focused.single())
        assertTrue(rankCatalogs(catalogs, target, Repo.OFFICIAL.key).focused.isEmpty())
        val foreign = device.copy(installed = listOf(installed.copy(signer = "f".repeat(64))))
        assertTrue(rankCatalogs(catalogs, foreign, repo.key).focused.isEmpty())
    }
}
