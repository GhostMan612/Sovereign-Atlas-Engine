// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.offline

import com.sovereignatlas.atlas.field.JournalJson
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun tempDir(): File = Files.createTempDirectory("atlas-offline").toFile()

private fun store(dir: File): OfflineStore = OfflineStore(directoryProvider = { dir })

/** Writes a minimal `manifest.json` claiming [tileKey] has SHA-256 [hash]. */
private fun writeManifestWithHash(packDir: File, packId: String, tileKey: String, hash: String) {
    File(packDir, "manifest.json").writeText(
        JournalJson.render(
            mapOf(
                "pack_id" to packId,
                "provider_id" to "esri-imagery",
                "tiles" to 1,
                "bytes" to 2,
                "tiles_sha256" to mapOf(tileKey to hash),
            ),
        ),
    )
}

final class OfflineProvidersTest {
    @Test
    fun osmUrlResolvesXYZ() {
        assertEquals(
            "https://tile.openstreetmap.org/10/1/2.png",
            resolveTileUrl(OfflineBuiltinProviders.osmStandard, 10, 1, 2),
        )
    }

    @Test
    fun esriUrlUsesZYXOrder() {
        assertEquals(
            "https://server.arcgisonline.com/ArcGIS/rest/services/" +
                "World_Imagery/MapServer/tile/10/2/1",
            resolveTileUrl(OfflineBuiltinProviders.esriImagery, 10, 1, 2),
        )
    }

    @Test
    fun openTopoMapFillsSubdomain() {
        assertEquals(
            "https://a.tile.opentopomap.org/10/1/2.png",
            resolveTileUrl(OfflineBuiltinProviders.openTopoMap, 10, 1, 2),
        )
    }

    @Test
    fun localBundleHasNoUrl() {
        assertEquals(
            null,
            resolveTileUrl(OfflineBuiltinProviders.localBundle, 10, 1, 2),
        )
    }

    @Test
    fun cartoPositronResolvesWithSubdomain() {
        // The {key} placeholder survives resolveTileUrl on the RAW descriptor, on
        // purpose. resolveTileUrl is pure and has no access to the encrypted key
        // store, so the credential is injected by the caller via withApiKey before
        // resolution - see the withApiKey tests below and startDownload in
        // OfflineDialog. The raw registry must never hold a secret.
        assertEquals(
            "https://a.basemaps.cartocdn.com/light_all/10/1/2.png?key={key}",
            resolveTileUrl(OfflineBuiltinProviders.cartoPositron, 10, 1, 2),
        )
    }

    // ---- runtime key injection ----------------------------------------------

    @Test
    fun withApiKeySubstitutesTheKeyPlaceholder() {
        val resolved = resolveTileUrl(
            OfflineBuiltinProviders.cartoPositron.withApiKey("secret-key-abc123"),
            10, 1, 2,
        )
        assertEquals(
            "https://a.basemaps.cartocdn.com/light_all/10/1/2.png?key=secret-key-abc123",
            resolved,
        )
    }

    @Test
    fun withApiKeyPreservesTheExistingSubdomainParam() {
        val resolved = resolveTileUrl(
            OfflineBuiltinProviders.cartoDarkMatter.withApiKey("k"),
            3, 4, 5,
        )
        assertEquals(
            "the s param must survive alongside the injected key",
            "https://a.basemaps.cartocdn.com/dark_all/3/4/5.png?key=k",
            resolved,
        )
    }

    @Test
    fun withApiKeyDoesNothingWithoutAKey() {
        // A blank key must leave the descriptor untouched rather than installing an
        // empty one: `?key=` is a malformed request, while `{key}` left intact
        // fails loudly at the provider.
        for (absent in listOf(null, "", "   ")) {
            assertEquals(
                "a null/blank key must not modify the descriptor ($absent)",
                OfflineBuiltinProviders.cartoPositron,
                OfflineBuiltinProviders.cartoPositron.withApiKey(absent),
            )
        }
        assertTrue(
            resolveTileUrl(OfflineBuiltinProviders.cartoPositron.withApiKey(null), 1, 2, 3)!!
                .contains("{key}"),
        )
    }

