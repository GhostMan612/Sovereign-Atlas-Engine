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
     * whose metadata is missing or unparseable keeps the legacy `png`
     * default and the legacy 0..28 window (the pack is still served;
     * rejecting it is the scanner's job, not the tile server's) and
     * declares no vector layers — but a pack that *does* declare a range
     * is never queried past it.
     */
    private data class PackMetadata(
        val format: String,
        val vectorLayerIds: List<String>,
        val mimeType: String,
        val zoomRange: IntRange,
    )

    private fun openDb(packName: String, dbFile: File): SQLiteDatabase? {
        return dbHandles[packName] ?: synchronized(lock) {
            dbHandles[packName] ?: runCatching {
                SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            }.getOrNull()?.also { dbHandles[packName] = it }
        }
    }

    private fun metadataFor(packName: String, db: SQLiteDatabase): PackMetadata {
        return packMetadata.getOrPut(packName) {
            var format = "png"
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
            val mimeType = when (format.lowercase()) {
                "pbf" -> "application/x-protobuf"
                "jpg", "jpeg" -> "image/jpeg"
                "webp" -> "image/webp"
                else -> "image/png"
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
        val mimeType = metadata.mimeType

        val tmsY = xyzToTmsY(z, y)

        runCatching {
            db.rawQuery(
                "SELECT tile_data FROM tiles WHERE zoom_level = ? AND tile_column = ? AND tile_row = ?",
                arrayOf(z.toString(), x.toString(), tmsY.toString())
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    val data = cursor.getBlob(0)
                    if (data != null) {
                        return MbtilesTile(data, mimeType)
                    }
                }
            }
        }

        return null
    }

    override fun shutdown() {
        dbHandles.values.forEach { runCatching { it.close() } }
        dbHandles.clear()
        packMetadata.clear()
    }
}
