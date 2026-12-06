// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.offline

import com.sovereignatlas.atlas.field.JournalJson
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Per-tile network timeout.
 *
 * This is policy - how long the app is willing to wait for one tile - so it stays
 * in the pure tier by ADR-006 and is imported by the `android/` transport rather
 * than being redefined there. It is deliberately not a constructor parameter of
 * this downloader: it belongs to the request, not to the loop that counts tiles.
 */
const val PER_TILE_TIMEOUT_MS = 30_000

/**
 * Largest single tile response the transport will accept, in bytes.
 *
 * A map tile is at most a few hundred kilobytes (PNG/JPEG) or a few megabytes
 * (dense vector PBF); 8 MiB is far above any legitimate tile and far below an
 * unbounded read. The bound lives here, in the pure tier, because it is policy
 * (ADR-006); the `android/` transport enforces it while reading the stream.
 */
const val MAX_TILE_BYTES = 8 * 1024 * 1024

/**
 * Attempts per tile before the pack fails.
 *
 * A single transient 404, timeout, or empty body must not kill a
 * multi-thousand-tile pack (audit B7): each tile gets this many tries, and
 * only a tile that fails every attempt fails the pack, with the detail naming
 * the tile and the attempt count.
 */
const val TILE_DOWNLOAD_MAX_ATTEMPTS = 3

sealed interface DownloadResult {
    data class Complete(val tiles: Int, val bytes: Long) : DownloadResult
    data class Cancelled(val tiles: Int, val bytes: Long) : DownloadResult
    data class Failed(val detail: String, val tiles: Int, val bytes: Long) : DownloadResult
}

/**
 * SHA-256 of [bytes] as lowercase hex. Same rendering as `DemPack` — see
 * `DemPack.kt` — so a hash in `manifest.json` can be checked with any
 * `sha256sum`-style tool.
 */
internal fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

/**
 * SHA-256 of a file's bytes as lowercase hex, streamed so a large or
 * unexpected file on disk is never loaded whole into memory.
 */
