package org.fweardroid.phone

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.fweardroid.core.*
import org.fweardroid.shared.CatalogModel
import org.fweardroid.shared.CatalogQuery
import org.fweardroid.shared.LocalIdentity
import org.fweardroid.shared.Library
import org.fweardroid.shared.localized
import org.fweardroid.shared.ownPackage
import org.fweardroid.shared.supportedLanguages
import org.fweardroid.shared.ltr
import org.fweardroid.shared.versionLabel
import org.fweardroid.shared.warningLabel
import org.fweardroid.shared.R.string as S
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.util.Locale
import java.util.zip.ZipFile
import kotlin.concurrent.thread

/** No device changes or network calls. The APKs under test are the actual embedded assets. */
@RunWith(AndroidJUnit4::class)
class PlatformTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun embedded(platform: Platform, test: (File) -> Unit) {
        val temp = File.createTempFile("companion", ".apk", context.cacheDir)
        try {
            context.assets.open(if (platform == Platform.WEAR) "wear.apk" else "tv.apk").use {
                it.copyChecked(temp, MAX_APK)
            }
            test(temp)
        } finally { temp.delete() }
    }

    private fun expect(issue: Issue, operation: () -> Unit) {
        val error = runCatching(operation).exceptionOrNull()
        assertNotNull(error)
        assertEquals(issue, error!!.issue())
    }

    @Test fun aDisconnectedReceiverIsNotReportedAsAnInvalidPairing() {
        val target = Device.preview(Platform.TV)
        val client = LinkClient(LocalIdentity.instance)
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            val link = Link("a".repeat(64), Endpoint("127.0.0.1", server.localPort), Snapshot(target, Sources()))
            val peer = thread { server.accept().use { it.getInputStream().read(ByteArray(4096)) } }
            val failure = runCatching { client.sync(link) }.exceptionOrNull()
            peer.join(3000)
            assertNotNull(failure)
            assertEquals(failure!!.stackTraceToString(), Issue.CONNECTION, failure.issue())
        }
    }

    @Test fun aSingleRepositoryViewDoesNotRequestAnUnrelatedFullIndex() {
        val repo = Repo("https://example.test/repo", "b".repeat(64), "Custom")
        val sources = Sources(repos = listOf(Repo.OFFICIAL, repo))
        val query = CatalogQuery(Device.preview(Platform.WEAR), sources, all = true, focus = repo.key)
        assertTrue(query.needsFull(repo))
        assertFalse(query.needsFull(Repo.OFFICIAL))
        assertTrue(query.copy(focus = "").needsFull(Repo.OFFICIAL))
        assertFalse(query.copy(all = false).needsFull(repo))
    }

    @Test fun aForcedFullRefreshSkipsEveryDisabledSource() = runBlocking {
        val device = Device.preview(Platform.WEAR)
        val options = Sources().alternatives(device.platform)
        val sources = Sources(repos = listOf(Repo.OFFICIAL.copy(enabled = false)) + options)
        val model = withTimeout(10_000) {
            withContext(Dispatchers.Main) {
                val model = CatalogModel(context, this)
                model.refresh(CatalogQuery(device, sources, all = true, focus = options.first().key),
                    force = true, full = true)
                model
            }
        }
        val library = model.library.value
        assertTrue(library.ready)
        assertTrue(library.rows.isEmpty())
        assertTrue(library.dates.isEmpty())
        assertTrue(library.errors.isEmpty())
        assertNull(library.loading)
    }

    @Test fun companionsAreSignedForTheirOwnScreen() {
        val signatures = mutableSetOf<String>()
        for (platform in Platform.entries) embedded(platform) { file ->
            val device = Device.preview(platform)
            val apk = context.inspectForReceiver(file, device)
            assertEquals(platform.packageId, apk.app.id)
            assertTrue(apk.dedicated)
            assertTrue(apk.app.signer.matches(SHA256))
            assertTrue("REQUEST_INSTALL_PACKAGES" in apk.permissions)
            signatures += apk.app.signer
            // A phone can be older than its destination. Verify the real receiver API too.
            val modern = context.inspectForReceiver(file, device.copy(api = 36))
            assertEquals(apk.app.id, modern.app.id)
            assertEquals(apk.app.signer, modern.app.signer)
            val other = Platform.entries.single { it != platform }
            expect(Issue.INCOMPATIBLE) { context.inspectForReceiver(file, Device.preview(other)) }
            expect(Issue.INCOMPATIBLE) { context.inspectForReceiver(file, device.copy(api = 25)) }
            expect(Issue.INCOMPATIBLE) { context.inspectForReceiver(file, device.copy(abis = listOf("unsupported"))) }
            ZipFile(file).use { zip ->
                assertNotNull(zip.getEntry("assets/official.jsonl"))
                assertNotNull(zip.getEntry("assets/licenses/LICENSE"))
            }
        }
        assertEquals(1, signatures.size)
    }

    @Test fun anExistingLinkCanUpgradeBothCompanionsWithoutAdb() {
        val phone = context.ownPackage()
        assertEquals(PRODUCT_NAME, phone.name)
        assertEquals(PRODUCT_NAME, context.getString(S.app_name))
        for (platform in Platform.entries) {
            // Version 0.1.0 omitted the default build number in stored snapshots.
            val old = codec.decodeFromString<Device>("""{"name":"old","platform":"${platform.name}","api":34}""")
            assertEquals(1, old.build)
            assertTrue(old.hasCompanionUpdate)
            assertFalse(Device.preview(platform).hasCompanionUpdate)
            val upgrade = context.prepareCompanionUpdate(old)
            try {
                assertEquals(platform.packageId, upgrade.app.id)
                assertEquals(phone.name, upgrade.app.name)
                assertEquals(phone.code, upgrade.app.code)
                assertEquals(phone.signer, upgrade.app.signer)
                assertTrue(upgrade.dedicated)
            } finally { upgrade.file.delete() }
            val current = old.copy(build = BuildConfig.VERSION_CODE)
            assertFalse(current.hasCompanionUpdate)
            expect(Issue.DOWNGRADE) { context.prepareCompanionUpdate(current) }
            expect(Issue.DOWNGRADE) { context.prepareCompanionUpdate(old.copy(build = BuildConfig.VERSION_CODE + 1)) }
        }
    }

    @Test fun installedSignersDowngradesAndIntegrityAreCheckedOnAndroid() = embedded(Platform.WEAR) { file ->
        val target = Device.preview(Platform.WEAR)
        val apk = context.inspectForReceiver(file, target)
        val newer = apk.app.copy(code = apk.app.code + 1)
        val other = apk.app.copy(signer = "0".repeat(64))
        val previous = apk.app.copy(code = apk.app.code - 1)
        assertEquals(apk.app.version.ltr(), apk.versionLabel(target))
        assertEquals("${previous.code} → ${apk.app.code}".ltr(),
            apk.versionLabel(target.copy(installed = listOf(previous))))
        assertEquals("older → ${apk.app.version}".ltr(),
            apk.versionLabel(target.copy(installed = listOf(previous.copy(version = "older")))))
        expect(Issue.DOWNGRADE) { context.inspectForReceiver(file, target.copy(installed = listOf(newer))) }
        expect(Issue.SIGNATURE) { context.inspectForReceiver(file, target.copy(installed = listOf(other))) }
        expect(Issue.HASH) { context.inspectForReceiver(file, target, offer = apk.offer().copy(hash = "0".repeat(64))) }
        assertEquals(apk.app, context.inspectForReceiver(file, target, offer = apk.offer()).app)
        file.writeText("a file with an apk extension")
        expect(Issue.INVALID_APK) { context.inspectForReceiver(file, target) }
    }

    @Test fun aGenericArchiveCannotMasqueradeAsAWatchApkOrOverwriteOne() {
        val target = Device.preview(Platform.WEAR)
        val file = File(InstrumentationRegistry.getInstrumentation().context.applicationInfo.sourceDir)
        val generic = context.inspectForReceiver(file, target)
        val app = generic.app
        assertFalse(generic.dedicated)
        val release = Release(Blob("/app.apk", generic.hash, file.length()), app.version, app.code,
            signers = listOf(app.signer), features = listOf(WATCH))
        val row = Listing(App(app.id, app.name, "", 0, listOf(release)), Repo.OFFICIAL, release, null)
        expect(Issue.INCOMPATIBLE) { context.inspectForReceiver(file, target, row) }
        val native = target.copy(installed = listOf(app.copy(dedicated = true)))
        expect(Issue.WRONG_VARIANT) { context.inspectForReceiver(file, native) }
        expect(Issue.WRONG_VARIANT) { context.inspectForReceiver(file, native, offer = generic.offer()) }
        assertFalse(context.inspectForReceiver(file, target.copy(installed = listOf(app.copy(dedicated = false)))).dedicated)
    }

    @Test fun aScreenSwitchKeepsThePublicVersionWhenOnlyTheInternalCodesDiffer() = embedded(Platform.WEAR) { file ->
        val target = Device.preview(Platform.WEAR)
        val parsed = context.inspectForReceiver(file, target)
        val wear = parsed.copy(app = parsed.app.copy(version = "1.91.0", code = 1000176))
        val phone = wear.app.copy(code = 176, dedicated = false)
        val release = Release(Blob("/wear.apk", wear.hash, file.length()), wear.app.version, wear.app.code,
            signers = listOf(wear.app.signer), features = listOf(WATCH))
        val row = Listing(App(phone.id, "Rumb", "", 0, listOf(release)), Repo.OFFICIAL, release, phone)
        assertEquals("1.91.0".ltr(), row.versionLabel())
        assertEquals(row.versionLabel(), wear.versionLabel(target.copy(installed = listOf(phone))))
        assertEquals("176 → 1000176".ltr(), row.copy(installed = phone.copy(dedicated = true)).versionLabel())
    }

    @Test fun aSharedPhoneApkCanRedirectToAReviewedBuildByTheSameSigner() = embedded(Platform.WEAR) { file ->
        val target = Device.preview(Platform.WEAR)
        val archive = context.inspectForReceiver(file, target)
        val app = archive.app
        val watch = Release(Blob("/wear.apk", archive.hash, file.length()), app.version, app.code,
            signers = listOf(app.signer), features = listOf(WATCH))
        val row = Listing(App(app.id, app.name, "", 0, listOf(watch)), Repo.OFFICIAL, watch, null)
        val library = Library(CatalogListings(listOf(row)))
        val correct = Selection(archive = archive, pin = "one")
        val mobile = correct.copy(archive = archive.copy(dedicated = false))
        assertTrue(correct.dedicated(Platform.WEAR))
        assertNull(correct.alternative(library, Platform.WEAR))
        assertFalse(mobile.dedicated(Platform.WEAR))
        assertEquals(row, mobile.alternative(library, Platform.WEAR))
        assertNull(mobile.alternative(library, Platform.TV))
        assertNull(mobile.alternative(Library(), Platform.WEAR))
        val other = mobile.copy(archive = archive.copy(dedicated = false, app = app.copy(signer = "b".repeat(64))))
        assertNull(other.alternative(library, Platform.WEAR))
        val catalog = Selection(row.copy(release = watch.copy(features = emptyList())), pin = "one")
        assertEquals(row, catalog.alternative(library, Platform.WEAR))
    }

    @Test fun packagedTranslationsAndDeviceKeyAreAvailable() {
        val languages = context.supportedLanguages()
        val words = languages.associateWith { lang -> context.localized(Locale.forLanguageTag(lang)).getString(S.compare) }
        assertEquals("¿Coinciden los números?", words["es"])
        assertEquals("هل يتطابق الرقمان؟", words["ar"])
        assertEquals("Do the numbers match?", words["en"])
        assertTrue(words.values.toSet().size >= languages.size - 2)
        assertNull(warningLabel("CustomRepoTag"))
        assertEquals("Registra y comunica tu actividad", context.localized(Locale.forLanguageTag("es"))
            .getString(checkNotNull(warningLabel("Tracking"))))
        assertTrue(LocalIdentity.instance.pin.matches(SHA256))
    }

    @Test fun bundledCatalogWorksOfflineForBothScreens() {
        val folder = Files.createTempDirectory(context.cacheDir.toPath(), "seed-test").toFile()
        try {
            val store = CatalogStore(folder)
            store.seed { context.assets.open("official.jsonl") }
            for (platform in Platform.entries) {
                val target = Device.preview(platform)
                val catalog = store.file(Repo.OFFICIAL).readCatalog(target, all = false)
                assertFalse(catalog.header.complete)
                assertTrue(catalog.header.hash.matches(SHA256))
                val rows = listings(listOf(Repo.OFFICIAL to catalog.apps), target)
                assertTrue(rows.any { it.support(platform) == Support.NATIVE })
                assertTrue(rows.all { it.release.file.hash.matches(SHA256) })
            }
        } finally { folder.deleteRecursively() }
    }
}
