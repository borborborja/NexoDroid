package org.fweardroid.core

import jdk.security.jarsigner.JarSigner
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import java.io.File
import java.nio.file.Files
import java.security.cert.CertificateFactory
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.*

class CatalogTest {
    private val dir = Files.createTempDirectory("fwd-catalog-").toFile()
    private val publisher = HeldCertificate.Builder().commonName("Test repository").build()
    private val fingerprint = publisher.certificate.encoded.sha256()
    private val watch = Device("Test watch", Platform.WEAR, 34, listOf("arm64-v8a"), setOf(WATCH))
    private val id = "org.example.timer"
    private val body = "package bytes".toByteArray()
    private val apk = Blob("/timer.apk", body.sha256(), body.size.toLong())

    @AfterTest fun cleanup() { dir.deleteRecursively() }

    // Sign synthetic v2 entries with an ephemeral JVM key. No network or real signing secrets required.
    private fun entry(index: ByteArray, time: Long, sign: Boolean = true, file: String = "entry.json",
                      previous: Long = 0, patch: ByteArray? = null): ByteArray {
        val patches = if (patch == null) "{}" else
            """{"$previous":{"name":"/diff/$previous.json","sha256":"${patch.sha256()}","size":${patch.size}}}"""
        val content = """{"timestamp":$time,"index":{"name":"/index-v2.json","sha256":"${index.sha256()}","size":${index.size},"numPackages":1},"diffs":$patches}"""
        val plain = dir.resolve("plain.jar")
        ZipOutputStream(plain.outputStream()).use {
            it.putNextEntry(ZipEntry(file))
            it.write(content.toByteArray())
            it.closeEntry()
        }
        if (!sign) return plain.readBytes()
        val path = CertificateFactory.getInstance("X.509").generateCertPath(listOf(publisher.certificate))
        val signer = JarSigner.Builder(publisher.keyPair.private, path).build()
        val signed = dir.resolve("signed.jar")
        ZipFile(plain).use { zip -> signed.outputStream().use { out -> signer.sign(zip, out) } }
        return signed.readBytes()
    }

    private fun version(n: Int, feature: String = WATCH, channel: String = "[]") = """
        {"file":{"name":"/timer.apk","size":${apk.bytes},"sha256":"${apk.hash}"},
         "manifest":{"versionCode":$n,"versionName":"1.$n","usesSdk":{"minSdkVersion":28},
            "nativecode":["arm64-v8a"],"signer":{"sha256":["$fingerprint"]},
            "features":[{"name":"$feature"},{"name":"android.hardware.camera","required":false}],
            "usesPermission":[{"name":"android.permission.INTERNET"}]},
         "releaseChannels":$channel}
    """.trimIndent()

    private fun index(time: Long) = """
        {"repo":{"timestamp":$time},"packages":{
          "$id":{"metadata":{"name":{"en-US":"Watch timer","es-ES":"Reloj"},
            "summary":{"es":"Temporizador","en-US":"Timer"},"description":{"en":"<p>Text &amp; text</p>"}},
            "versions":{"v1":${version(1)},"v2":${version(2)},"beta":${version(3, channel = """["Beta"]""")},
                "phone":${version(99, "android.hardware.touchscreen")}}}
        }}
    """.trimIndent().toByteArray()

    @Test fun signedEntryRequiresTheExpectedCertificateAndFilename() {
        val file = dir.resolve("entry.jar")
        file.writeBytes(entry(index(100), 100))
        val checked = signedEntry(file, fingerprint)
        assertEquals(100L, checked.timestamp)
        assertEquals(fingerprint, checked.fingerprint)
        assertEquals(index(100).sha256(), checked.index.hash)
        assertFails { signedEntry(file, OFFICIAL_PIN) }
        file.writeBytes(entry(index(100), 100, sign = false))
        assertFails { signedEntry(file) }
        file.writeBytes(entry(index(100), 100, file = "other.json"))
        assertFails { signedEntry(file) }
    }

