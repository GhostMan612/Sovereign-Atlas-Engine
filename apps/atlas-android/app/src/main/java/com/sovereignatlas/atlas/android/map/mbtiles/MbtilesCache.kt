// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.android.map.mbtiles

import android.database.sqlite.SQLiteDatabase
import com.sovereignatlas.atlas.core.parseVectorLayerIds
import com.sovereignatlas.atlas.offline.MbtilesTile
import com.sovereignatlas.atlas.offline.MbtilesTileSource
import com.sovereignatlas.atlas.offline.xyzToTmsY
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Serves tiles out of the pack directory.
 *
 * [baseDir] is a single root on purpose. The containment guard below is the whole
 * security property of this class: a pack name is only honoured when it resolves to
 * a real file *inside* that root, so a name carrying `..` or a symlink cannot walk
 * the app into opening an arbitrary file. Widening this to several roots would make
 * it a search-anywhere path, so historical packs in external storage are read by
 * MapLibre's own `mbtiles://` scheme instead and do not come through here.
 */
class MbtilesCache(private val baseDir: File) : MbtilesTileSource {
    private val dbHandles = ConcurrentHashMap<String, SQLiteDatabase>()
    private val packMetadata = ConcurrentHashMap<String, PackMetadata>()
    private val lock = Any()

    /**
     * `format` / `vector_layers` / `minzoom` / `maxzoom` read once per pack
     * from its metadata table, plus the MIME type for its `format`. A pack
     * whose metadata is missing or unparseable keeps the legacy 0..28 window
     * and declares no vector layers — but a pack that does not declare a
     * known `format` has a null [mimeType] and is not served (P30/B12: no
     * PNG default, unknown formats are rejected instead of served with a
     * lying Content-Type). The scanner (B13) only lists packs with a
     * readable format, so a pack reaching here without one is corrupt or
     * side-loaded; a pack that *does* declare a range is never queried
     * past it.
     */
    private data class PackMetadata(
        val format: String?,
        val vectorLayerIds: List<String>,
        val mimeType: String?,
        val zoomRange: IntRange,
    )

    private fun openDb(packName: String, dbFile: File): SQLiteDatabase? {
        return dbHandles[packName] ?: synchronized(lock) {
            dbHandles[packName] ?: openDatabase(dbFile)?.also { dbHandles[packName] = it }
        }
    }

    private fun metadataFor(packName: String, db: SQLiteDatabase): PackMetadata {
        return packMetadata.getOrPut(packName) {
            var format: String? = null
            var vectorLayersJson: String? = null
            var minZoom = 0
            var maxZoom = 28
            runCatching {
                db.rawQuery("SELECT name, value FROM metadata", null).use { cursor ->
                    val values = mutableMapOf<String, String>()
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(0) ?: continue
                        val value = cursor.getString(1) ?: continue
                        values[name.lowercase()] = value
                    }
                    values["format"]?.let { format = it }
                    vectorLayersJson = values["vector_layers"]
                    val parsedMin = values["minzoom"]?.toIntOrNull()
                    val parsedMax = values["maxzoom"]?.toIntOrNull()
                    if (parsedMin != null && parsedMax != null && parsedMin in 0..30 &&
                        parsedMax in 0..30 && parsedMin <= parsedMax
                    ) {
                        minZoom = parsedMin
                        maxZoom = parsedMax
                    }
                }
            }
            val mimeType: String? = when (format?.lowercase()) {
                "pbf" -> "application/x-protobuf"
                "jpg", "jpeg" -> "image/jpeg"
                "webp" -> "image/webp"
                "png" -> "image/png"
                else -> null
            }
            PackMetadata(format, parseVectorLayerIds(vectorLayersJson), mimeType, minZoom..maxZoom)
        }
    }

    private fun metadataFor(packName: String): PackMetadata? {
        if (!packName.endsWith(".mbtiles")) return null
        val safeBaseDir = runCatching { baseDir.canonicalFile }.getOrNull() ?: return null
        val dbFile = runCatching { File(baseDir, packName).canonicalFile }.getOrNull() ?: return null
        if (!dbFile.path.startsWith(safeBaseDir.path + File.separator) || !dbFile.isFile) {
            return null
        }
        val db = openDb(packName, dbFile) ?: return null
        return metadataFor(packName, db)
    }

    override fun zoomRange(packName: String): IntRange? = metadataFor(packName)?.zoomRange

    override fun packFormat(packName: String): String? = metadataFor(packName)?.format

    override fun vectorLayerIds(packName: String): List<String> =
        metadataFor(packName)?.vectorLayerIds ?: emptyList()

    override fun getTile(packName: String, z: Int, x: Int, y: Int): MbtilesTile? {
        if (!packName.endsWith(".mbtiles")) return null
        // P30/B11: getTile validated no coordinate — a direct caller could
        // pass any z (xyzToTmsY overflows at z >= 31) or a negative x/y.
        if (z !in 0..30 || x < 0 || y < 0) return null

        val safeBaseDir = runCatching { baseDir.canonicalFile }.getOrNull() ?: return null
        val dbFile = runCatching { File(baseDir, packName).canonicalFile }.getOrNull() ?: return null

        if (!dbFile.path.startsWith(safeBaseDir.path + File.separator) || !dbFile.isFile) {
            return null
        }

        val db = openDb(packName, dbFile) ?: return null

        val metadata = metadataFor(packName, db)
        // Enforced before xyzToTmsY: z is inside the declared range here, so
        // the (1 shl z) shift below cannot overflow.
        if (z !in metadata.zoomRange) return null
        // P30/B12: a missing/corrupt/absent `format` no longer defaults to
        // PNG, and unknown formats are rejected (null -> 404) instead of
        // being served with a lying Content-Type.
        val mimeType = metadata.mimeType ?: return null

        val tmsY = xyzToTmsY(z, y)

        val tile = runCatching {
            db.rawQuery(
                "SELECT tile_data FROM tiles WHERE zoom_level = ? AND tile_column = ? AND tile_row = ?",
                arrayOf(z.toString(), x.toString(), tmsY.toString())
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getBlob(0) else null
            }
        }.onFailure { error ->
            // P30/B14: a query failure used to vanish into a bare 404.
            android.util.Log.d(TAG, "getTile($packName/$z/$x/$y): tile query failed", error)
        }.getOrNull() ?: return null
        return MbtilesTile(tile, mimeType)
    }

    /**
     * P30/B14: opens the pack read-only with a busy timeout, so a file being
     * copied in while it is read retries instead of failing at once with
     * SQLITE_BUSY — and an open failure is logged at debug level instead of
     * being swallowed into a bare null.
     */
    private fun openDatabase(dbFile: File): SQLiteDatabase? {
        val db = runCatching {
            SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        }.onFailure { error ->
            android.util.Log.d(TAG, "openDatabase(${dbFile.name}): open failed", error)
        }.getOrNull() ?: return null
        runCatching {
            db.execSQL("PRAGMA busy_timeout = $BUSY_TIMEOUT_MS")
        }.onFailure { error ->
            android.util.Log.d(TAG, "openDatabase(${dbFile.name}): busy timeout not applied", error)
        }
        return db
    }

    override fun shutdown() {
        dbHandles.values.forEach { runCatching { it.close() } }
        dbHandles.clear()
        packMetadata.clear()
    }

    private companion object {
        const val TAG = "MbtilesCache"

        /** P30/B14: how long a read waits on a locked pack before failing. */
        const val BUSY_TIMEOUT_MS = 5_000
    }
}
