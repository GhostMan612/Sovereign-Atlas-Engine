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
     * `format` / `vector_layers` read once per pack from its metadata table,
     * plus the MIME type for its `format`. A pack whose metadata is missing
     * or unparseable keeps the legacy `png` default (the pack is still
     * served; rejecting it is the scanner's job, not the tile server's) and
     * declares no vector layers.
     */
    private data class PackMetadata(
        val format: String,
        val vectorLayerIds: List<String>,
        val mimeType: String,
    )

    private fun openDb(packName: String): SQLiteDatabase? {
        if (!packName.endsWith(".mbtiles")) return null

        val safeBaseDir = runCatching { baseDir.canonicalFile }.getOrNull() ?: return null
        val dbFile = runCatching { File(baseDir, packName).canonicalFile }.getOrNull() ?: return null

        if (!dbFile.path.startsWith(safeBaseDir.path + File.separator) || !dbFile.isFile) {
            return null
        }

        return dbHandles[packName] ?: synchronized(lock) {
            dbHandles[packName] ?: runCatching {
                SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            }.getOrNull()?.also { dbHandles[packName] = it }
        }
    }

    private fun metadataFor(packName: String): PackMetadata? {
        val db = openDb(packName) ?: return null
        return packMetadata.getOrPut(packName) {
            var format = "png"
            var vectorLayersJson: String? = null
            runCatching {
                db.rawQuery("SELECT name, value FROM metadata", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        when (cursor.getString(0)) {
                            "format" -> format = cursor.getString(1) ?: "png"
                            "vector_layers" -> vectorLayersJson = cursor.getString(1)
                        }
                    }
                }
            }
            val mimeType = when (format.lowercase()) {
                "pbf" -> "application/x-protobuf"
                "jpg", "jpeg" -> "image/jpeg"
                else -> "image/png"
            }
            PackMetadata(format, parseVectorLayerIds(vectorLayersJson), mimeType)
        }
    }

    override fun packFormat(packName: String): String? = metadataFor(packName)?.format

    override fun vectorLayerIds(packName: String): List<String> =
        metadataFor(packName)?.vectorLayerIds ?: emptyList()

    override fun getTile(packName: String, z: Int, x: Int, y: Int): MbtilesTile? {
        val db = openDb(packName) ?: return null

        val mimeType = metadataFor(packName)?.mimeType ?: "image/png"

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