    @Test
    fun withApiKeyIsIgnoredByProvidersThatDoNotAskForOne() {
        // Esri and OSM templates carry no {key}. Adding a credential to their
        // request URL would leak a secret to a third party that never needed it.
        for (provider in OfflineBuiltinProviders.all) {
            val template = provider.urlTemplate ?: continue
            if (template.contains("{key}")) continue
            assertEquals(
                "${provider.id} must not gain a key param",
                provider,
                provider.withApiKey("secret-key-abc123"),
            )
        }
    }

    @Test
    fun withApiKeyNeverMutatesTheSharedRegistryEntry() {
        // OfflineBuiltinProviders holds singletons. Mutating one in place would leak
        // a key into every later lookup, including a call site with no store access.
        val injected = OfflineBuiltinProviders.cartoPositron.withApiKey("secret-key-abc123")
        assertEquals(
            "the injected descriptor must be a copy",
            "secret-key-abc123",
            injected.params["key"],
        )
        assertNull(
            "the registry entry must still hold no key",
            OfflineBuiltinProviders.cartoPositron.params["key"],
        )
    }

    @Test
    fun anInjectedKeyIsTrimmed() {
        val resolved = resolveTileUrl(
            OfflineBuiltinProviders.cartoPositron.withApiKey("  spaced-key  "),
            10, 1, 2,
        )
        assertTrue(
            "a pasted key with whitespace must not carry it into the URL",
            resolved!!.contains("key=spaced-key&") || resolved.endsWith("key=spaced-key"),
        )
    }
}