    @Test fun streamingParserMatchesLocaleStableReleaseAndHardware() {
        val apps = mutableListOf<App>()
        val timestamp = parseIndex(index(22).inputStream().reader(), Locale.forLanguageTag("es-MX"), apps::add)
        assertEquals(22, timestamp)
        val app = apps.single()
        assertEquals("Reloj", app.name)
        assertEquals("Temporizador", app.summary)
        assertEquals("Text & text", app.description)
        val best = app.best(watch)!!
        assertEquals(2L, best.code) // Higher phone and beta version codes must not win.
        assertEquals(listOf("INTERNET"), best.permissions)
        assertEquals(listOf(WATCH), best.features)
        assertNull(app.best(watch.copy(abis = listOf("x86"))))
        assertNull(app.best(watch.copy(api = 27)))
        assertFalse(best.compatible(Device.preview(Platform.TV)))
        assertFalse(best.copy(maxApi = 30).compatible(watch))
        assertFalse(best.copy(features = listOf(LEANBACK)).compatible(watch))
        assertFalse(best.copy(features = listOf(TV)).compatible(watch))
        assertTrue(best.copy(features = listOf(LEANBACK)).dedicated(Platform.TV))
    }

    @Test fun searchUsesWordsAcrossLocalizedNamesAuthorsCategoriesAndIds() {
        val release = Release(apk, "1", 1, features = listOf(WATCH))
        val item = App(id, "Reloj Rápido", "Música", 0, listOf(release),
            author = "João", categories = listOf("Reproducción"))
        val rows = listings(listOf(Repo.OFFICIAL to listOf(item)), watch)
        assertEquals(id, rows.search("  JOAO  rapido MUSICA   ").single().app.id)
        assertEquals(id, rows.search("reproduccion example.timer").single().app.id)
        assertTrue(rows.search("reloj otro").isEmpty())
        assertSame(rows, rows.search("  "))
        assertEquals(Repo.OFFICIAL.key, codec.decodeFromString<Repo>(codec.encodeToString(Repo.serializer(), Repo.OFFICIAL)).key)
    }

    @Test fun installedSignerVersionsAndRepositoryOrder() {
        val local = Installed(id, "App", 1, "1", fingerprint)
        val other = local.copy(signer = "b".repeat(64))
        val release = Release(apk, "2", 2, features = listOf(WATCH), signers = listOf(fingerprint))
        val app = App(id, "App", "", 0, listOf(release))
        val own = Repo("https://example.test/repo", fingerprint, "Test")
        val high = app.copy(releases = listOf(release.copy(code = 6)))
        val catalogs = listOf(Repo.OFFICIAL to listOf(app), own to listOf(high))
        assertEquals(Repo.OFFICIAL, listings(catalogs, watch).single().repo)
        assertEquals(own, listings(catalogs.reversed(), watch).single().repo)
        val update = listings(catalogs, watch.copy(installed = listOf(local))).single()
        assertTrue(update.hasUpdate)
        assertEquals(6, update.release.code)
        assertTrue(listings(catalogs, watch.copy(installed = listOf(other))).isEmpty())
        assertFalse(listings(catalogs, watch.copy(installed = listOf(local.copy(code = 9)))).single().hasUpdate)
        assertTrue(listings(listOf(own.copy(enabled = false) to listOf(app)), watch).isEmpty())
    }

    @Test fun repositoryViewIncludesUnlabelledAppsButStillRequiresCompatibleHardware() {
        val (url, pin) = Repo.address("https://example.test/fdroid/repo?fingerprint=${fingerprint.uppercase()}")
        val repo = Repo(url, pin, "Custom").validated()
        assertEquals("https://example.test/fdroid/repo/entry.jar", repo.resolve("entry.jar"))
        assertEquals(fingerprint, repo.pin)
        val touch = "android.hardware.touchscreen"
        val source = dir.resolve("custom.json").apply {
            writeText("""{"repo":{"timestamp":100},"packages":{
                "$id":{"metadata":{"name":{"en-US":"Timer"}},"versions":{"v1":${version(1, touch)}}}
            }}""")
        }
        val entry = IndexEntry(100, Blob("/index-v2.json", source.sha256(), source.length()), fingerprint, 1)
        val cache = dir.resolve("custom.gz")
        compactIndex(source, entry, cache, Locale.US)
        val device = watch.copy(features = watch.features + touch)
        assertTrue(cache.readCatalog(device, false).apps.isEmpty())
        val row = listings(listOf(repo to cache.readCatalog(device, true).apps), device).single()
        assertEquals(id, row.app.id)
        assertEquals(Support.OTHER, row.support(Platform.WEAR))
        val rows = listOf(row)
        assertTrue(rows.browse("", Platform.WEAR, false, repo.key).isEmpty())
        assertTrue(rows.browse("", Platform.WEAR, true, Repo.OFFICIAL.key).isEmpty())
        assertEquals(rows, rows.browse("timer", Platform.WEAR, true, repo.key))
        assertTrue(rows.browse("missing", Platform.WEAR, true, repo.key).isEmpty())
        assertTrue(cache.readCatalog(watch, true).apps.isEmpty())
        assertTrue(cache.readCatalog(device.copy(abis = listOf("x86_64")), true).apps.isEmpty())
    }

