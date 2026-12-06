// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P23 (C11, A19): the Z-order and fill-opacity contracts that are provable
 * without a live Style.
 *
 * The Style-level half — a blueprint raster actually sitting below
 * WAYPOINTS_LAYER after [insertLayerBelowAnchor] re-stacks the overlays, and
 * GIS layers actually installing in grouped order — needs a live MapLibre
 * Style and is a Glenn-side device check, not a JVM test. What this file
 * pins is the pure logic that half depends on: the opacity a fill hex
 * derives to, the RGB that hex reduces to, and the install order the grouped
 * rebuild follows. If any of these regress, the device behaviour regresses
 * with them and no JVM test would otherwise say so.
 */
final class MapStyleSyncZOrderTest {

    @Test
    fun defaultFillHexKeepsItsVisualOpacity() {
        // GisStyle default "#2039C5F3": alpha 0x20 = 32/255.
        assertEquals(32f / 255f, gisFillOpacity("#2039C5F3"), 1e-6f)
        assertEquals("#39C5F3", gisFillColorRgb("#2039C5F3"))
    }

    @Test
    fun paletteFillHexKeepsItsVisualOpacity() {
        // GisLayersSheet writes "#33" + 6-digit hex: alpha 0x33 = 51/255 = 0.2.
        assertEquals(51f / 255f, gisFillOpacity("#33FF0000"), 1e-6f)
        assertEquals("#FF0000", gisFillColorRgb("#33FF0000"))
    }

    @Test
    fun sixDigitFillHexIsFullyOpaque() {
        // The case A19 warns about: a future 6-digit fill hex must be opaque
        // by derivation, not by the accident of a missing property.
        assertEquals(1.0f, gisFillOpacity("#39C5F3"), 0.0f)
        assertEquals("#39C5F3", gisFillColorRgb("#39C5F3"))
    }

    @Test
    fun eightDigitFillHexBoundsAreExact() {
        assertEquals(1.0f, gisFillOpacity("#FF39C5F3"), 0.0f)
        assertEquals(0.0f, gisFillOpacity("#0039C5F3"), 0.0f)
        assertEquals("#39C5F3", gisFillColorRgb("#FF39C5F3"))
    }

    @Test
    fun malformedFillHexFallsBackToOpaqueAndUnchanged() {
        assertEquals(1.0f, gisFillOpacity("not-a-color"), 0.0f)
        assertEquals(1.0f, gisFillOpacity("#12345"), 0.0f)
        assertEquals(1.0f, gisFillOpacity("#GG39C5F3"), 0.0f)
        assertEquals("not-a-color", gisFillColorRgb("not-a-color"))
        assertEquals("#12345", gisFillColorRgb("#12345"))
        assertEquals("#GG39C5F3", gisFillColorRgb("#GG39C5F3"))
    }

    @Test
    fun gisLayersGroupByTypeAcrossDatasets() {
        assertEquals(
            listOf(
                "user-gis-fill-a",
                "user-gis-fill-b",
                "user-gis-line-a",
                "user-gis-line-b",
                "user-gis-circle-a",
                "user-gis-circle-b",
            ),
            orderedUserGisLayerIds(listOf("a", "b")),
        )
    }

    @Test
    fun noLaterDatasetFillPrecedesAnEarlierDatasetCircle() {
        // The A19 defect restated as an ordering assertion: every fill in the
        // install order comes before every circle, whatever the import order.
        val ids = orderedUserGisLayerIds(listOf("first", "second", "third"))
        val lastFill = ids.lastIndexOf("user-gis-fill-third")
        val firstCircle = ids.indexOf("user-gis-circle-first")
        assertTrue(lastFill < firstCircle)
    }

    @Test
    fun emptyDatasetListOrdersToNothing() {
        assertTrue(orderedUserGisLayerIds(emptyList()).isEmpty())
    }
}