internal fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { stream ->
        val buffer = ByteArray(8192)
        var read: Int
        while (stream.read(buffer).also { read = it } >= 0) {
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().toHex()
}

private fun ByteArray.toHex(): String =
    joinToString("") { String.format(Locale.US, "%02x", it) }

/**
 * Tile acquisition over an injected `chunk` function. Pure: no `java.net`, no
 * sockets, no HTTP.
 *
 * Implements the pure [OfflineMapDownloader] contract (ADR-006). The `chunk`
 * parameter is the transport seam. Production supplies
 * `com.sovereignatlas.atlas.android.offline.AndroidHttpDownloader::httpChunk`;
 * tests supply a lambda and never open a connection. The `java.net`
 * implementation used to live in this file's companion object and was relocated
 * to the `android/` tier, leaving this class holding only the download loop and
 * its policy.
 *
 * The loop mutates [OfflinePackRecord] as it goes, so a caller can render progress
 * and a crash leaves a trail rather than a silent partial pack.
 *
 * Integrity (audit B7): every tile is written to `<tile>.tmp` and atomically
 * renamed into place, so a kill mid-write can leave at most an orphaned `.tmp`
 * and never a truncated `.png`. After each tile lands, `manifest.json` is
 * rewritten (also via tmp + rename) with the SHA-256 of every tile completed
 * so far, so a later resume can verify a tile instead of trusting that any
 * non-empty file is good. A tile whose recorded hash does not match the bytes
 * on disk is re-downloaded. A tile with no recorded hash — written by an older
 * build, before manifests carried hashes — keeps the old length check and its
 * hash is adopted into the manifest, so existing packs are not re-downloaded
 * wholesale on upgrade (the one case this cannot catch is a legacy tile that
 * was already truncated before the upgrade; it is adopted once and verified
 * from then on).
 */
class OfflineDownloader(
    private val chunk: (descriptor: OfflineProviderDescriptor, z: Int, x: Int, y: Int) -> ByteArray?,
    private val minIntervalMs: Long = 500L,
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : OfflineMapDownloader {
    override fun download(
        record: OfflinePackRecord,
        descriptor: OfflineProviderDescriptor,
        dir: File,
        onProgress: (receivedTiles: Int, receivedBytes: Long) -> Unit,
        isCancelled: () -> Boolean,
    ): DownloadResult {
        record.lifecycle = OfflinePackLifecycle.downloading
        var tiles = 0
        var bytes = 0L
        var lastRequestAt = 0L
        val hashes = loadManifestHashes(dir).toMutableMap()
        try {
            for (z in record.zMin..record.zMax) {
                for (x in record.xMin..record.xMax) {
                    for (y in record.yMin..record.yMax) {
                        if (isCancelled()) {
                            record.lifecycle = OfflinePackLifecycle.cancelled
                            return DownloadResult.Cancelled(tiles, bytes)
                        }
                        val key = "$z/$x/$y"
                        val file = File(dir, "$z/$x/$y.png")
                        val tmp = File(dir, "$z/$x/$y.png.tmp")
                        var skip = false
                        if (file.isFile && file.length() > 0) {
                            val expectedHash = hashes[key]
                            val actualHash = sha256Hex(file)
                            when {
                                expectedHash == null -> {
                                    // Legacy tile: adopt its hash so the next
                                    // resume can verify it.
                                    hashes[key] = actualHash
                                    skip = true
                                }
                                actualHash == expectedHash -> skip = true
                                else -> {
                                    // The bytes on disk are not the tile the
                                    // manifest records. Drop them and fetch
                                    // again below instead of serving a corrupt
                                    // tile forever.
                                    file.delete()
                                }
                            }
                        }
                        if (skip) {
                            // The .png on disk is the good copy; drop any
                            // orphaned .tmp a killed write left beside it.
                            tmp.delete()
                            tiles += 1
                            bytes += file.length()
                            record.receivedTiles = tiles
                            record.receivedBytes = bytes
                            onProgress(tiles, bytes)
                            continue
                        }
                        // A stale .tmp is the footprint of a kill mid-write;
                        // the .png beside it is either absent or was just
                        // deleted above, so the orphan is safe to drop.
                        tmp.delete()
                        throttle(lastRequestAt)
                        lastRequestAt = clockMs()
                        val body = fetchWithRetry(descriptor, z, x, y)
                            ?: run {
                                record.lifecycle = OfflinePackLifecycle.failed
                                record.failureDetail =
                                    "tile $z/$x/$y failed after $TILE_DOWNLOAD_MAX_ATTEMPTS attempts"
                                return DownloadResult.Failed(record.failureDetail, tiles, bytes)
                            }
                        file.parentFile?.mkdirs()
                        tmp.writeBytes(body)
                        if (!tmp.renameTo(file)) {
                            tmp.delete()
                            record.lifecycle = OfflinePackLifecycle.failed
                            record.failureDetail = "could not commit tile $z/$x/$y"
                            return DownloadResult.Failed(record.failureDetail, tiles, bytes)
                        }
                        hashes[key] = sha256Hex(body)
                        writeManifest(dir, record, tiles + 1, bytes + body.size, hashes)
                        tiles += 1
                        bytes += body.size
                        record.receivedTiles = tiles
                        record.receivedBytes = bytes
                        onProgress(tiles, bytes)
                    }
                }
            }
        } catch (error: Throwable) {
            record.lifecycle = OfflinePackLifecycle.failed
            record.failureDetail = error.message ?: error.toString()
            return DownloadResult.Failed(record.failureDetail, tiles, bytes)
        }
        writeManifest(dir, record, tiles, bytes, hashes)
        record.lifecycle = OfflinePackLifecycle.complete
        return DownloadResult.Complete(tiles, bytes)
    }

    /**
     * One tile, up to [TILE_DOWNLOAD_MAX_ATTEMPTS] tries. A null/empty body and a
     * thrown transport error are both transient until the attempts run out — a
     * 404 on attempt one is retried, not fatal. Returns null only when every
     * attempt failed. Retries are throttled like any other request.
     */
    private fun fetchWithRetry(
        descriptor: OfflineProviderDescriptor,
        z: Int,
        x: Int,
        y: Int,
    ): ByteArray? {
        var lastAttemptAt = 0L
        repeat(TILE_DOWNLOAD_MAX_ATTEMPTS) {
            throttle(lastAttemptAt)
            lastAttemptAt = clockMs()
            try {
                val body = chunk(descriptor, z, x, y)
                if (body != null && body.isNotEmpty()) return body
            } catch (error: Throwable) {
                // Transient until the attempts run out; the caller fails the
                // pack with the attempt count, not the last exception.
            }
        }
        return null
    }

    private fun throttle(lastRequestAt: Long) {
        if (minIntervalMs <= 0L || lastRequestAt <= 0L) return
        val wait = minIntervalMs - (clockMs() - lastRequestAt)
        if (wait > 0) sleeper(wait)
    }

    /**
     * The per-tile SHA-256 map from a previous run's `manifest.json`, keyed
     * `"z/x/y"`. A missing, corrupt, or hash-less manifest yields an empty map,
     * which drops every tile back to the legacy length-only rule — a bad
     * manifest must never fail a pack by itself.
     */
    private fun loadManifestHashes(dir: File): Map<String, String> {
        val manifest = File(dir, "manifest.json")
        if (!manifest.isFile) return emptyMap()
        return try {
            val parsed = JournalJson.parse(manifest.readText()) as? Map<*, *> ?: return emptyMap()
            val raw = parsed["tiles_sha256"] as? Map<*, *> ?: return emptyMap()
            raw.entries.mapNotNull { (key, value) ->
                val k = key as? String ?: return@mapNotNull null
                val v = value as? String ?: return@mapNotNull null
                k to v
            }.toMap()
        } catch (error: Exception) {
            emptyMap()
        }
    }

    /**
     * Rewrites `manifest.json` with the running tile/byte totals and the
     * SHA-256 of every tile completed so far, via tmp + rename like the tiles
     * themselves — so a kill mid-download leaves a manifest that matches the
     * tiles on disk, never a half-written one. A manifest that cannot be
     * committed is best-effort only: the tiles are already on disk, and losing
     * the hash record must not fail a pack that downloaded fine.
     */
    private fun writeManifest(
        dir: File,
        record: OfflinePackRecord,
        tiles: Int,
        bytes: Long,
        hashes: Map<String, String>,
    ) {
        val manifest = File(dir, "manifest.json")
        val tmp = File(dir, "manifest.json.tmp")
        val rendered = JournalJson.render(
            mapOf(
                "pack_id" to record.packId,
                "provider_id" to record.providerId,
                "tiles" to tiles,
                "bytes" to bytes,
                "tiles_sha256" to hashes,
            ),
        )
        try {
            tmp.writeText(rendered)
            if (!tmp.renameTo(manifest)) {
                tmp.delete()
                manifest.writeText(rendered)
            }
        } catch (error: Throwable) {
            // Best-effort bookkeeping; the pack outcome is decided by the tiles.
            tmp.delete()
        }
    }
}
