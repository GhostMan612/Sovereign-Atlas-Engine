// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.map

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the C4 (P19) scoping rule for [removeBaseLayer]: it removes only what
 * belongs to the base source — the raster base layer itself, or any layer
 * reading from `atlas-base`.
 *
 * The old implementation swept every layer whose id starts with
 * `historical-fill-` / `historical-line-`, which deleted an active vector
 * pack's base layers on any base swap. The sweep is gone: the id alone never
 * decides, only the layer's source does. A live `Style` is needed to exercise
 * [removeBaseLayer] itself, so that half is not JVM-testable (same standing
 * rule as `AtlasMapLayersTest`); this pins the ownership decision it runs on,
 * and the on-device half — the vector layers still rendering after a swap —
 * is a Glenn-side check.
 */
final class MapStyleSyncBaseLayerTest {

    @Test
    fun baseLayerIsOwnedWhateverItsSource() {
        assertTrue(isBaseOwnedLayer(BASE_LAYER_ID, "atlas-base"))
        assertTrue(isBaseOwnedLayer(BASE_LAYER_ID, null))
    }

    @Test
    fun vectorPackFillLayerBoundToBaseIsOwned() {
        assertTrue(
            isBaseOwnedLayer(
                AtlasLayerIds.HISTORICAL_FILL_PREFIX + "water",
                BASE_SOURCE_ID,
            ),
        )
    }

    @Test
    fun vectorPackLineLayerBoundToBaseIsOwned() {
        assertTrue(
            isBaseOwnedLayer(
                AtlasLayerIds.HISTORICAL_LINE_PREFIX + "roads",
                BASE_SOURCE_ID,
            ),
        )
    }

    @Test
    fun samePrefixLayerBoundToAnotherSourceIsNotOwned() {
        // The regression: the old prefix sweep removed these even though they
        // do not belong to the base. A layer that merely shares the prefix
        // but reads from another source survives a base swap.
        assertFalse(
            isBaseOwnedLayer(
                AtlasLayerIds.HISTORICAL_FILL_PREFIX + "water",
                "some-other-source",
            ),
        )
        assertFalse(
            isBaseOwnedLayer(
                AtlasLayerIds.HISTORICAL_LINE_PREFIX + "roads",
                "some-other-source",
            ),
        )
    }

    @Test
    fun unrelatedLayerBoundToAnotherSourceIsNotOwned() {
        assertFalse(isBaseOwnedLayer(AtlasLayerIds.WAYPOINTS_LAYER, "waypoints-source"))
        assertFalse(isBaseOwnedLayer("background", null))
    }

    @Test
    fun anyLayerReadingTheBaseSourceIsOwned() {
        // Removal is scoped by source, not by name: whatever reads from the
        // base source has to go before the source itself can be swapped.
        assertTrue(isBaseOwnedLayer("anything-reading-the-base", BASE_SOURCE_ID))
    }
}
