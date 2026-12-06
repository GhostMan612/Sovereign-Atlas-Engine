// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.map

import com.sovereignatlas.atlas.core.LngLat
import com.sovereignatlas.atlas.geo.render.RenderFeature
import com.sovereignatlas.atlas.geo.render.RenderFeatureCollection
import com.sovereignatlas.atlas.geo.render.RenderGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pure-to-MapLibre id mapping, and the hit-test contract it exists to serve.
 *
 * A REGRESSION THIS FILE EXISTS TO PREVENT. The seam extraction made `id` a
 * first-class field on `RenderFeature` and stopped writing it into the property bag.
 * The conversion was never updated to write it to MapLibre's ROOT id, and the tap
 * handler kept reading `getStringProperty("id")`. Result: the id went nowhere,
 * `getStringProperty` returned null, selection cleared, and tapping a waypoint did
 * nothing at all.
 *
 * The reason it survived a green gate is the point. Paint was unaffected — points and
 * lines drew correctly on hardware — so a JVM suite asserting only that features
 * reached their source would have stayed green through a completely broken
 * interaction path. These tests assert the round trip that a tap depends on.
 */
final class MapLibreFeatureSinkIdTest {

    private val sink = MapLibreFeatureSink { null }

    @Test
    fun thePureIdIsNotBlank() {
        // Was a fixture-only assertion that never touched the sink: it checked the
        // id on the RenderFeature it had just built. Now it converts through the
        // production sink and asserts the id survives on the MapLibre feature —
        // the root id is what queryRenderedFeatures returns to the tap handler.
        val converted = sink.toMapLibre(
            RenderFeature(
                geometry = RenderGeometry.Point(LngLat(longitude = -93.1, latitude = 44.9)),
                id = "wp-1",
            ),
        )

        assertTrue("the converted root id must be non-blank", !converted.id().isNullOrBlank())
        // The deleted helper hardcoded a point with longitude and latitude swapped
        // (44.9, -93.1) and ignored the feature's geometry entirely. The production
        // conversion must carry the feature's own coordinates through in order:
        // Minneapolis is longitude -93.1, latitude 44.9.
        val point = converted.geometry() as org.maplibre.geojson.Point
        assertEquals(-93.1, point.longitude(), 0.0)
        assertEquals(44.9, point.latitude(), 0.0)
    }

    @Test
    fun aHitTestReadsTheRootIdAndNotAProperty() {
        // The contract in one assertion, stated as the tap handler now reads it.
        // `Feature.fromGeometry(geometry, properties, id)` is the three-argument
        // overload where the String is the ROOT id — probed with atlas_maplibre_probe
        // rather than assumed, since the overload set also includes a BoundingBox.
        val converted = sink.toMapLibre(
            RenderFeature(
                geometry = RenderGeometry.Point(LngLat(longitude = -93.1, latitude = 44.9)),
                id = "wp-select-me",
            ),
        )

        assertNotNull("queryRenderedFeatures must return the id", converted.id())
        assertEquals("wp-select-me", converted.id())
    }

    @Test
    fun theIdIsWrittenToTheRootIdAndThePropertyBag() {
        // REVERSES AN EARLIER ASSERTION IN THIS FILE. The previous version asserted
        // the id was ABSENT from the property bag, on the reasoning that one source of
        // truth cannot drift. That reasoning was wrong: the requirement is that a tap
        // selects the waypoint it hit, not that there is exactly one place the id
        // lives. Writing root-only was the right theory and it did not work on the
        // device, so the requirement wins and the preference loses.
        //
        // The cost of two channels is that they must AGREE. The tap handler logs when
        // they disagree, and this test pins both to the same value.
        val converted = sink.toMapLibre(
            RenderFeature(
                geometry = RenderGeometry.Point(LngLat(longitude = -93.1, latitude = 44.9)),
                id = "wp-both",
            ),
        )

        assertEquals("wp-both", converted.id())
        assertEquals(
            "the two channels must carry the same id",
            converted.id(),
            converted.getStringProperty(MapLibreFeatureSink.PROPERTY_ID),
        )
    }