    @Test fun rejectsIncompleteDownloadsAndKeepsLastVerifiedCatalog() {
        val source = dir.resolve("index.json").apply { writeBytes(index(50)) }
        val dest = dir.resolve("apps.fwd")
        fun metadata(time: Long) = IndexEntry(time, Blob("/index-v2.json", source.sha256(), source.length()), fingerprint, 1)
        compactIndex(source, metadata(50), dest)
        val previous = dest.sha256()
        val good = dest.readCatalog(watch, false)
        assertTrue(good.header.complete)
        assertEquals(id, good.apps.single().id)
        assertEquals(1, good.apps.single().releases.size)
        assertTrue(dest.readCatalog(Device.preview(Platform.TV), false).apps.isEmpty())
        assertFails { compactIndex(source, metadata(49), dest) }
        val signed = metadata(50)
        source.appendText("trailing data")
        assertFails { compactIndex(source, signed, dest) }
        assertFails { compactIndex(source, metadata(50), dest) }
        assertEquals(previous, dest.sha256())
        assertFails { signed.checkFresh(51, signed.index.hash) }
        assertFails { signed.checkFresh(50, "another index") }
        val partial = dir.resolve("partial.apk")
        assertFails { body.inputStream().copyChecked(partial, 1024, body.size + 1L) }
        assertFalse(partial.exists())
        assertFails { body.inputStream().copyChecked(partial, 5) }
        assertFalse(partial.exists())
        assertFails { body.inputStream().copyChecked(partial, 1024, hash = "0".repeat(64)) }
        assertFalse(partial.exists())
    }

    @Test fun realHttpsSyncVerifiesEntryIndexPackageAndRollback() {
        val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        val serverKeys = HandshakeCertificates.Builder().heldCertificate(cert).build()
        val clientKeys = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        val http = OkHttpClient.Builder().sslSocketFactory(clientKeys.sslSocketFactory(), clientKeys.trustManager).build()
        MockWebServer().use { server ->
            server.useHttps(serverKeys.sslSocketFactory(), false)
            server.start()
            fun serve(bytes: ByteArray) = server.enqueue(MockResponse().setBody(Buffer().write(bytes)))
            val catalog = CatalogStore(dir, http)
            val repo = Repo(server.url("/fdroid/repo").toString(), fingerprint, "Private repo")
            val current = index(100)
            val header = entry(current, 100)
            serve(header)
            serve(current)
            assertTrue(catalog.sync(repo))
            val saved = catalog.file(repo).sha256()
            assertEquals("/fdroid/repo/entry.jar", server.takeRequest().path)
            assertEquals("/fdroid/repo/index-v2.json", server.takeRequest().path)
            serve(header)
            assertFalse(catalog.sync(repo))
            val row = listings(listOf(repo to catalog.file(repo).readCatalog(watch, false).apps), watch).single()
            serve(body)
            val packageFile = dir.resolve("download.apk")
            catalog.download(row, packageFile)
            assertContentEquals(body, packageFile.readBytes())
            val stop = TransferStop()
            stop.cancel()
            assertEquals(Issue.CANCELLED, assertFails { catalog.download(row, packageFile, stop) }.issue())
            serve(ByteArray(body.size))
            assertFails { catalog.download(row, packageFile) }
            assertFalse(packageFile.exists())
            serve(entry(index(99), 99))
            assertEquals(Issue.OLD_INDEX, assertFails { catalog.sync(repo) }.issue())
            serve(entry(index(101), 101))
            serve(current)
            assertFails { catalog.sync(repo) }
            val pictures = ArtworkStore(dir.resolve("artwork"), http, capacity = body.size.toLong())
            val icon = apk.copy(path = "/icon.png")
            serve(body)
            val file = pictures.load(repo, icon)
            assertContentEquals(body, file.readBytes())
            val count = server.requestCount
            assertEquals(file, pictures.load(repo, icon))
            assertEquals(count, server.requestCount)
            file.writeBytes(ByteArray(body.size))
            serve(ByteArray(body.size))
            assertEquals(Issue.HASH, assertFails { pictures.load(repo, icon) }.issue())
            assertFalse(file.exists())
            assertFails { pictures.load(repo, icon.copy(bytes = Long.MAX_VALUE)) }
            assertFails { pictures.load(repo, icon.copy(hash = "../unsafe")) }
            assertFails { pictures.load(repo, icon.copy(path = "https://example.test/other.png")) }
            serve(body)
            pictures.load(repo, icon)
            val second = ByteArray(body.size)
            serve(second)
            pictures.load(repo, icon.copy(hash = second.sha256(), path = "/screen.png"))
            assertFalse(file.exists())
            assertEquals(saved, catalog.file(repo).sha256())
        }
    }

