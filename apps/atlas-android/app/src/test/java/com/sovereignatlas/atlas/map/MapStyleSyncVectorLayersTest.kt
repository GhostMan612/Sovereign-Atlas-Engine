// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins audit B5/C10: the offline style's vector layers are generated from
 * the pack's `vector_layers` metadata, not hardcoded to `water` / `roads`.
 * `buildVectorLayersJson` is pure string building, so it is JVM-testable
 * without a Style or a Context; the template substitution around it
 * (`___VECTOR_LAYERS___` in offline_style.json) is covered by inspection
 * plus CI, and on-device rendering is Glenn-side.
 */
final class MapStyleSyncVectorLayersTest {
    @Test
    fun generatesFillAndLinePerDeclaredLayer() {
        val json = buildVectorLayersJson(listOf("parcels", "patents"))
        assertTrue(json.contains("\"source-layer\": \"parcels\""))
        assertTrue(json.contains("\"source-layer\": \"patents\""))
        assertTrue(json.contains("\"id\": \"historical-fill-parcels\""))
        assertTrue(json.contains("\"id\": \"historical-line-parcels\""))
        assertTrue(json.contains("\"id\": \"historical-fill-patents\""))
        assertTrue(json.contains("\"id\": \"historical-line-patents\""))
        assertTrue(json.contains("\"type\": \"fill\""))
        assertTrue(json.contains("\"type\": \"line\""))
    }

    @Test
    fun neverHardcodesWaterOrRoads() {
        val json = buildVectorLayersJson(listOf("parcels", "patents"))
        assertFalse(json.contains("water"))
        assertFalse(json.contains("roads"))
    }

    @Test
    fun layersComeFromTheSingleAtlasOfflineSource() {
        val json = buildVectorLayersJson(listOf("parcels"))
        assertTrue(json.contains("\"source\": \"atlas-offline\""))
        assertFalse(json.contains("atlas-base"))
    }

    @Test
    fun preservesMetadataOrder() {
        val json = buildVectorLayersJson(listOf("a", "b", "c"))
        val a = json.indexOf("\"source-layer\": \"a\"")
        val b = json.indexOf("\"source-layer\": \"b\"")
        val c = json.indexOf("\"source-layer\": \"c\"")
        assertTrue(a >= 0 && b > a && c > b)
    }

    @Test
    fun emptyListYieldsEmptyString() {
        assertEquals("", buildVectorLayersJson(emptyList()))
    }

    @Test
    fun escapesQuotesAndBackslashesInLayerIds() {
        val json = buildVectorLayersJson(listOf("a\"b\\c"))
        assertTrue(json.contains("\"source-layer\": \"a\\\"b\\\\c\""))
        assertTrue(json.contains("\"id\": \"historical-fill-a\\\"b\\\\c\""))
    }
}