    @Test
    fun anExplicitIdPropertyCannotShadowTheFirstClassId() {
        // A mapper that put its own "id" property in would have been overwritten by
        // the first-class field, which is the correct precedence: the field is the
        // model's identity and a property called id is a coincidence of naming.
        val converted = sink.toMapLibre(
            RenderFeature(
                geometry = RenderGeometry.Point(LngLat(longitude = -93.1, latitude = 44.9)),
                id = "wp-authoritative",
                properties = mapOf(
                    MapLibreFeatureSink.PROPERTY_ID to
                        com.sovereignatlas.atlas.geo.render.RenderProperty.Text("spoofed"),
                ),
            ),
        )

        assertEquals("wp-authoritative", converted.id())
        assertEquals(
            "wp-authoritative",
            converted.getStringProperty(MapLibreFeatureSink.PROPERTY_ID),
        )
    }

    @Test
    fun everyWaypointFeatureSurvivesWithASelectableId() {
        // The end-to-end shape of the bug: a collection of real mappers' output must
        // yield features whose root ids are all non-blank, because that is exactly
        // what the tap handler iterates.
        //
        // Was asserted over an identity `convert()` helper that wrapped the list in
        // a RenderFeatureCollection and returned it unchanged — the collection
        // conversion itself was never exercised. Now it goes through the production
        // collection overload of `toMapLibre`.
        val ids = listOf("wp-a", "wp-b", "wp-c")

        val converted = sink.toMapLibre(
            RenderFeatureCollection(
                ids.map {
                    RenderFeature(
                        geometry = RenderGeometry.Point(LngLat(longitude = -93.1, latitude = 44.9)),
                        id = it,
                    )
                },
            ),
        )

        val features = converted.features()
        assertNotNull("the conversion must yield features", features)
        assertEquals(3, features!!.size)
        for ((index, id) in ids.withIndex()) {
            assertEquals(id, features[index].id())
            assertTrue("a blank id cannot be selected", !features[index].id().isNullOrBlank())
        }
    }

    @Test
    fun aMarkerUidIsTheRootIdSoAMeshMarkerIsSelectable() {
        // CotMarker.uid was also demoted to a first-class field by the same change.
        val converted = sink.toMapLibre(
            RenderFeature(
                geometry = RenderGeometry.Point(LngLat(longitude = -93.1, latitude = 44.9)),
                id = "m-42",
                properties = mapOf(
                    com.sovereignatlas.atlas.geo.render.RenderProperty.Text("hostile")
                        .let { "callsign" to it },
                ),
            ),
        )

        assertEquals("m-42", converted.id())
        assertEquals(
            "hostile",
            converted.getStringProperty("callsign"),
        )
    }

    @Test
    fun propertiesAndTheRootIdCoexistIndependently() {
        // A feature can carry an id AND properties. They are different channels and
        // the style expression reads the latter while the tap handler reads the
        // former; conflating them is what broke selection.
        val converted = sink.toMapLibre(
            RenderFeature(
                geometry = RenderGeometry.Point(LngLat(longitude = -93.1, latitude = 44.9)),
                id = "wp-props",
                properties = mapOf(
                    "label" to com.sovereignatlas.atlas.geo.render.RenderProperty.Text("Bridge"),
                    "bearing" to com.sovereignatlas.atlas.geo.render.RenderProperty.Number(90.0),
                ),
            ),
        )

        assertEquals("wp-props", converted.id())
        assertEquals("Bridge", converted.getStringProperty("label"))
        assertEquals(90.0, converted.getNumberProperty("bearing")!!.toDouble(), 0.0)
    }

    @Test
    fun theNoStylePathIsNotJvmTestableAndSaysSo() {
        // There is deliberately NO test that calls replace() with a null style.
        //
        // A missing style is a normal state during startup — 23 listeners re-read the
        // style from Compose state, and the gap between setStyle and onStyleLoaded is
        // real — so the path matters. But it logs, and android.util.Log throws
        // RuntimeException("Stub!") on the JVM because this project sets no
        // returnDefaultValues. Calling it cannot be asserted here.
        //
        // Asserted instead: the constraint itself. If this test ever fails, the project
        // gained returnDefaultValues and the no-style path became testable, at which
        // point someone should add that test rather than leave the gap.
        val threw = runCatching {
            MapLibreFeatureSink { null }.replace(
                com.sovereignatlas.atlas.geo.render.AtlasLayer.Waypoints,
                RenderFeatureCollection(
                    listOf(
                        RenderFeature(
                            geometry = RenderGeometry.Point(
                                LngLat(longitude = -93.1, latitude = 44.9),
                            ),
                            id = "wp-no-style",
                        ),
                    ),
                ),
            )
        }

        assertTrue(
            "replace() with a null style is expected to throw Stub! on the JVM. If it " +
                "no longer does, android.util.Log became usable and the no-style path " +
                "should gain a real test",
            threw.isFailure,
        )
    }

}
