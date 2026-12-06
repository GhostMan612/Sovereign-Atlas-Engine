// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.util.Log
import com.sovereignatlas.atlas.android.offline.canonicalPackDirectory
import com.sovereignatlas.atlas.core.parseVectorLayerIds
import com.sovereignatlas.atlas.offline.OfflineMap
import com.sovereignatlas.atlas.offline.OfflineMapKind
import com.sovereignatlas.atlas.offline.OfflineMapRepository
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class AndroidOfflineMapRepository(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : OfflineMapRepository {
    private val _availableMaps = MutableStateFlow<List<OfflineMap>>(emptyList())
    override val availableMaps: StateFlow<List<OfflineMap>> = _availableMaps.asStateFlow()

    private val _activeMap = MutableStateFlow<OfflineMap?>(null)
    override val activeMap: StateFlow<OfflineMap?> = _activeMap.asStateFlow()

    private val _activeDem = MutableStateFlow<OfflineMap?>(null)
    override val activeDem: StateFlow<OfflineMap?> = _activeDem.asStateFlow()

    override suspend fun scanForMaps() {
        val maps = withContext(ioDispatcher) {
            // G2: the Maps tab scans the same canonical pack directory the tile
            // cache and the layer-manager scanner read (B2). Do not hard-code
            // the directory here — the three must never disagree again.
            val dir = context.canonicalPackDirectory()
            dir.listFiles { file -> file.extension == "mbtiles" }
                ?.mapNotNull { validateMbtiles(it) }
                ?.sortedBy { it.name }
                ?: emptyList()
        }
        _availableMaps.value = maps
    }

    override suspend fun setActiveMap(map: OfflineMap?) {
        _activeMap.value = map
    }

    override suspend fun setActiveDem(map: OfflineMap?) {
        if (map != null && map.kind != OfflineMapKind.DEM) return
        _activeDem.value = map
    }

    private fun validateMbtiles(file: File): OfflineMap? {
        val header = ByteArray(16)
        FileInputStream(file).use { it.read(header) }
        if (String(header, Charsets.US_ASCII) != "SQLite format 3\u0000") {
            Log.w("OfflineRepo", "Rejecting ${file.name}: not an SQLite database (bad header).")
            return null
        }

        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            )
            val metadata = readMetadata(db)
                ?: run {
                    Log.w("OfflineRepo", "Rejecting ${file.name}: metadata table missing or unreadable.")
                    return null
                }
            val format = metadata["format"]
                ?: run {
                    Log.w("OfflineRepo", "Rejecting ${file.name}: metadata has no 'format'.")
                    return null
                }
            val formatLower = format.lowercase()
            if (formatLower !in RASTER_AND_VECTOR_FORMATS) {
                Log.w("OfflineRepo", "Rejecting ${file.name}: unsupported format '$format'.")
                return null
            }
            val bounds = parseBounds(metadata["bounds"])
                ?: run {
                    Log.w(
                        "OfflineRepo",
                        "Rejecting ${file.name}: metadata 'bounds' missing or not " +
                            "'west,south,east,north' with -180<=west<east<=180, -90<=south<north<=90.",
                    )
                    return null
                }
            val minZoom = metadata["minzoom"]?.toIntOrNull()
                ?: run {
                    Log.w("OfflineRepo", "Rejecting ${file.name}: metadata 'minzoom' missing or not an integer.")
                    return null
                }
            val maxZoom = metadata["maxzoom"]?.toIntOrNull()
                ?: run {
                    Log.w("OfflineRepo", "Rejecting ${file.name}: metadata 'maxzoom' missing or not an integer.")
                    return null
                }
            if (minZoom !in 0..MAX_MBTILES_ZOOM || maxZoom !in 0..MAX_MBTILES_ZOOM || minZoom > maxZoom) {
                Log.w(
                    "OfflineRepo",
                    "Rejecting ${file.name}: insane zoom range minzoom=$minZoom maxzoom=$maxZoom " +
                        "(need 0<=minzoom<=maxzoom<=$MAX_MBTILES_ZOOM).",
                )
                return null
            }
            if (!hasTilesTable(db)) {
                Log.w("OfflineRepo", "Rejecting ${file.name}: no 'tiles' table.")
                return null
            }
            val isDem = file.name.endsWith("_dem.mbtiles", ignoreCase = true)
            if (isDem) {
                if (file.name.contains("terrarium", ignoreCase = true)) {
                    Log.w("OfflineRepo", "Terrarium encoding unsupported; Mapbox Terrain-RGB required.")
                    return null
                }
                if (formatLower != "png" && formatLower != "webp") {
                    Log.w("OfflineRepo", "Rejecting ${file.name}: DEM format must be png or webp, was '$format'.")
                    return null
                }
                return OfflineMap(
                    name = file.name,
                    absolutePath = file.absolutePath,
                    sizeBytes = file.length(),
                    format = formatLower,
                    kind = OfflineMapKind.DEM,
                    minZoom = minZoom,
                    maxZoom = maxZoom,
                    bounds = bounds,
                )
            }
            return OfflineMap(
                name = file.name,
                absolutePath = file.absolutePath,
                sizeBytes = file.length(),
                format = formatLower,
                kind = OfflineMapKind.VECTOR,
                vectorLayerIds = parseVectorLayerIds(metadata["vector_layers"]),
                minZoom = minZoom,
                maxZoom = maxZoom,
                bounds = bounds,
            )
        } catch (error: SQLiteException) {
            Log.w("OfflineRepo", "Invalid MBTiles: ${file.name}", error)
        } finally {
            db?.close()
        }
        return null
    }

    private fun readMetadata(db: SQLiteDatabase): Map<String, String>? {
        return runCatching {
            db.rawQuery("SELECT name, value FROM metadata", null).use { cursor ->
                val out = mutableMapOf<String, String>()
                while (cursor.moveToNext()) {
                    val name = cursor.getString(0) ?: continue
                    val value = cursor.getString(1) ?: continue
                    out[name.lowercase()] = value
                }
                out
            }
        }.getOrNull()
    }

    private fun hasTilesTable(db: SQLiteDatabase): Boolean {
        return runCatching {
            db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'tiles'",
                null,
            ).use { cursor -> cursor.moveToFirst() }
        }.getOrDefault(false)
    }

    private fun parseBounds(raw: String?): List<Double>? {
        val parts = raw?.split(",")?.map { it.trim().toDoubleOrNull() ?: return null }
            ?: return null
        if (parts.size != 4) return null
        val (west, south, east, north) = parts
        if (west !in -180.0..180.0 || east !in -180.0..180.0 || west >= east) return null
        if (south !in -90.0..90.0 || north !in -90.0..90.0 || south >= north) return null
        return parts
    }

    companion object {
        /** MBTiles payloads this app can render: vector plus every raster encoding. */
        private val RASTER_AND_VECTOR_FORMATS = setOf("pbf", "png", "jpg", "jpeg", "webp")

        /** Highest zoom level the MBTiles spec permits; also bounds `xyzToTmsY` shifts. */
        private const val MAX_MBTILES_ZOOM = 30
    }
}
