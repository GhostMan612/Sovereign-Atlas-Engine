// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.map

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P2 (audit C1): the blank terrain style's `terrain.source` must name a
 * declared `raster-dem` source. The old style declared `"sources": {}` and
 * relied on `ensureDemSource()` inside `onStyleLoaded` — which never runs
 * if the style fails to load, leaving a dangling terrain reference and, with
 * no failure listener, a hung splash.
 */
final class BlankStyleTerrainTest {

    private val demUrl = "http://127.0.0.1:8123/dem/{z}/{x}/{y}.png"

    @Test
    fun blankStyleTerrainDeclaresAtlasDemRasterDemSource() {
        val json = Json.parseToJsonElement(blankStyleTerrainJson(demUrl)).jsonObject

        assertEquals(8, json.getValue("version").jsonPrimitive.int)
        val sources = json.getValue("sources").jsonObject
        val dem = sources.getValue("atlas-dem").jsonObject
        assertEquals("raster-dem", dem.getValue("type").jsonPrimitive.content)
        assertEquals("mapbox", dem.getValue("encoding").jsonPrimitive.content)
        assertEquals(demUrl, dem.getValue("tiles").jsonArray.single().jsonPrimitive.content)
        assertEquals(256, dem.getValue("tileSize").jsonPrimitive.int)

        val terrain = json.getValue("terrain").jsonObject
        assertEquals("atlas-dem", terrain.getValue("source").jsonPrimitive.content)
        assertEquals(1.0, terrain.getValue("exaggeration").jsonPrimitive.double, 0.0)
    }

    @Test
    fun renderedTerrainStyleContainsNoPlaceholder() {
        val rendered = blankStyleTerrainJson(demUrl)
        assertFalse(rendered.contains("___DEM_TILE_URL___"))
        assertTrue(rendered.contains(demUrl))
    }

    @Test
    fun terrainTemplateDeclaresSourceWithPlaceholder() {
        // The const is a template, not a loadable style: it must be rendered
        // through blankStyleTerrainJson. Pin the placeholder so a future edit
        // that drops it (or a call site that passes the const raw) fails
        // loudly here instead of shipping a dangling terrain reference.
        assertTrue(BLANK_STYLE_TERRAIN.contains("___DEM_TILE_URL___"))
        assertTrue(BLANK_STYLE_TERRAIN.contains("\"atlas-dem\""))
        assertTrue(BLANK_STYLE_TERRAIN.contains("\"raster-dem\""))
    }

    @Test
    fun blankStyleHasNoTerrain() {
        val json = Json.parseToJsonElement(BLANK_STYLE).jsonObject
        assertFalse(json.containsKey("terrain"))
        assertTrue(json.getValue("sources").jsonObject.isEmpty())
    }
}