final class OfflineStoreTest {
    @Test
    fun planSingleTilePack() {
        val target = store(tempDir())
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        )
        assertTrue(outcome is PlanOutcome.Planned)
        val record = (outcome as PlanOutcome.Planned).record
        assertEquals("pack-000001", record.packId)
        assertEquals(1, record.tileCount)
        assertEquals(OfflinePackLifecycle.planned, record.lifecycle)
        assertTrue(target.events().isNotEmpty())
    }

    @Test
    fun osmWithoutApprovalHitsBulkGuard() {
        val target = store(tempDir())
        val outcome = target.plan(
            providerId = "osm-standard",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        )
        assertTrue(outcome is PlanOutcome.Refused)
        assertTrue((outcome as PlanOutcome.Refused).reason.startsWith("BULK_GUARD"))
    }

    @Test
    fun osmWithApprovalPlans() {
        val target = store(tempDir())
        val outcome = target.plan(
            providerId = "osm-standard",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = true,
            isPrefetch = false,
        )
        assertTrue(outcome is PlanOutcome.Planned)
    }

    @Test
    fun unknownProviderRefused() {
        val target = store(tempDir())
        val outcome = target.plan(
            providerId = "nope",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = true,
            isPrefetch = false,
        )
        assertTrue(outcome is PlanOutcome.Refused)
    }

    @Test
    fun overQuotaRefused() {
        val target = store(tempDir())
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 0,
            zMax = 19,
            xMin = 0,
            xMax = 524287,
            yMin = 0,
            yMax = 524287,
            approvedBulk = true,
            isPrefetch = false,
        )
        assertTrue(outcome is PlanOutcome.Refused)
    }

    @Test
    fun packStoreCapacityIsEnforcedByRefusal() {
        // P30/B10: the 65th pack is refused with a reason. Oldest-first
        // eviction was rejected deliberately — silently deleting a user's
        // downloaded pack to make room is data loss.
        val target = store(tempDir())
        repeat(PACK_STORE_CAPACITY) { index ->
            val outcome = target.plan(
                providerId = "esri-imagery",
                zMin = 10,
                zMax = 10,
                xMin = index,
                xMax = index,
                yMin = 2,
                yMax = 2,
                approvedBulk = false,
                isPrefetch = false,
            )
            assertTrue(outcome is PlanOutcome.Planned)
        }
        assertEquals(PACK_STORE_CAPACITY, target.packs().size)
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1000,
            xMax = 1000,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        )
        assertTrue(outcome is PlanOutcome.Refused)
        assertTrue((outcome as PlanOutcome.Refused).reason.startsWith("pack store full"))
    }

    @Test
    fun insufficientDiskSpaceRefusesPlan() {
        // P30/B10: a 1-tile plan needs PLANNING_BYTES_PER_TILE free; 1 KiB
        // is not enough, and the refusal names the shortfall.
        val dir = tempDir()
        val target = OfflineStore(directoryProvider = { dir }, freeBytesProvider = { 1_024L })
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        )
        assertTrue(outcome is PlanOutcome.Refused)
        assertTrue((outcome as PlanOutcome.Refused).reason.startsWith("disk space"))
    }

    @Test
    fun ampleDiskSpacePlans() {
        val dir = tempDir()
        val target = OfflineStore(directoryProvider = { dir }, freeBytesProvider = { Long.MAX_VALUE })
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        )
        assertTrue(outcome is PlanOutcome.Planned)
    }

    @Test
    fun localBundleBlocked() {
        val target = store(tempDir())
        val outcome = target.plan(
            providerId = "local-bundle",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = true,
            isPrefetch = false,
        )
        assertTrue(outcome is PlanOutcome.Blocked)
    }

    @Test
    fun roundTripPersistsIndex() {
        val dir = tempDir()
        val first = store(dir)
        first.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        )
        val second = store(dir)
        second.restore()
        assertEquals(1, second.packs().size)
        assertEquals("pack-000001", second.packs().single().packId)
        assertEquals(null, second.lastErrorOrNull())
    }

    @Test
    fun removeDeletesPack() {
        val target = store(dir = tempDir())
        target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        )
        assertTrue(target.removePack("pack-000001"))
        assertFalse(target.removePack("pack-000001"))
        assertTrue(target.packs().isEmpty())
    }

    @Test
    fun downloadWritesTilesAndManifest() {
        val dir = tempDir()
        val target = store(dir)
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 2,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        ) as PlanOutcome.Planned
        val downloader = OfflineDownloader(chunk = { _, _, _, _ -> byteArrayOf(1, 2, 3) })
        var progress = 0
        val result = downloader.download(
            record = outcome.record,
            descriptor = OfflineBuiltinProviders.esriImagery,
            dir = target.packDir(outcome.record.packId),
            onProgress = { tiles, _ -> progress = tiles },
            isCancelled = { false },
        )
        assertTrue(result is DownloadResult.Complete)
        assertEquals(2, progress)
        assertEquals(OfflinePackLifecycle.complete, outcome.record.lifecycle)
        assertTrue(File(target.packDir(outcome.record.packId), "10/1/2.png").exists())
        assertTrue(File(target.packDir(outcome.record.packId), "manifest.json").exists())
    }

    @Test
    fun downloadCancelStopsEarly() {
        val dir = tempDir()
        val target = store(dir)
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 5,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        ) as PlanOutcome.Planned
        val downloader = OfflineDownloader(chunk = { _, _, _, _ -> byteArrayOf(1) })
        var calls = 0
        val result = downloader.download(
            record = outcome.record,
            descriptor = OfflineBuiltinProviders.esriImagery,
            dir = target.packDir(outcome.record.packId),
            onProgress = { _, _ -> },
            isCancelled = {
                calls += 1
                calls > 2
            },
        )
        assertTrue(result is DownloadResult.Cancelled)
        assertEquals(OfflinePackLifecycle.cancelled, outcome.record.lifecycle)
    }

    @Test
    fun downloadFailureMarksRecord() {        val dir = tempDir()
        val target = store(dir)
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        ) as PlanOutcome.Planned
        val downloader = OfflineDownloader(chunk = { _, _, _, _ -> null })
        val result = downloader.download(
            record = outcome.record,
            descriptor = OfflineBuiltinProviders.esriImagery,
            dir = target.packDir(outcome.record.packId),
            onProgress = { _, _ -> },
            isCancelled = { false },
        )
        assertTrue(result is DownloadResult.Failed)
        assertEquals(OfflinePackLifecycle.failed, outcome.record.lifecycle)
        assertTrue(outcome.record.failureDetail.isNotEmpty())
    }

    @Test
    fun downloadResumesPastExistingFiles() {
        val dir = tempDir()
        val target = store(dir)
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 2,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        ) as PlanOutcome.Planned
        val existing = File(target.packDir(outcome.record.packId), "10/1/2.png")
        existing.parentFile?.mkdirs()
        existing.writeBytes(byteArrayOf(9, 9))
        var fetches = 0
        val downloader = OfflineDownloader(
            chunk = { _, _, _, _ ->
                fetches += 1
                byteArrayOf(1, 2, 3)
            },
            minIntervalMs = 0L,
        )
        val result = downloader.download(
            record = outcome.record,
            descriptor = OfflineBuiltinProviders.esriImagery,
            dir = target.packDir(outcome.record.packId),
            onProgress = { _, _ -> },
            isCancelled = { false },
        )
        assertTrue(result is DownloadResult.Complete)
        assertEquals(1, fetches)
        assertEquals(2, (result as DownloadResult.Complete).tiles)
        assertEquals(5L, result.bytes)
    }

    @Test
    fun downloadReDownloadsTileWhoseManifestHashMismatches() {
        // B7: a tile whose bytes do not match the hash in manifest.json is a
        // corrupt tile, not a complete one — it must be fetched again.
        val dir = tempDir()
        val target = store(dir)
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 2,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        ) as PlanOutcome.Planned
        val packDir = target.packDir(outcome.record.packId)
        val existing = File(packDir, "10/1/2.png")
        existing.parentFile?.mkdirs()
        existing.writeBytes(byteArrayOf(9, 9))
        // The manifest claims the tile is [1, 2, 3]; the bytes on disk are not.
        writeManifestWithHash(
            packDir,
            outcome.record.packId,
            "10/1/2",
            sha256Hex(byteArrayOf(1, 2, 3)),
        )
        var fetches = 0
        val downloader = OfflineDownloader(
            chunk = { _, _, _, _ ->
                fetches += 1
                byteArrayOf(1, 2, 3)
            },
            minIntervalMs = 0L,
        )
        val result = downloader.download(
            record = outcome.record,
            descriptor = OfflineBuiltinProviders.esriImagery,
            dir = packDir,
            onProgress = { _, _ -> },
            isCancelled = { false },
        )
        assertTrue(result is DownloadResult.Complete)
        assertEquals(2, fetches)
        assertArrayEquals(byteArrayOf(1, 2, 3), File(packDir, "10/1/2.png").readBytes())
    }

    @Test
    fun downloadSkipsTileWhoseManifestHashMatches() {
        // The counterpart: a tile whose bytes match the manifest hash is good
        // and must not be fetched again.
        val dir = tempDir()
        val target = store(dir)
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 2,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        ) as PlanOutcome.Planned
        val packDir = target.packDir(outcome.record.packId)
        val existing = File(packDir, "10/1/2.png")
        existing.parentFile?.mkdirs()
        existing.writeBytes(byteArrayOf(9, 9))
        writeManifestWithHash(
            packDir,
            outcome.record.packId,
            "10/1/2",
            sha256Hex(byteArrayOf(9, 9)),
        )
        var fetches = 0
        val downloader = OfflineDownloader(
            chunk = { _, _, _, _ ->
                fetches += 1
                byteArrayOf(1, 2, 3)
            },
            minIntervalMs = 0L,
        )
        val result = downloader.download(
            record = outcome.record,
            descriptor = OfflineBuiltinProviders.esriImagery,
            dir = packDir,
            onProgress = { _, _ -> },
            isCancelled = { false },
        )
        assertTrue(result is DownloadResult.Complete)
        assertEquals(1, fetches)
        assertEquals(5L, (result as DownloadResult.Complete).bytes)
    }

    @Test
    fun downloadRetriesTransientFailuresThenSucceeds() {
        // B7: one transient failure must not fail the pack. The first attempt
        // throws (timeout shape), the second returns null (404 shape), the
        // third succeeds.
        val dir = tempDir()
        val target = store(dir)
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        ) as PlanOutcome.Planned
        var attempts = 0
        val downloader = OfflineDownloader(
            chunk = { _, _, _, _ ->
                attempts += 1
                when (attempts) {
                    1 -> throw RuntimeException("timeout")
                    2 -> null
                    else -> byteArrayOf(1, 2, 3)
                }
            },
            minIntervalMs = 0L,
        )
        val result = downloader.download(
            record = outcome.record,
            descriptor = OfflineBuiltinProviders.esriImagery,
            dir = target.packDir(outcome.record.packId),
            onProgress = { _, _ -> },
            isCancelled = { false },
        )
        assertTrue(result is DownloadResult.Complete)
        assertEquals(3, attempts)
    }

    @Test
    fun downloadFailsTileOnlyAfterMaxAttempts() {
        val dir = tempDir()
        val target = store(dir)
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 1,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        ) as PlanOutcome.Planned
        var attempts = 0
        val downloader = OfflineDownloader(
            chunk = { _, _, _, _ ->
                attempts += 1
                null
            },
            minIntervalMs = 0L,
        )
        val result = downloader.download(
            record = outcome.record,
            descriptor = OfflineBuiltinProviders.esriImagery,
            dir = target.packDir(outcome.record.packId),
            onProgress = { _, _ -> },
            isCancelled = { false },
        )
        assertTrue(result is DownloadResult.Failed)
        assertEquals(TILE_DOWNLOAD_MAX_ATTEMPTS, attempts)
        assertTrue(
            (result as DownloadResult.Failed).detail.contains(
                "after $TILE_DOWNLOAD_MAX_ATTEMPTS attempts",
            ),
        )
    }

    @Test
    fun downloadReDownloadsTruncatedTileOnResume() {
        // Kill-mid-download shape: a full download writes a manifest with a
        // hash per tile; truncating a tile afterwards must be caught on
        // resume, re-downloaded, and leave no .tmp behind.
        val dir = tempDir()
        val target = store(dir)
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 2,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        ) as PlanOutcome.Planned
        val packDir = target.packDir(outcome.record.packId)
        val first = OfflineDownloader(
            chunk = { _, _, _, _ -> byteArrayOf(1, 2, 3) },
            minIntervalMs = 0L,
        )
        val firstResult = first.download(
            record = outcome.record,
            descriptor = OfflineBuiltinProviders.esriImagery,
            dir = packDir,
            onProgress = { _, _ -> },
            isCancelled = { false },
        )
        assertTrue(firstResult is DownloadResult.Complete)
        File(packDir, "10/1/2.png").writeBytes(byteArrayOf(9))
        var fetches = 0
        val resume = OfflineDownloader(
            chunk = { _, _, _, _ ->
                fetches += 1
                byteArrayOf(1, 2, 3)
            },
            minIntervalMs = 0L,
        )
        val result = resume.download(
            record = outcome.record,
            descriptor = OfflineBuiltinProviders.esriImagery,
            dir = packDir,
            onProgress = { _, _ -> },
            isCancelled = { false },
        )
        assertTrue(result is DownloadResult.Complete)
        assertEquals(1, fetches)
        assertArrayEquals(byteArrayOf(1, 2, 3), File(packDir, "10/1/2.png").readBytes())
        assertFalse(File(packDir, "10/1/2.png.tmp").exists())
        assertFalse(File(packDir, "manifest.json.tmp").exists())
        val manifest = JournalJson.parse(File(packDir, "manifest.json").readText()) as Map<*, *>
        val hashes = manifest["tiles_sha256"] as Map<*, *>
        assertEquals(sha256Hex(byteArrayOf(1, 2, 3)), hashes["10/1/2"])
        assertEquals(sha256Hex(byteArrayOf(1, 2, 3)), hashes["10/2/2"])
    }

    @Test
    fun downloadThrottlesBetweenRequests() {
        val dir = tempDir()
        val target = store(dir)
        val outcome = target.plan(
            providerId = "esri-imagery",
            zMin = 10,
            zMax = 10,
            xMin = 1,
            xMax = 2,
            yMin = 2,
            yMax = 2,
            approvedBulk = false,
            isPrefetch = false,
        ) as PlanOutcome.Planned
        var slept = 0L
        var now = 1000L
        val downloader = OfflineDownloader(
            chunk = { _, _, _, _ -> byteArrayOf(1) },
            minIntervalMs = 150L,
            sleeper = { slept += it },
            clockMs = { now },
        )
        downloader.download(
            record = outcome.record,
            descriptor = OfflineBuiltinProviders.esriImagery,
            dir = target.packDir(outcome.record.packId),
            onProgress = {
                _, _ ->
                now += 10L
            },
            isCancelled = { false },
        )
        assertEquals(140L, slept)
    }

    @Test
    fun corruptedIndexJsonSetsErrorWithoutCrashing() {
        val dir = tempDir()
        val indexFile = File(File(dir, PACK_JOURNAL_DIR), PACK_INDEX_FILE)
        indexFile.parentFile?.mkdirs()
        indexFile.writeText("{not-valid-json")
        val target = store(dir)
        target.restore()
        assertTrue(target.packs().isEmpty())
        assertTrue(target.lastErrorOrNull() != null)
    }

    @Test
    fun unsupportedIndexVersionIsRejectedGracefully() {
        val dir = tempDir()
        val indexFile = File(File(dir, PACK_JOURNAL_DIR), PACK_INDEX_FILE)
        indexFile.parentFile?.mkdirs()
        indexFile.writeText("{\"version\":999,\"packs\":[]}")
        val target = store(dir)
        target.restore()
        assertTrue(target.packs().isEmpty())
        assertTrue(target.lastErrorOrNull() != null)
    }

    @Test
    fun redistributableProvidersExcludesProprietaryAndFairUseTileServers() {
        val redistributableIds = OfflineBuiltinProviders.redistributableProviders().map { it.id }.toSet()
        assertEquals(
            setOf("usgs-topo", "usgs-hillshade", "usgs-hydrography", "usgs-imagery-topo", "local-bundle"),
            redistributableIds,
        )
        assertTrue(!OfflineBuiltinProviders.osmStandard.redistributionAllowed)
        assertTrue(!OfflineBuiltinProviders.esriImagery.redistributionAllowed)
        assertTrue(!OfflineBuiltinProviders.cartoPositron.redistributionAllowed)
        assertTrue(!OfflineBuiltinProviders.openSeaMap.redistributionAllowed)
    }

    @Test
    fun blendableMapProvidersExcludesLocalBundleAndIncludesAllTileMaps() {
        val blendableIds = OfflineBuiltinProviders.blendableMapProviders().map { it.id }.toSet()
        assertTrue("local-bundle" !in blendableIds)
        assertTrue(blendableIds.containsAll(setOf(
            "osm-standard",
            "esri-imagery",
            "opentopomap",
            "usgs-topo",
            "usgs-hillshade",
            "usgs-hydrography",
            "usgs-imagery-topo",
            "openseamap-nautical",
            "carto-positron",
            "carto-dark-matter",
        )))
        assertEquals(12, blendableIds.size)
    }
}
