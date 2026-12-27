package org.fweardroid.phone

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.fweardroid.core.*
import org.fweardroid.shared.LocalIdentity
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
import java.nio.file.Files
import java.util.Locale
import java.util.zip.ZipFile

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
