// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.map

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the single-DEM-owner rule (audit C3 / P18): the MBTiles style JSON
 * builder performs no DEM installation. The old three-argument overload
 * string-spliced a second `raster-dem` source (`dem-source`) plus a second
 * hillshade layer (`hillshade-layer`) into the style whenever a DEM URL was
 * supplied on the swap path, while `onStyleLoaded` also installed
 * `atlas-dem` + `atlas-terrain-hillshade` at runtime — double hillshade
 * shading, duplicate DEM tile fetching, two hillshade layers at different
 * Z positions. The surgery is deleted; terrain is owned solely by
 * `ensureDemSource` + `syncTerrainHillshade` in `onStyleLoaded`.
 *
 * The template below mirrors `app/src/main/assets/offline_style.json`
 * (the `___FILE_URI___` placeholder, the `atlas-offline` source, the
 * `water` layer the old surgery anchored on). The runtime half — exactly
 * one `raster-dem` source and one hillshade layer on the live style after
 * a swap — needs a live MapLibre `Style` and is a Glenn-side device check.
 */
class BuildMbtilesStyleJsonTest {

    private val template = """
        {
          "version": 8,
          "name": "Atlas Offline",
          "sources": {
            "atlas-offline": {
              "type": "vector",
              "url": "___FILE_URI___"
            }
          },
          "layers": [
            {
              "id": "background",
              "type": "background",
              "paint": { "background-color": "#121212" }
            },
            {
              "id": "water",
              "type": "fill",
              "source": "atlas-offline",
              "source-layer": "water",
              "paint": { "fill-color": "#0e3a5d" }
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `style json contains no dem source and no hillshade layer`() {
        val json = buildMbtilesStyleJsonFromTemplate(template, "/storage/pack.mbtiles")

        assertFalse(json.contains("dem-source"))
        assertFalse(json.contains("hillshade-layer"))
        assertFalse(json.contains("raster-dem"))
        assertFalse(json.contains("hillshade"))
    }

    @Test
    fun `style json still substitutes the pack file uri and keeps the offline source`() {
        val json = buildMbtilesStyleJsonFromTemplate(template, "/storage/pack.mbtiles")

        assertTrue(json.contains("mbtiles://file:///storage/pack.mbtiles"))
        assertFalse(json.contains("___FILE_URI___"))
        assertTrue(json.contains("\"atlas-offline\""))
        assertTrue(json.contains("\"id\": \"water\""))
    }
}
