// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.offline

import kotlinx.coroutines.flow.StateFlow

enum class OfflineMapKind {
    VECTOR,
    DEM,
}

data class OfflineMap(
    val name: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val format: String = "pbf",
    val kind: OfflineMapKind = OfflineMapKind.VECTOR,
    val vectorLayerIds: List<String> = emptyList(),
    /**
     * Declared zoom range from the pack's `minzoom`/`maxzoom` metadata, and its
     * `bounds` as [west, south, east, north]. Validated at scan time by
     * [com.sovereignatlas.atlas.AndroidOfflineMapRepository]; every TileSet and
     * tile lookup downstream must respect [minZoom]..[maxZoom] so a pack is
     * never queried past the finest zoom it was built for.
     */
    val minZoom: Int = 0,
    val maxZoom: Int = 16,
    val bounds: List<Double> = emptyList(),
)

interface DemTileStore {
    fun tileBytes(z: Int, x: Int, y: Int): ByteArray?
    fun tileFormat(): String
}

interface OfflineMapRepository {
    val availableMaps: StateFlow<List<OfflineMap>>
    val activeMap: StateFlow<OfflineMap?>
    val activeDem: StateFlow<OfflineMap?>
    suspend fun scanForMaps()
    suspend fun setActiveMap(map: OfflineMap?)
    suspend fun setActiveDem(map: OfflineMap?)
}
