// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.geo.gis

import com.sovereignatlas.atlas.core.LngLat
import com.sovereignatlas.atlas.geo.render.RenderGeometry
import com.sovereignatlas.atlas.geo.render.RenderProperty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoJsonParserTest {

    @Test
    fun parsesFeatureCollectionWithPointsAndLines() {
        val geojson = """
        {
          "type": "FeatureCollection",
          "features": [
            {
              "type": "Feature",
              "id": "pt-1",
              "properties": {
                "name": "Lookout Point",
                "elevation": 2450.5,
                "operational": true
              },
              "geometry": {
                "type": "Point",
                "coordinates": [-105.1234, 40.5678]
              }
            },
            {
              "type": "Feature",
              "id": "line-1",
              "properties": {
                "name": "Access Trail"
              },
              "geometry": {
                "type": "LineString",
                "coordinates": [
                  [-105.1234, 40.5678],
                  [-105.1300, 40.5700]
                ]
              }
            }
          ]
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson, datasetName = "Test Features")
        assertEquals(2, dataset.featureCount)
        assertEquals(2, dataset.features.size)
        assertEquals("Test Features", dataset.name)
        assertEquals(GisFormat.GEOJSON, dataset.format)
        assertEquals(GisSrid.WGS84, dataset.srid)

        val ptFeature = dataset.features[0]
        assertEquals("pt-1", ptFeature.id)
        assertTrue(ptFeature.geometry is RenderGeometry.Point)
        val pt = ptFeature.geometry as RenderGeometry.Point
        assertEquals(-105.1234, pt.coordinates.longitude, 1e-4)
        assertEquals(40.5678, pt.coordinates.latitude, 1e-4)
        assertEquals(RenderProperty.Text("Lookout Point"), ptFeature.properties["name"])
        assertEquals(RenderProperty.Number(2450.5), ptFeature.properties["elevation"])
        assertEquals(RenderProperty.Flag(true), ptFeature.properties["operational"])

        val lineFeature = dataset.features[1]
        assertEquals("line-1", lineFeature.id)
        assertTrue(lineFeature.geometry is RenderGeometry.LineString)
        val line = lineFeature.geometry as RenderGeometry.LineString
        assertEquals(2, line.coordinates.size)
    }

    @Test
    fun parsesPolygonFeature() {
        val geojson = """
        {
          "type": "Feature",
          "id": "poly-1",
          "properties": { "zone": "Incident Perimeter" },
          "geometry": {
            "type": "Polygon",
            "coordinates": [
              [
                [-105.0, 40.0],
                [-104.0, 40.0],
                [-104.0, 41.0],
                [-105.0, 41.0],
                [-105.0, 40.0]
              ]
            ]
          }
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(1, dataset.features.size)
        val f = dataset.features.first()
        assertTrue(f.geometry is RenderGeometry.Polygon)
        val poly = f.geometry as RenderGeometry.Polygon
        assertEquals(1, poly.coordinates.size)
        assertEquals(5, poly.coordinates[0].size)
    }

    @Test
    fun multiPointExpandsToOneFeaturePerPoint() {
        // A6: a MultiPoint of 50 survey pins used to render as 1 pin.
        val coords = (0 until 50).joinToString(",") { i ->
            "[${-105.0 - i * 0.001},40.0]"
        }
        val geojson = """
        {
          "type": "Feature",
          "id": "survey",
          "properties": { "name": "Survey pins" },
          "geometry": { "type": "MultiPoint", "coordinates": [$coords] }
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(50, dataset.features.size)
        assertEquals(50, dataset.featureCount)
        assertFalse(dataset.truncated)
        dataset.features.forEachIndexed { i, feature ->
            assertEquals("survey-$i", feature.id)
            assertTrue(feature.geometry is RenderGeometry.Point)
            val pt = feature.geometry as RenderGeometry.Point
            assertEquals(-105.0 - i * 0.001, pt.coordinates.longitude, 1e-9)
            assertEquals(40.0, pt.coordinates.latitude, 1e-9)
            assertEquals(RenderProperty.Text("Survey pins"), feature.properties["name"])
        }
    }

    @Test
    fun bareMultiPointGeometryAtRootExpandsToo() {
        val geojson = """
        {
          "type": "MultiPoint",
          "coordinates": [[-105.0, 40.0], [-104.0, 40.0], [-103.0, 40.0]]
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(3, dataset.features.size)
        assertEquals("feature-0-0", dataset.features[0].id)
        assertEquals("feature-0-2", dataset.features[2].id)
        assertTrue(dataset.features.all { it.geometry is RenderGeometry.Point })
    }

    @Test
    fun multiLineStringExpandsToOneFeaturePerLine() {
        // A6: only the first line used to survive.
        val geojson = """
        {
          "type": "Feature",
          "id": "routes",
          "geometry": {
            "type": "MultiLineString",
            "coordinates": [
              [[-105.0, 40.0], [-104.0, 40.0]],
              [[-105.0, 41.0], [-104.0, 41.0], [-103.0, 41.0]],
              [[-105.0, 42.0], [-104.0, 42.0]]
            ]
          }
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(3, dataset.features.size)
        assertEquals("routes-0", dataset.features[0].id)
        assertEquals("routes-1", dataset.features[1].id)
        assertEquals("routes-2", dataset.features[2].id)
        assertTrue(dataset.features.all { it.geometry is RenderGeometry.LineString })
        assertEquals(2, (dataset.features[0].geometry as RenderGeometry.LineString).coordinates.size)
        assertEquals(3, (dataset.features[1].geometry as RenderGeometry.LineString).coordinates.size)
        assertEquals(2, (dataset.features[2].geometry as RenderGeometry.LineString).coordinates.size)
    }

    @Test
    fun geometryCollectionFeaturesSurvive() {
        // A6: a GeometryCollection used to drop the whole feature.
        val geojson = """
        {
          "type": "Feature",
          "id": "gc-1",
          "properties": { "name": "Mixed" },
          "geometry": {
            "type": "GeometryCollection",
            "geometries": [
              { "type": "Point", "coordinates": [-105.0, 40.0] },
              { "type": "LineString", "coordinates": [[-105.0, 40.0], [-104.0, 40.0]] },
              {
                "type": "Polygon",
                "coordinates": [[[-105.0, 40.0], [-104.0, 40.0], [-104.0, 41.0], [-105.0, 40.0]]]
              },
              {
                "type": "GeometryCollection",
                "geometries": [
                  { "type": "Point", "coordinates": [-103.0, 40.0] }
                ]
              }
            ]
          }
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(4, dataset.features.size)
        assertEquals("gc-1-0", dataset.features[0].id)
        assertEquals("gc-1-3", dataset.features[3].id)
        assertTrue(dataset.features[0].geometry is RenderGeometry.Point)
        assertTrue(dataset.features[1].geometry is RenderGeometry.LineString)
        assertTrue(dataset.features[2].geometry is RenderGeometry.Polygon)
        assertTrue(dataset.features[3].geometry is RenderGeometry.Point)
        // The nested member keeps the parent feature's properties.
        assertEquals(
            RenderProperty.Text("Mixed"),
            dataset.features[3].properties["name"],
        )
    }

    @Test
    fun nestedPropertyValuesArePreservedAsJsonText() {
        // A6: nested objects/arrays used to be dropped from properties.
        val geojson = """
        {
          "type": "Feature",
          "id": "nested-1",
          "properties": {
            "name": "Station",
            "meta": { "a": 1, "b": [1, 2] },
            "tags": ["alpha", "beta"]
          },
          "geometry": { "type": "Point", "coordinates": [-105.0, 40.0] }
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(1, dataset.features.size)
        val props = dataset.features[0].properties
        assertEquals(RenderProperty.Text("Station"), props["name"])
        assertEquals(RenderProperty.Text("""{"a":1,"b":[1,2]}"""), props["meta"])
        assertEquals(RenderProperty.Text("""["alpha","beta"]"""), props["tags"])
    }

    @Test
    fun singleHugeLineStringIsCappedAndFlagged() {
        // A7: one 1,000,000-point LineString used to pass the vertex budget
        // wholesale. It now keeps the first MAX_VERTICES points and flags
        // the rest as skipped instead of swallowing the file whole.
        val coords = (0 until 1_000_000).joinToString(",") { i ->
            "[${-105.0 + i * 0.0000001},40.0]"
        }
        val geojson = """{"type":"Feature","id":"huge","geometry":{"type":"LineString","coordinates":[$coords]},"properties":{}}"""

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(1, dataset.featureCount)
        val line = dataset.features[0].geometry as RenderGeometry.LineString
        assertEquals(GeoJsonParser.MAX_VERTICES, line.coordinates.size)
        assertEquals(-105.0, line.coordinates.first().longitude, 1e-9)
        assertTrue(dataset.truncated)
        assertEquals(1_000_000 - GeoJsonParser.MAX_VERTICES, dataset.skippedVertices)
        assertEquals(0, dataset.skippedPlacemarks)
    }

    @Test
    fun vertexCapAcrossFeaturesDropsLaterFeaturesWithCounts() {
        // A7: 101 LineStrings of 1,000 vertices each = 101,000 vertices.
        // The first 100 fill the budget exactly; the 101st is parsed and
        // then dropped at the cap, so it counts once toward
        // skippedPlacemarks with its 1,000 vertices in skippedVertices.
        val featuresJson = (0 until 101).joinToString(",") { p ->
            val coords = (0 until 1000).joinToString(",") { i ->
                "[${-105.0 - p * 0.001 - i * 0.000001},40.0]"
            }
            """{"type":"Feature","id":"line-$p","geometry":{"type":"LineString","coordinates":[$coords]},"properties":{}}"""
        }
        val geojson = """{"type":"FeatureCollection","features":[$featuresJson]}"""

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(100, dataset.featureCount)
        assertEquals(GeoJsonParser.MAX_VERTICES, dataset.features.sumOf { it.geometry.allCoordinates().size })
        assertTrue(dataset.truncated)
        assertEquals(1, dataset.skippedPlacemarks)
        assertEquals(1000, dataset.skippedVertices)
    }

    @Test
    fun multiPointPastVertexCapTruncatesAndFlags() {
        // A6 + A7: a MultiPoint past the cap keeps the first MAX_VERTICES
        // points as features and flags the one point it could not keep.
        val coords = (0..GeoJsonParser.MAX_VERTICES).joinToString(",") { i ->
            "[${-105.0 + i * 0.0000001},40.0]"
        }
        val geojson = """{"type":"Feature","id":"pins","geometry":{"type":"MultiPoint","coordinates":[$coords]},"properties":{}}"""

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(GeoJsonParser.MAX_VERTICES, dataset.featureCount)
        assertTrue(dataset.truncated)
        assertEquals(1, dataset.skippedVertices)
        assertEquals(0, dataset.skippedPlacemarks)
    }

    @Test
    fun dropsInvalidCoordinates() {
        val invalidJson = """
        {
          "type": "FeatureCollection",
          "features": [
            {
              "type": "Feature",
              "id": "invalid-1",
              "geometry": {
                "type": "Point",
                "coordinates": [-200.0, 40.0]
              }
            },
            {
              "type": "Feature",
              "id": "valid-1",
              "geometry": {
                "type": "Point",
                "coordinates": [-105.0, 40.0]
              }
            }
          ]
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(invalidJson)
        assertEquals(1, dataset.features.size)
        assertEquals("valid-1", dataset.features[0].id)
    }

    @Test
    fun pointCoordinateAltitudeBecomesElevationProperty() {
        val geojson = """
        {
          "type": "Feature",
          "id": "peak-1",
          "properties": { "name": "Summit" },
          "geometry": {
            "type": "Point",
            "coordinates": [-105.2500, 40.1250, 1850]
          }
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(1, dataset.features.size)
        val f = dataset.features.first()
        assertTrue(f.geometry is RenderGeometry.Point)
        val pt = f.geometry as RenderGeometry.Point
        assertEquals(-105.2500, pt.coordinates.longitude, 1e-4)
        assertEquals(40.1250, pt.coordinates.latitude, 1e-4)
        // A1: the RFC 7946 third position value is carried as elevation_m.
        assertEquals(RenderProperty.Number(1850.0), f.properties["elevation_m"])
        assertEquals(RenderProperty.Text("Summit"), f.properties["name"])
    }

    @Test
    fun smallImportIsNotMarkedTruncated() {
        val geojson = """
        {
          "type": "FeatureCollection",
          "features": [
            {
              "type": "Feature",
              "id": "pt-1",
              "geometry": { "type": "Point", "coordinates": [-105.0, 40.0] }
            }
          ]
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(1, dataset.features.size)
        assertFalse(dataset.truncated)
        assertEquals(0, dataset.skippedVertices)
        assertEquals(0, dataset.skippedPlacemarks)
    }

    @Test
    fun pointWithoutAltitudeCarriesNoElevationProperty() {
        val geojson = """
        {
          "type": "Feature",
          "id": "flat-1",
          "geometry": {
            "type": "Point",
            "coordinates": [-105.2500, 40.1250]
          }
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(1, dataset.features.size)
        assertTrue(!dataset.features.first().properties.containsKey("elevation_m"))
    }

    @Test
    fun explicitElevationPropertyWinsOverCoordinateAltitude() {
        val geojson = """
        {
          "type": "Feature",
          "id": "survey-1",
          "properties": { "elevation_m": 214 },
          "geometry": {
            "type": "Point",
            "coordinates": [-105.2500, 40.1250, 1850]
          }
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(1, dataset.features.size)
        assertEquals(RenderProperty.Number(214.0), dataset.features.first().properties["elevation_m"])
    }

    @Test
    fun featureCollectionOverVertexCapReportsTruncatedWithCounts() {
        // A5: 101 LineStrings of 1,000 vertices each = 101,000 vertices.
        // The first 100 fill the budget exactly; the 101st is parsed and
        // then dropped at the cap, so it counts once toward
        // skippedPlacemarks with its 1,000 vertices in skippedVertices.
        val featuresJson = (0 until 101).joinToString(",") { p ->
            val coords = (0 until 1000).joinToString(",") { i ->
                "[${-105.0 - p * 0.001 - i * 0.000001},40.0]"
            }
            """{"type":"Feature","id":"line-$p","geometry":{"type":"LineString","coordinates":[$coords]},"properties":{}}"""
        }
        val geojson = """{"type":"FeatureCollection","features":[$featuresJson]}"""

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(100, dataset.featureCount)
        assertEquals(GeoJsonParser.MAX_VERTICES, dataset.features.sumOf { it.geometry.allCoordinates().size })
        assertTrue(dataset.truncated)
        assertEquals(1, dataset.skippedPlacemarks)
        assertEquals(1000, dataset.skippedVertices)
    }

    // A8: winding is normalized to RFC 7946 and degenerate holes are
    // dropped individually — the clockwise exterior comes back
    // counterclockwise, the counterclockwise hole comes back clockwise, and
    // the 2-point hole vanishes while the polygon survives.
    @Test
    fun polygonRingsNormalizedAndDegenerateHolesDropped() {
        val geojson = """
        {
          "type": "Feature",
          "id": "poly-1",
          "properties": {},
          "geometry": {
            "type": "Polygon",
            "coordinates": [
              [
                [-105.0, 40.0],
                [-105.0, 41.0],
                [-104.0, 41.0],
                [-104.0, 40.0],
                [-105.0, 40.0]
              ],
              [
                [-102.8, 40.2],
                [-102.2, 40.2],
                [-102.2, 40.8],
                [-102.8, 40.8],
                [-102.8, 40.2]
              ],
              [
                [-102.8, 40.2],
                [-102.2, 40.2]
              ]
            ]
          }
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(1, dataset.features.size)
        val poly = dataset.features.first().geometry as RenderGeometry.Polygon
        assertEquals(2, poly.coordinates.size)
        assertEquals(
            listOf(
                LngLat(-105.0, 40.0),
                LngLat(-104.0, 40.0),
                LngLat(-104.0, 41.0),
                LngLat(-105.0, 41.0),
                LngLat(-105.0, 40.0),
            ),
            poly.coordinates[0],
        )
        assertEquals(
            listOf(
                LngLat(-102.8, 40.2),
                LngLat(-102.8, 40.8),
                LngLat(-102.2, 40.8),
                LngLat(-102.2, 40.2),
                LngLat(-102.8, 40.2),
            ),
            poly.coordinates[1],
        )
    }

    // A8: a polygon whose exterior ring encloses no area is dropped whole.
    @Test
    fun polygonWithDegenerateExteriorRingIsDropped() {
        val geojson = """
        {
          "type": "FeatureCollection",
          "features": [
            {
              "type": "Feature",
              "id": "bad-poly",
              "properties": {},
              "geometry": {
                "type": "Polygon",
                "coordinates": [
                  [
                    [-105.0, 40.0],
                    [-104.0, 40.0]
                  ]
                ]
              }
            },
            {
              "type": "Feature",
              "id": "good-point",
              "properties": {},
              "geometry": {
                "type": "Point",
                "coordinates": [-105.0, 40.0]
              }
            }
          ]
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(1, dataset.features.size)
        assertEquals("good-point", dataset.features[0].id)
    }

    // A8: in a MultiPolygon, a polygon with a degenerate exterior drops
    // while its valid sibling survives.
    @Test
    fun multiPolygonDropsPolygonWithDegenerateExterior() {
        val geojson = """
        {
          "type": "Feature",
          "id": "multi-1",
          "properties": {},
          "geometry": {
            "type": "MultiPolygon",
            "coordinates": [
              [
                [
                  [-105.0, 40.0],
                  [-104.0, 40.0]
                ]
              ],
              [
                [
                  [-103.0, 40.0],
                  [-102.0, 40.0],
                  [-102.0, 41.0],
                  [-103.0, 41.0],
                  [-103.0, 40.0]
                ]
              ]
            ]
          }
        }
        """.trimIndent()

        val dataset = GeoJsonParser.parse(geojson)
        assertEquals(1, dataset.features.size)
        val multi = dataset.features.first().geometry as RenderGeometry.MultiPolygon
        assertEquals(1, multi.coordinates.size)
        assertEquals(1, multi.coordinates[0].size)
        assertEquals(5, multi.coordinates[0][0].size)
    }
}