    @Test fun mergesLocaleReleaseAndPackageChangesAtomically() {
        val locale = Locale.forLanguageTag("es")
        val source = dir.resolve("index.json").apply { writeBytes(index(100)) }
        val catalog = dir.resolve("apps.fwd")
        val base = dir.resolve("apps.base")
        val patch = dir.resolve("diff.json")
        val original = IndexEntry(100, Blob("/index.json", source.sha256(), source.length()), fingerprint, 1)
        compactIndex(source, original, catalog, locale, base)
        fun diff(time: Long, change: String, count: Int): IndexEntry {
            patch.writeText("""{"repo":{"timestamp":$time},"packages":{$change}}""")
            return IndexEntry(time, Blob("/new.json", index(time).sha256(), 99999), fingerprint, count,
                mapOf(catalog.readHeader().timestamp to Blob("/diff.json", patch.sha256(), patch.length())))
        }
        fun apply(next: IndexEntry) = applyIndexDiff(patch, next, catalog.readHeader(), base, catalog, locale)
        fun listed() = catalog.readCatalog(watch, true).apps.associateBy { it.id }
        val addition = """"org.example.other":{"versions":{"v1":${version(4)}}}"""
        val update = """"$id":{"metadata":{"name":{"es-ES":null},"summary":{"es":"Hora"}},"versions":{"v2":null}}"""
        val next = diff(110, "$update,$addition", 2)
        assertFails { applyIndexDiff(patch, next, catalog.readHeader().copy(complete = false), base, catalog, locale) }
        apply(next)
        assertEquals(110, catalog.readHeader().timestamp)
        assertEquals(catalog.readHeader(), base.readHeader())
        assertEquals("Watch timer", listed()[id]?.name)
        assertEquals("Hora", listed()[id]?.summary)
        assertEquals(1, listed()[id]?.releases?.single()?.code)
        assertEquals(4, listed()["org.example.other"]?.releases?.single()?.code)
        apply(diff(112, """"$id":null""", 1))
        assertEquals(listOf("org.example.other"), listed().keys.toList())

        val oldCatalog = catalog.sha256()
        val oldBase = base.sha256()
        val badCount = diff(113, """"org.example.other":null""", 1)
        assertFails { apply(badCount) }
        val wrongTime = diff(115, "", 1).copy(timestamp = 116)
        assertFails { apply(wrongTime) }
        val badDigest = diff(120, "", 1)
        patch.appendText(" ")
        assertEquals(Issue.HASH, assertFails { apply(badDigest) }.issue())
        assertEquals(oldCatalog, catalog.sha256())
        assertEquals(oldBase, base.sha256())
        val valid = diff(121, "", 1)
        base.writeBytes(base.readBytes().dropLast(10).toByteArray())
        assertFails { apply(valid) }
        assertEquals(oldCatalog, catalog.sha256())
    }

