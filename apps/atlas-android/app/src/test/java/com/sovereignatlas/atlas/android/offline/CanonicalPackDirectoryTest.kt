// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.android.offline

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.sovereignatlas.atlas.offline.MbtilesTile
import com.sovereignatlas.atlas.offline.MbtilesTileSource
import com.sovereignatlas.atlas.offline.mbtiles.DefaultMbtilesScanner
import com.sovereignatlas.atlas.offline.mbtiles.MetadataReader
import com.sovereignatlas.atlas.offline.migrateLegacyPackFiles
import com.sovereignatlas.atlas.offline.xyzToTmsY
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Acceptance test for audit finding B2 / decision G2 (canonical pack
 * directory is external `getExternalFilesDir("mbtiles")`): a `.mbtiles`
 * listed by the wired scanner is servable over HTTP via `tileUrl()`, and a
 * pack that exists only in the legacy internal directory is not.
 *
 * What this test proves, and its one honest limit: the fixture is a real
 * SQLite `.mbtiles` file, the scanner is the real `DefaultMbtilesScanner`
 * AppServices wires, and the server is the real `PackTileServer` serving a
 * real HTTP 200 through `tileUrl()`. The tile source standing in for
 * `MbtilesCache` reads that same file with the JVM SQLite driver and runs
 * `MbtilesCache`'s exact tile query — because `MbtilesCache.getTile` calls
 * `android.database.sqlite.SQLiteDatabase`, it cannot execute in a JVM unit
 * test without Robolectric, which this repo does not use. P1 does not change
 * `getTile` at all; it only changes which directory the cache is
 * constructed over, and that directory is the same `File` the scanner and
 * the server are handed here. The last link — `MbtilesCache.getTile`
 * returning the tile on a device — is Glenn-side verification.
 */

private fun httpGet(url: String): Pair<Int, ByteArray> {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        val code = connection.responseCode
        val body = if (code == 200) {
            connection.inputStream.use { it.readBytes() }
        } else {
            ByteArray(0)
        }
        return code to body
    } finally {
        connection.disconnect()
    }
}

private class FakeMetadataReader : MetadataReader {
    override fun read(file: File): Pair<String, String>? = file.name to ""

    // P30/B13: the scanner lists a pack only when readAll declares a
    // format. The real files this test seeds carry format=pbf in their
    // metadata table, so the fake models that instead of relying on the
    // default readAll projection (name/description only, no format).
    override fun readAll(file: File): Map<String, String>? =
        mapOf("name" to "Test Pack", "format" to "pbf")
}

/**
 * Reads tiles out of a `.mbtiles` file with the JVM SQLite driver, running
 * the same query `MbtilesCache.getTile` runs (same table, same TMS row
 * conversion). It stands in for `MbtilesCache` in JVM tests only; the
 * production cache differs solely in the SQLite binding (Android vs JVM).
 */
private class JdbcMbtilesTileSource(private val baseDir: File) : MbtilesTileSource {
    override fun getTile(packName: String, z: Int, x: Int, y: Int): MbtilesTile? {
        if (!packName.endsWith(".mbtiles")) return null
        val dbFile = File(baseDir, packName)
        if (!dbFile.isFile) return null
        val driver = JdbcSqliteDriver("jdbc:sqlite:${dbFile.absolutePath}")
        try {
            val tmsY = xyzToTmsY(z, y)
            val query = driver.executeQuery(
                identifier = null,
                sql = "SELECT tile_data FROM tiles " +
                    "WHERE zoom_level = ? AND tile_column = ? AND tile_row = ?",
                mapper = { cursor ->
                    QueryResult.Value(if (cursor.next().value) cursor.getBytes(0) else null)
                },
                parameters = 3,
            ) {
                bindLong(0, z.toLong())
                bindLong(1, x.toLong())
                bindLong(2, tmsY.toLong())
            }
            return query.value?.let { MbtilesTile(it, "application/x-protobuf") }
        } catch (_: Exception) {
            return null
        } finally {
            driver.close()
        }
    }

    override fun shutdown() = Unit
}

private fun realMbtiles(dir: File, name: String, tileBytes: ByteArray): File {
    val file = File(dir, name)
    val driver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
    try {
        driver.execute(null, "CREATE TABLE metadata (name TEXT, value TEXT)", 0, null)
        driver.execute(
            null,
            "CREATE TABLE tiles (" +
                "zoom_level INTEGER, tile_column INTEGER, " +
                "tile_row INTEGER, tile_data BLOB)",
            0,
            null,
        )
        driver.execute(null, "INSERT INTO metadata VALUES ('name', 'Test Pack')", 0, null)
        driver.execute(null, "INSERT INTO metadata VALUES ('format', 'pbf')", 0, null)
        driver.execute(null, "INSERT INTO tiles VALUES (0, 0, 0, ?)", 1) {
            bindBytes(0, tileBytes)
        }
    } finally {
        driver.close()
    }
    return file
}

final class CanonicalPackDirectoryTest {
    private val tileBytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7)

    @Test
    fun migratedPackIsScannedAndServes200ViaTileUrl() {
        val legacy = Files.createTempDirectory("atlas-legacy").toFile()
        val canonical = Files.createTempDirectory("atlas-canonical").toFile()
        realMbtiles(legacy, "survey.mbtiles", tileBytes)

        val migrated = migrateLegacyPackFiles(legacy, canonical)
        assertEquals(listOf("survey.mbtiles"), migrated.copied)

        // Layer-manager side: the scanner AppServices wires lists the pack.
        val packs = runBlocking {
            DefaultMbtilesScanner({ canonical }, FakeMetadataReader()).scanPacks()
        }
        assertEquals(listOf("survey.mbtiles"), packs.map { it.packId })

        // Serving side: the tile server wired over the same canonical
        // directory serves the scanned pack's tile with a 200 via tileUrl().
        val server = PackTileServer(packsDir = { canonical })
        server.mbtilesStore = JdbcMbtilesTileSource(canonical)
        val port = server.start()
        try {
            val template = server.tileUrl("survey.mbtiles")
            assertTrue(template != null)
            val url = template!!
                .replace("{z}", "0")
                .replace("{x}", "0")
                .replace("{y}", "0")
            val (code, body) = httpGet(url)
            assertEquals(200, code)
            assertTrue(body.contentEquals(tileBytes))
        } finally {
            server.stop()
        }
    }

    @Test
    fun packOnlyInLegacyDirectoryIsNotServed() {
        val legacy = Files.createTempDirectory("atlas-legacy").toFile()
        val canonical = Files.createTempDirectory("atlas-canonical").toFile()
        realMbtiles(legacy, "survey.mbtiles", tileBytes)

        // No migration: the canonical directory is empty, so neither list
        // nor server may see the legacy pack. (Before G2 the cache read the
        // legacy directory and the repository scanned the canonical one —
        // each side blind to the other's files.)
        val packs = runBlocking {
            DefaultMbtilesScanner({ canonical }, FakeMetadataReader()).scanPacks()
        }
        assertTrue(packs.isEmpty())

        val server = PackTileServer(packsDir = { canonical })
        server.mbtilesStore = JdbcMbtilesTileSource(canonical)
        val port = server.start()
        try {
            val url = server.tileUrl("survey.mbtiles")!!
                .replace("{z}", "0")
                .replace("{x}", "0")
                .replace("{y}", "0")
            val (code, _) = httpGet(url)
            assertEquals(404, code)
        } finally {
            server.stop()
        }
    }
}
