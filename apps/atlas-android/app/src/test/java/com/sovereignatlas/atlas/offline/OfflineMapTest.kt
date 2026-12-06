// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.offline

import org.junit.Assert.assertEquals
import org.junit.Test

final class OfflineMapTest {
    @Test
    fun formatDefaultsToPbf() {
        val map = OfflineMap(
            name = "region.mbtiles",
            absolutePath = "/data/region.mbtiles",
            sizeBytes = 1024L,
        )
        assertEquals("pbf", map.format)
    }

    @Test
    fun absolutePathIsRawFilesystemPath() {
        val map = OfflineMap(
            name = "region.mbtiles",
            absolutePath = "/data/region.mbtiles",
            sizeBytes = 1024L,
        )
        assertEquals("/data/region.mbtiles", map.absolutePath)
    }

    @Test
    fun copyPreservesValueSemantics() {
        val map = OfflineMap(
            name = "region.mbtiles",
            absolutePath = "/data/region.mbtiles",
            sizeBytes = 1024L,
        )
        assertEquals(map, map.copy())
    }

    @Test
    fun kindDefaultsToVector() {
        val map = OfflineMap(
            name = "region.mbtiles",
            absolutePath = "/data/region.mbtiles",
            sizeBytes = 1024L,
        )
        assertEquals(OfflineMapKind.VECTOR, map.kind)
    }

    @Test
    fun zoomAndBoundsDefaultToWorldZeroToSixteen() {
        val map = OfflineMap(
            name = "region.mbtiles",
            absolutePath = "/data/region.mbtiles",
            sizeBytes = 1024L,
        )
        assertEquals(0, map.minZoom)
        assertEquals(16, map.maxZoom)
        assertEquals(emptyList<Double>(), map.bounds)
    }

    @Test
    fun zoomAndBoundsCarryPackMetadata() {
        val map = OfflineMap(
            name = "region.mbtiles",
            absolutePath = "/data/region.mbtiles",
            sizeBytes = 1024L,
            format = "png",
            minZoom = 2,
            maxZoom = 14,
            bounds = listOf(-93.5, 44.9, -93.0, 45.2),
        )
        assertEquals(2, map.minZoom)
        assertEquals(14, map.maxZoom)
        assertEquals(listOf(-93.5, 44.9, -93.0, 45.2), map.bounds)
    }

    @Test
    fun demKindCarriesTerrainFormat() {
        val map = OfflineMap(
            name = "alps_dem.mbtiles",
            absolutePath = "/data/alps_dem.mbtiles",
            sizeBytes = 2048L,
            format = "png",
            kind = OfflineMapKind.DEM,
        )
        assertEquals(OfflineMapKind.DEM, map.kind)
        assertEquals("png", map.format)
    }
}