    @Test fun httpsUsesAuthenticatedDiffAndRefetchesFullIndexAfterCacheEviction() {
        val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        val serverKeys = HandshakeCertificates.Builder().heldCertificate(cert).build()
        val clientKeys = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        val http = OkHttpClient.Builder().sslSocketFactory(clientKeys.sslSocketFactory(), clientKeys.trustManager).build()
        MockWebServer().use { server ->
            server.useHttps(serverKeys.sslSocketFactory(), false)
            server.start()
            fun serve(bytes: ByteArray) = server.enqueue(MockResponse().setBody(Buffer().write(bytes)))
            val catalog = CatalogStore(dir, http, Locale.US)
            val repo = Repo(server.url("/repo").toString(), fingerprint, "Repository")
            val patch = """{"repo":{"timestamp":110},"packages":{"$id":{"metadata":{"name":{"en-US":"Stopwatch"}}}}}""".toByteArray()
            val changed = index(110).decodeToString().replace("Watch timer", "Stopwatch").toByteArray()
            serve(entry(index(100), 100, previous = 50, patch = patch))
            serve(index(100))
            assertTrue(catalog.sync(repo))
            server.takeRequest()
            assertEquals("/repo/index-v2.json", server.takeRequest().path)
            val saved = catalog.file(repo).sha256()
            serve(entry(changed, 110, previous = 100, patch = patch))
            serve(ByteArray(patch.size))
            assertEquals(Issue.HASH, assertFails { catalog.sync(repo) }.issue())
            assertEquals(saved, catalog.file(repo).sha256())
            server.takeRequest()
            assertEquals("/repo/diff/100.json", server.takeRequest().path)
            serve(entry(changed, 110, previous = 100, patch = patch))
            serve(patch)
            assertTrue(catalog.sync(repo))
            server.takeRequest()
            assertEquals("/repo/diff/100.json", server.takeRequest().path)
            val fresh = catalog.file(repo).readCatalog(watch, false)
            assertEquals("Stopwatch", fresh.apps.single().name)
            assertEquals(changed.sha256(), fresh.header.hash)
            dir.resolve("baselines").deleteRecursively()
            serve(entry(index(120), 120, previous = 110, patch = patch))
            serve(index(120))
            assertTrue(catalog.sync(repo))
            server.takeRequest()
            assertEquals("/repo/index-v2.json", server.takeRequest().path)
            assertEquals(120, catalog.file(repo).readHeader().timestamp)
        }
    }

    @Test fun officialSourceDependsOnThePinnedIndexKey() {
        assertTrue(Repo.OFFICIAL.usesOfficialKey)
        assertTrue(Repo("https://mirror.test/repo", OFFICIAL_PIN, "Mirror").validated().usesOfficialKey)
        assertFalse(Repo("https://other.test/repo", fingerprint, "F-Droid").validated().usesOfficialKey)
    }

    @Test fun addressesStayUnderTheChosenRepository() {
        assertEquals(Repo.OFFICIAL.url, Repo.address("https://f-droid.org").first)
        val (url, pin) = Repo.address("fdroidrepos://example.org/repo/?fingerprint=${fingerprint.uppercase()}")
        assertEquals("https://example.org/repo", url)
        assertEquals(fingerprint, pin)
        val r = Repo(url, pin, "Test").validated()
        assertEquals("$url/a/b%20c.apk", r.resolve("/a/b c.apk"))
        listOf("", "http://example.org", "https://u:p@example.org", "https://example.org#fragment",
            "https://example.org?x=y", "https://example.org?fingerprint=z").forEach { assertFails { Repo.address(it) } }
        listOf("../x", "/../x", "https://example.com", "//other.org/data", "/%2e%2e/file", "file?x=y",
            "file#x", "a\\b", "a//b").forEach { assertFails { r.resolve(it) } }
        assertFails { Repo.OFFICIAL.copy(pin = pin).validated() }
        assertFails { Sources().change(0, listOf(r, r)) }
        assertFails { Sources().change(1, emptyList()) }
    }
}
