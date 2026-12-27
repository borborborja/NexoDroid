package org.fweardroid.core

import kotlinx.serialization.encodeToString
import kotlin.test.*

class VariantTest {
    private val id = "com.bor_devs.shoplist"
    private val signer = "a".repeat(64)
    private val android = Release(Blob("/mobile.apk", "1".repeat(64), 4328777), "1.15.0", 11500,
        minApi = 24, signers = listOf(signer))
    private val watch = android.copy(file = Blob("/watch.apk", "2".repeat(64), 2232594),
        features = listOf(WATCH), minApi = 30)
    private val repo = Repo("https://example.test/repo", "b".repeat(64), "Alternative")
    private val device = Device("Watch", Platform.WEAR, 34, features = setOf(WATCH))
    private val local = Installed(id, "Haul", android.code, android.version, signer, dedicated = false)
    private fun app(vararg apks: Release) = App(id, "Haul", "", 0, apks.toList())

    @Test fun eitherOrderAndEqualVersionCodesAlwaysGiveTheWatchItsOwnApk() {
        for (code in listOf(11401L, 11500L, 12000L)) {
            val phone = android.copy(code = code)
            for (record in listOf(app(phone, watch), app(watch, phone))) {
                assertEquals(watch, record.best(device))
                assertNull(record.best(device.copy(api = 29)))
                assertNull(record.best(device.copy(features = setOf("android.hardware.touchscreen"))))
                assertNull(record.best(device, local.copy(signer = "b".repeat(64))))
                val single = listings(listOf(repo to listOf(record)), device).single()
                assertEquals(Platform.WEAR, single.variant)
                assertEquals(watch, single.release)
            }
        }
    }

    @Test fun equalCodeSwitchIsAvailableOnlyUntilARealDeviceBuildIsInstalled() {
        fun listing(installed: Installed) = listings(listOf(repo to listOf(app(android, watch))),
            device.copy(installed = listOf(installed))).single()
        for (code in listOf(11401L, 11500L)) {
            val row = listing(local.copy(code = code))
            assertTrue(row.hasUpdate)
            assertTrue(row.changesVariant)
            assertFalse(row.canReinstall)
        }
        val correct = listing(local.copy(dedicated = true))
        assertFalse(correct.hasUpdate)
        assertFalse(correct.changesVariant)
        assertFalse(correct.canReinstall)
        val newer = listing(local.copy(code = 12000))
        assertTrue(newer.variantTooOld)
        assertFalse(newer.hasUpdate)
        assertFalse(newer.canReinstall)
        val newerRows = CatalogListings(listOf(newer))
        assertNull(newerRows.alternative(id, signer, Platform.WEAR))
        val legacy = codec.decodeFromString<Installed>(
            """{"id":"$id","name":"Haul","code":11500,"version":"1.15.0","signer":"$signer"}""")
        assertNull(legacy.dedicated)
        assertFalse(listing(legacy).hasUpdate)
        assertTrue(listing(legacy).canReinstall)
        assertEquals(local, codec.decodeFromString<Installed>(codec.encodeToString(local)))
    }

    @Test fun aNativeInstallationCannotReceiveAPhoneOnlyUpdate() {
        val screenshots = app(android.copy(code = 12000)).copy(wearShots = listOf(android.file))
        val native = local.copy(dedicated = true)
        assertNull(screenshots.best(device, native))
        assertTrue(listings(listOf(repo to listOf(screenshots)), device.copy(installed = listOf(native))).isEmpty())
        val row = listings(listOf(repo to listOf(screenshots)), device).single()
        assertNull(row.variant)
        assertEquals(Support.SUGGESTED, row.support(Platform.WEAR))
    }

    @Test fun sameSignerWatchBuildWinsOverANewerGenericBuildAcrossSources() {
        val phone = android.copy(code = 12000)
        val sources = listOf(Repo.OFFICIAL to listOf(app(phone)), repo to listOf(app(watch)))
        for (order in listOf(sources, sources.reversed())) {
            for (installed in listOf(emptyList(), listOf(local), listOf(local.copy(dedicated = true)))) {
                val rows = rankCatalogs(order, device.copy(installed = installed), Repo.OFFICIAL.key)
                assertEquals(watch, rows.preferred.single().release)
                assertEquals(watch, rows.alternative(id, signer, Platform.WEAR)?.release)
                assertNull(rows.alternative(id, "0".repeat(64), Platform.WEAR))
                assertNull(rows.alternative(id, signer, Platform.TV))
                assertNull(rows.alternative(id, "", Platform.WEAR))
                if (installed.isEmpty()) assertEquals(phone, rows.focused.single().release)
                else assertTrue(rows.focused.isEmpty())
            }
        }
        val disabled = rankCatalogs(listOf(repo.copy(enabled = false) to listOf(app(watch))), device)
        assertNull(disabled.alternative(id, signer, Platform.WEAR))
    }

    @Test fun tvUsesTheSameRuleWithoutConfusingTheWatchApkForATvBuild() {
        val tv = Device("TV", Platform.TV, 34, features = setOf(LEANBACK), installed = listOf(local))
        val television = android.copy(features = listOf(LEANBACK))
        val row = listings(listOf(repo to listOf(app(watch, android, television))), tv).single()
        assertEquals(Platform.TV, row.variant)
        assertEquals(television, row.release)
        assertTrue(row.changesVariant)
    }
}
