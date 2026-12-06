// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.geo.gis

import com.sovereignatlas.atlas.core.LngLat
import com.sovereignatlas.atlas.geo.render.RenderGeometry
import com.sovereignatlas.atlas.geo.render.RenderProperty
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class KmlStreamingParserTest {

    @Test
    fun parsesPlacemarkPointWithExtendedData() {
        val kml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <kml xmlns="http://www.opengis.net/kml/2.2">
          <Document>
            <Placemark>
              <name>SAR Command Post</name>
              <description>Primary Base of Operations</description>
              <ExtendedData>
                <Data name="Agency">
                  <value>USFS</value>
                </Data>
                <Data name="OperationalStatus">
                  <value>Active</value>
                </Data>
              </ExtendedData>
              <Point>
                <coordinates>-105.2500,40.1250,1850</coordinates>
              </Point>
            </Placemark>
          </Document>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml, datasetName = "SAR Incident")
        assertEquals(1, dataset.featureCount)
        assertEquals(1, dataset.features.size)
        assertEquals(GisFormat.KML, dataset.format)
        assertEquals(GisSrid.WGS84, dataset.srid)

        val feature = dataset.features.first()
        assertTrue(feature.geometry is RenderGeometry.Point)
        val pt = feature.geometry as RenderGeometry.Point
        assertEquals(-105.2500, pt.coordinates.longitude, 1e-4)
        assertEquals(40.1250, pt.coordinates.latitude, 1e-4)

        assertEquals(RenderProperty.Text("SAR Command Post"), feature.properties["name"])
        assertEquals(RenderProperty.Text("Primary Base of Operations"), feature.properties["description"])
        assertEquals(RenderProperty.Text("USFS"), feature.properties["Agency"])
        assertEquals(RenderProperty.Text("Active"), feature.properties["OperationalStatus"])

        // A1: the third coordinate value (altitude) is carried as elevation_m.
        assertEquals(RenderProperty.Number(1850.0), feature.properties["elevation_m"])
    }

    @Test
    fun pointWithoutAltitudeCarriesNoElevationProperty() {
        val kml = """
        <kml>
          <Placemark>
            <name>Flat Post</name>
            <Point>
              <coordinates>-105.2500,40.1250</coordinates>
            </Point>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        val feature = dataset.features.first()
        assertTrue(!feature.properties.containsKey("elevation_m"))
        val pt = feature.geometry as RenderGeometry.Point
        assertEquals(-105.2500, pt.coordinates.longitude, 1e-4)
        assertEquals(40.1250, pt.coordinates.latitude, 1e-4)
    }

    @Test
    fun parsesSchemaDataSimpleDataIntoProperties() {
        val kml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <kml xmlns="http://www.opengis.net/kml/2.2">
          <Document>
            <Schema name="trails" id="trails">
              <SimpleField name="Agency" type="string"/>
              <SimpleField name="LengthKm" type="double"/>
            </Schema>
            <Placemark>
              <name>Ridge Trail</name>
              <ExtendedData>
                <SchemaData schemaUrl="#trails">
                  <SimpleData name="Agency">USFS</SimpleData>
                  <SimpleData name="LengthKm">12.5</SimpleData>
                </SchemaData>
              </ExtendedData>
              <Point>
                <coordinates>-105.2500,40.1250</coordinates>
              </Point>
            </Placemark>
          </Document>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml, datasetName = "ogr2ogr trails")
        assertEquals(1, dataset.features.size)

        val properties = dataset.features.first().properties
        assertEquals(RenderProperty.Text("Ridge Trail"), properties["name"])
        assertEquals(RenderProperty.Text("USFS"), properties["Agency"])
        assertEquals(RenderProperty.Text("12.5"), properties["LengthKm"])
    }

    @Test
    fun schemaDataCoexistsWithDataAndSkipsEmptyOrNameless() {
        val kml = """
        <kml>
          <Placemark>
            <name>Mixed Post</name>
            <ExtendedData>
              <Data name="Agency">
                <value>NPS</value>
              </Data>
              <SchemaData schemaUrl="#posts">
                <SimpleData name="Agency">USFS</SimpleData>
                <SimpleData name="Status">Active</SimpleData>
                <SimpleData name="Empty"></SimpleData>
                <SimpleData>Nameless</SimpleData>
              </SchemaData>
            </ExtendedData>
            <Point>
              <coordinates>-105.2500,40.1250</coordinates>
            </Point>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)

        val properties = dataset.features.first().properties
        // <Data> keeps precedence on a name collision, preserving prior behaviour.
        assertEquals(RenderProperty.Text("NPS"), properties["Agency"])
        assertEquals(RenderProperty.Text("Active"), properties["Status"])
        assertTrue(!properties.containsKey("Empty"))
        assertTrue(!properties.containsKey("Nameless"))
    }

    @Test
    fun parsesLineStringWithWhitespaceSeparatedCoordinates() {
        val kml = """
        <kml>
          <Placemark>
            <name>Ridge Trail</name>
            <LineString>
              <coordinates>
                -105.2500,40.1250,0
                -105.2600,40.1350,100
                -105.2700,40.1450,200
              </coordinates>
            </LineString>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        val feature = dataset.features.first()
        assertTrue(feature.geometry is RenderGeometry.LineString)
        val line = feature.geometry as RenderGeometry.LineString
        assertEquals(3, line.coordinates.size)
        assertEquals(-105.2500, line.coordinates[0].longitude, 1e-4)
        assertEquals(-105.2700, line.coordinates[2].longitude, 1e-4)
    }

    @Test
    fun parsesPolygonAndClosesUnclosedRings() {
        val kml = """
        <kml>
          <Placemark>
            <name>Containment Zone</name>
            <Polygon>
              <outerBoundaryIs>
                <LinearRing>
                  <coordinates>
                    -105.0,40.0
                    -104.0,40.0
                    -104.0,41.0
                    -105.0,41.0
                  </coordinates>
                </LinearRing>
              </outerBoundaryIs>
            </Polygon>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        val feature = dataset.features.first()
        assertTrue(feature.geometry is RenderGeometry.Polygon)
        val poly = feature.geometry as RenderGeometry.Polygon
        assertEquals(1, poly.coordinates.size)
        assertEquals(5, poly.coordinates[0].size)
        assertEquals(poly.coordinates[0].first(), poly.coordinates[0].last())
    }

    @Test
    fun parsesMultiGeometryPointsAndLineStringAsSeparateFeatures() {
        val kml = """
        <kml>
          <Placemark>
            <name>Crew Positions</name>
            <MultiGeometry>
              <Point>
                <coordinates>-105.2500,40.1250</coordinates>
              </Point>
              <Point>
                <coordinates>-105.2600,40.1350</coordinates>
              </Point>
              <LineString>
                <coordinates>-105.2500,40.1250 -105.2600,40.1350</coordinates>
              </LineString>
            </MultiGeometry>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(3, dataset.features.size)
        assertTrue(dataset.features[0].geometry is RenderGeometry.Point)
        assertTrue(dataset.features[1].geometry is RenderGeometry.Point)
        assertTrue(dataset.features[2].geometry is RenderGeometry.LineString)
        assertEquals(
            RenderProperty.Text("Crew Positions"),
            dataset.features[2].properties["name"],
        )
        val firstPoint = dataset.features[0].geometry as RenderGeometry.Point
        assertEquals(-105.2500, firstPoint.coordinates.longitude, 1e-4)
        val secondPoint = dataset.features[1].geometry as RenderGeometry.Point
        assertEquals(-105.2600, secondPoint.coordinates.longitude, 1e-4)
    }

    @Test
    fun parsesMultiGeometryPolygonsAsMultiPolygon() {
        val kml = """
        <kml>
          <Placemark>
            <name>Two Zones</name>
            <MultiGeometry>
              <Polygon>
                <outerBoundaryIs>
                  <LinearRing>
                    <coordinates>-105.0,40.0 -104.0,40.0 -104.0,41.0 -105.0,41.0</coordinates>
                  </LinearRing>
                </outerBoundaryIs>
              </Polygon>
              <Polygon>
                <outerBoundaryIs>
                  <LinearRing>
                    <coordinates>-103.0,40.0 -102.0,40.0 -102.0,41.0 -103.0,41.0</coordinates>
                  </LinearRing>
                </outerBoundaryIs>
                <innerBoundaryIs>
                  <LinearRing>
                    <coordinates>-102.8,40.2 -102.2,40.2 -102.2,40.8 -102.8,40.8</coordinates>
                  </LinearRing>
                </innerBoundaryIs>
              </Polygon>
            </MultiGeometry>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        val feature = dataset.features.first()
        assertTrue(feature.geometry is RenderGeometry.MultiPolygon)
        val multi = feature.geometry as RenderGeometry.MultiPolygon
        assertEquals(2, multi.coordinates.size)
        assertEquals(1, multi.coordinates[0].size)
        assertEquals(5, multi.coordinates[0][0].size)
        assertEquals(2, multi.coordinates[1].size)
        assertEquals(5, multi.coordinates[1][1].size)
    }

    @Test
    fun parsesSinglePolygonMultiGeometryAsPolygon() {
        val kml = """
        <kml>
          <Placemark>
            <name>One Zone</name>
            <MultiGeometry>
              <Polygon>
                <outerBoundaryIs>
                  <LinearRing>
                    <coordinates>-105.0,40.0 -104.0,40.0 -104.0,41.0 -105.0,41.0</coordinates>
                  </LinearRing>
                </outerBoundaryIs>
              </Polygon>
            </MultiGeometry>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertTrue(dataset.features.first().geometry is RenderGeometry.Polygon)
    }

    @Test
    fun parsesNamespacedPlacemarkAndCoordinates() {
        val kml = """
        <kml:kml xmlns:kml="http://www.opengis.net/kml/2.2">
          <kml:Document>
            <kml:Placemark>
              <kml:name>Prefixed Post</kml:name>
              <kml:Point>
                <kml:coordinates>-105.2500,40.1250</kml:coordinates>
              </kml:Point>
            </kml:Placemark>
          </kml:Document>
        </kml:kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertTrue(dataset.features.first().geometry is RenderGeometry.Point)
        assertEquals(
            RenderProperty.Text("Prefixed Post"),
            dataset.features.first().properties["name"],
        )
    }

    @Test
    fun parsesCdataNameAndEscapedDescription() {
        val kml = """
        <kml>
          <Placemark>
            <name><![CDATA[A & B Post]]></name>
            <description>Fish &amp; Chips</description>
            <Point>
              <coordinates>-105.2500,40.1250</coordinates>
            </Point>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertEquals(
            RenderProperty.Text("A & B Post"),
            dataset.features.first().properties["name"],
        )
        assertEquals(
            RenderProperty.Text("Fish & Chips"),
            dataset.features.first().properties["description"],
        )
    }

    @Test
    fun parseFromStreamMatchesParseStringAcrossReadChunks() {
        val coordinates = (0 until 600).joinToString(" ") { index ->
            val lon = -105.0 - index * 0.0001
            "$lon,40.1250,0"
        }
        val kml = "<kml><Placemark><name>Long Trail</name>" +
            "<LineString><coordinates>$coordinates</coordinates></LineString>" +
            "</Placemark></kml>"
        assertTrue(kml.length > 8192)

        val fromString = KmlStreamingParser.parseString(kml)
        val stream = ByteArrayInputStream(kml.toByteArray(StandardCharsets.UTF_8))
        val fromStream = KmlStreamingParser.parse(stream)
        assertEquals(1, fromString.features.size)
        assertEquals(1, fromStream.features.size)
        val line = fromStream.features.first().geometry as RenderGeometry.LineString
        assertEquals(600, line.coordinates.size)
        assertEquals(-105.0, line.coordinates[0].longitude, 1e-9)
        assertEquals(-105.0 - 599 * 0.0001, line.coordinates[599].longitude, 1e-9)
    }

    @Test
    fun parsesNestedMultiGeometryWithoutLosingPoints() {
        val kml = """
        <kml>
          <Placemark>
            <name>Nested</name>
            <MultiGeometry>
              <MultiGeometry>
                <Point>
                  <coordinates>-105.0,40.0</coordinates>
                </Point>
              </MultiGeometry>
              <Point>
                <coordinates>-104.0,41.0</coordinates>
              </Point>
            </MultiGeometry>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(2, dataset.features.size)
        val first = dataset.features[0].geometry as RenderGeometry.Point
        val second = dataset.features[1].geometry as RenderGeometry.Point
        assertEquals(-105.0, first.coordinates.longitude, 1e-9)
        assertEquals(-104.0, second.coordinates.longitude, 1e-9)
    }

    @Test
    fun cdataContainingClosingTagTextDoesNotTerminatePlacemark() {
        val kml = """
        <kml>
          <Placemark>
            <name>Tagged Note</name>
            <description><![CDATA[Note </Placemark> and <Point> here]]></description>
            <Point>
              <coordinates>-105.2500,40.1250</coordinates>
            </Point>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertTrue(dataset.features.first().geometry is RenderGeometry.Point)
        assertEquals(
            RenderProperty.Text("Note </Placemark> and <Point> here"),
            dataset.features.first().properties["description"],
        )
    }

    @Test
    fun extendedDataMissingValueDoesNotTakeLaterValue() {
        val kml = """
        <kml>
          <Placemark>
            <name>Data Check</name>
            <ExtendedData>
              <Data name="Empty"></Data>
              <Data name="Filled"><value>Yes</value></Data>
              <Data othername="Nope" name="Real"><value>Ok</value></Data>
            </ExtendedData>
            <Point>
              <coordinates>-105.2500,40.1250</coordinates>
            </Point>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        val properties = dataset.features.first().properties
        assertTrue(!properties.containsKey("Empty"))
        assertEquals(RenderProperty.Text("Yes"), properties["Filled"])
        assertEquals(RenderProperty.Text("Ok"), properties["Real"])
        assertTrue(!properties.containsKey("Nope"))
    }

    @Test
    fun parsesPlacemarkWithOpeningTagSplitAcrossReadChunks() {
        val longId = "x".repeat(9000)
        val kml = "<kml><Placemark id=\"$longId\"><name>Long Tag</name>" +
            "<Point><coordinates>-105.2500,40.1250</coordinates></Point>" +
            "</Placemark></kml>"
        val stream = ByteArrayInputStream(kml.toByteArray(StandardCharsets.UTF_8))
        val dataset = KmlStreamingParser.parse(stream)
        assertEquals(1, dataset.features.size)
        assertTrue(dataset.features.first().geometry is RenderGeometry.Point)
        assertEquals(
            RenderProperty.Text("Long Tag"),
            dataset.features.first().properties["name"],
        )
    }

    @Test
    fun oversizedPlacemarkIsSkippedAndLaterPlacemarkStillParses() {
        val oversizedDescription = "a".repeat(2_100_000)
        val kml = "<kml><Placemark><name>Too Big</name>" +
            "<description>$oversizedDescription</description>" +
            "<Point><coordinates>-105.0,40.0</coordinates></Point></Placemark>" +
            "<Placemark><name>Small</name>" +
            "<Point><coordinates>-104.0,41.0</coordinates></Point></Placemark></kml>"
        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertEquals(
            RenderProperty.Text("Small"),
            dataset.features.first().properties["name"],
        )
    }

    @Test
    fun mixedPointAndPolygonInMultiGeometryStaySeparateFeatures() {
        val kml = """
        <kml>
          <Placemark>
            <name>Mixed</name>
            <MultiGeometry>
              <Point>
                <coordinates>-105.0,40.0</coordinates>
              </Point>
              <Polygon>
                <outerBoundaryIs>
                  <LinearRing>
                    <coordinates>-105.0,40.0 -104.0,40.0 -104.0,41.0 -105.0,41.0</coordinates>
                  </LinearRing>
                </outerBoundaryIs>
              </Polygon>
            </MultiGeometry>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(2, dataset.features.size)
        assertTrue(dataset.features[0].geometry is RenderGeometry.Point)
        assertTrue(dataset.features[1].geometry is RenderGeometry.Polygon)
    }

    @Test
    fun justBelowCapPlacemarkIsNotDiscardedByTrailingContent() {
        val nearCapDescription = "a".repeat(1_995_000)
        val kml = "<kml><Placemark><name>Near Cap</name>" +
            "<description>$nearCapDescription</description>" +
            "<Point><coordinates>-105.0,40.0</coordinates></Point></Placemark>" +
            "<Placemark><name>Small</name>" +
            "<Point><coordinates>-104.0,41.0</coordinates></Point></Placemark></kml>"
        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(2, dataset.features.size)
        assertEquals(
            RenderProperty.Text("Near Cap"),
            dataset.features[0].properties["name"],
        )
        assertEquals(
            RenderProperty.Text("Small"),
            dataset.features[1].properties["name"],
        )
    }

    @Test
    fun oversizedCdataTerminatorNearChunkEndDoesNotReplayFakeClosingTag() {
        val chunkSize = 8192
        val prefixAndFakeLength = 167
        val paddingLength = chunkSize * 246 - 30 - prefixAndFakeLength
        val padding = "a".repeat(paddingLength)
        val kml = "<kml><Placemark><name>Too Big</name>" +
            "<description><![CDATA[$padding</Placemark>" +
            "<Placemark><name>Fake2</name>" +
            "<Point><coordinates>-103.0,42.0</coordinates></Point></Placemark>]]></description>" +
            "</Placemark>" +
            "<Placemark><name>Small</name>" +
            "<Point><coordinates>-104.0,41.0</coordinates></Point></Placemark></kml>"
        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertEquals(
            RenderProperty.Text("Small"),
            dataset.features.first().properties["name"],
        )
    }

    @Test
    fun oversizedCdataTerminatorSplitAcrossOverLimitChunkBoundary() {
        val chunkSize = 8192
        val prefixLength = 58
        val paddingLength = chunkSize * 245 - 2 - prefixLength
        val padding = "a".repeat(paddingLength)
        val kml = "<kml><Placemark><name>Too Big</name>" +
            "<description><![CDATA[$padding]]></description>" +
            "</Placemark>" +
            "<Placemark><name>Small</name>" +
            "<Point><coordinates>-104.0,41.0</coordinates></Point></Placemark></kml>"
        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertEquals(
            RenderProperty.Text("Small"),
            dataset.features.first().properties["name"],
        )
    }

    @Test
    fun multiCoordinatePointKeepsFirstAndCountsTheDroppedOnes() {
        // P30/A10: keep-first-only is deliberate, but the dropped coordinates
        // used to vanish silently. They are now counted on the dataset.
        val kml = """
        <kml>
          <Document>
            <Placemark>
              <name>Three</name>
              <Point>
                <coordinates>-105.25,40.125 -104.0,41.0 -103.0,42.0</coordinates>
              </Point>
            </Placemark>
            <Placemark>
              <name>One</name>
              <Point>
                <coordinates>-102.0,43.0</coordinates>
              </Point>
            </Placemark>
          </Document>
        </kml>
        """.trimIndent()
        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(2, dataset.features.size)
        val first = dataset.features.first().geometry as RenderGeometry.Point
        assertEquals(-105.25, first.coordinates.longitude, 1e-9)
        assertEquals(40.125, first.coordinates.latitude, 1e-9)
        assertEquals(2, dataset.droppedPointCoordinates)
    }

    @Test
    fun singleCoordinatePointsDropNothing() {
        val kml = """
        <kml>
          <Document>
            <Placemark>
              <name>One</name>
              <Point>
                <coordinates>-102.0,43.0</coordinates>
              </Point>
            </Placemark>
          </Document>
        </kml>
        """.trimIndent()
        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertEquals(0, dataset.droppedPointCoordinates)
        assertTrue(dataset.notices.isEmpty())
    }

    @Test
    fun unsupportedOverlaysAndTimeElementsAreReportedAsNotices() {
        // P30/A14: GroundOverlay / PhotoOverlay / TimeSpan / TimeStamp used
        // to vanish with no notice. They are now reported on the dataset,
        // and the placemark features still import.
        val kml = """
        <kml>
          <Document>
            <GroundOverlay>
              <name>Scan</name>
              <Icon><href>scan.png</href></Icon>
              <LatLonBox><north>40.0</north><south>39.0</south><east>-104.0</east><west>-105.0</west></LatLonBox>
            </GroundOverlay>
            <PhotoOverlay>
              <name>Photo</name>
            </PhotoOverlay>
            <Placemark>
              <name>Timed</name>
              <TimeSpan><begin>2026-01-01</begin><end>2026-01-02</end></TimeSpan>
              <TimeStamp><when>2026-01-01</when></TimeStamp>
              <Point>
                <coordinates>-105.0,40.0</coordinates>
              </Point>
            </Placemark>
          </Document>
        </kml>
        """.trimIndent()
        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertEquals(4, dataset.notices.size)
        assertTrue(dataset.notices.any { it.startsWith("GroundOverlay not supported as vector overlay") })
        assertTrue(dataset.notices.any { it.startsWith("PhotoOverlay not supported as vector overlay") })
        assertTrue(dataset.notices.any { it.startsWith("TimeSpan metadata not supported") })
        assertTrue(dataset.notices.any { it.startsWith("TimeStamp metadata not supported") })
    }

    @Test
    fun namespacedGroundOverlayIsReportedToo() {
        val kml = """
        <kml xmlns:kml="http://www.opengis.net/kml/2.2">
          <kml:Document>
            <kml:GroundOverlay>
              <kml:name>Scan</kml:name>
            </kml:GroundOverlay>
            <kml:Placemark>
              <kml:name>Kept</kml:name>
              <kml:Point>
                <kml:coordinates>-105.0,40.0</kml:coordinates>
              </kml:Point>
            </kml:Placemark>
          </kml:Document>
        </kml>
        """.trimIndent()
        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertEquals(1, dataset.notices.size)
        assertTrue(dataset.notices.single().startsWith("GroundOverlay not supported as vector overlay"))
    }

    @Test
    fun groundOverlayTagSplitAcrossReadChunksIsCountedOnce() {
        // The 8 KiB chunk boundary falls inside "<GroundOverlay>": the tag
        // must be seen once, not zero times (missed) or twice (tail replay).
        val prefix = "<kml><Document>"
        // "<!--" + x*8163 + "-->" is 8170 chars, so "<GroundOverlay>" starts
        // at 15 + 8170 = 8185 and ends at 8200: chunk 1 ends at 8192, inside
        // the tag.
        val filler = "<!--" + "x".repeat(8163) + "-->"
        val kml = prefix + filler +
            "<GroundOverlay><name>Scan</name></GroundOverlay>" +
            "<Placemark><name>Kept</name>" +
            "<Point><coordinates>-105.0,40.0</coordinates></Point></Placemark>" +
            "</Document></kml>"
        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertEquals(1, dataset.notices.size)
        assertTrue(dataset.notices.single().startsWith("GroundOverlay not supported as vector overlay"))
    }

    // P14 (A4): a NetworkLink-only file used to import as a silent successful
    // 0-feature dataset. It must now fail explicitly instead.
    @Test
    fun rejectsNetworkLinkOnlyKmlInsteadOfEmptyDataset() {
        val kml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <kml xmlns="http://www.opengis.net/kml/2.2">
          <Document>
            <NetworkLink>
              <name>Live feed</name>
              <Link>
                <href>https://example.invalid/feed.kml</href>
                <refreshMode>onInterval</refreshMode>
              </Link>
            </NetworkLink>
          </Document>
        </kml>
        """.trimIndent()

        try {
            KmlStreamingParser.parseString(kml)
            fail("Expected NetworkLink-only KML to be rejected")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("NetworkLink") == true)
            assertTrue(e.message?.contains("not resolved") == true)
        }
    }

    // P14 (A4): the NetworkLink opening tag split across the 8192-char read
    // chunks must still be detected — the partial tag is retained by
    // discardBeforePlacemarkStart and completed by the next chunk.
    @Test
    fun rejectsNetworkLinkOnlyKmlWhenTagSplitAcrossReadChunks() {
        val chunkSize = 8192
        val prefix = "<kml><Document>"
        // "<NetworkLink" starts 6 chars before the first chunk ends, so the
        // tag name itself straddles the chunk boundary.
        val paddingLength = chunkSize - prefix.length - "<Netwo".length
        val padding = "x".repeat(paddingLength)
        val kml = prefix + padding +
            "<NetworkLink><name>Feed</name>" +
            "<Link><href>https://example.invalid/feed.kml</href></Link>" +
            "</NetworkLink></Document></kml>"
        val stream = ByteArrayInputStream(kml.toByteArray(StandardCharsets.UTF_8))

        try {
            KmlStreamingParser.parse(stream)
            fail("Expected NetworkLink-only KML to be rejected")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("NetworkLink") == true)
        }
    }

    // P14 (A4): only the empty case fails. A file that also carries real
    // Placemarks still imports those; the link alone is ignored.
    @Test
    fun parsesPlacemarksAlongsideNetworkLinkWithoutFailing() {
        val kml = """
        <kml>
          <Document>
            <Placemark>
              <name>Base Camp</name>
              <Point>
                <coordinates>-105.2500,40.1250</coordinates>
              </Point>
            </Placemark>
            <NetworkLink>
              <name>Live feed</name>
              <Link>
                <href>https://example.invalid/feed.kml</href>
              </Link>
            </NetworkLink>
          </Document>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertEquals(
            RenderProperty.Text("Base Camp"),
            dataset.features.first().properties["name"],
        )
    }

    @Test
    fun smallImportIsNotMarkedTruncated() {
        val kml = "<kml><Placemark><name>Small</name>" +
            "<Point><coordinates>-105.0,40.0</coordinates></Point></Placemark></kml>"
        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertFalse(dataset.truncated)
        assertEquals(0, dataset.skippedVertices)
        assertEquals(0, dataset.skippedPlacemarks)
    }

    @Test
    fun singleLineStringOverVertexCapReportsTruncatedWithCounts() {
        // A5: one LineString holding MAX_VERTICES + 1 coordinates. The whole
        // geometry is dropped (it cannot be kept whole within the budget),
        // so every one of its vertices counts as skipped.
        val coordinates = (0..KmlStreamingParser.MAX_VERTICES).joinToString(" ") { index ->
            "${-105.0 + index * 0.00001},40.0"
        }
        val kml = "<kml><Placemark><name>Too Long</name>" +
            "<LineString><coordinates>$coordinates</coordinates></LineString>" +
            "</Placemark></kml>"
        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(0, dataset.featureCount)
        assertTrue(dataset.truncated)
        assertEquals(KmlStreamingParser.MAX_VERTICES + 1, dataset.skippedVertices)
        assertEquals(1, dataset.skippedPlacemarks)
    }

    @Test
    fun vertexCapAcrossManyPlacemarksReportsTruncated() {
        // A5: 101 LineStrings of 1,000 vertices each = 101,000 vertices.
        // The first 100 fill the budget exactly; the 101st is never read, so
        // the import is truncated with the cap hit even though the observed
        // skip counts are zero — the unread tail is uncounted by design.
        val placemarks = (0 until 101).joinToString("") { p ->
            val coords = (0 until 1000).joinToString(" ") { i ->
                "${-105.0 - p * 0.001 - i * 0.000001},40.0"
            }
            "<Placemark><name>Trail $p</name>" +
                "<LineString><coordinates>$coords</coordinates></LineString></Placemark>"
        }
        val dataset = KmlStreamingParser.parseString("<kml>$placemarks</kml>")
        assertEquals(100, dataset.featureCount)
        assertEquals(KmlStreamingParser.MAX_VERTICES, dataset.features.sumOf { it.geometry.allCoordinates().size })
        assertTrue(dataset.truncated)
    }

    // A18: the lenient spaced-coordinate behavior, pinned. A space after a
    // comma is one tuple, not three fragments: the audit's exact example
    // "-105.2500, 40.1250, 1850" parses to a single point. (Pre-fix it
    // parsed to zero points — the leniency was intended but not delivered —
    // so this test guards the parser fix, not just the behavior.)
    @Test
    fun parsesPointWithSpacesAfterCommas() {
        val kml = """
        <kml>
          <Placemark>
            <name>Spaced Point</name>
            <Point>
              <coordinates>-105.2500, 40.1250, 1850</coordinates>
            </Point>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        val feature = dataset.features.first()
        assertTrue(feature.geometry is RenderGeometry.Point)
        val pt = feature.geometry as RenderGeometry.Point
        assertEquals(-105.2500, pt.coordinates.longitude, 1e-4)
        assertEquals(40.1250, pt.coordinates.latitude, 1e-4)
    }

    @Test
    fun parsesLineStringWithSpacesAfterCommas() {
        val kml = """
        <kml>
          <Placemark>
            <name>Spaced Trail</name>
            <LineString>
              <coordinates>-105.2500, 40.1250, 0 -105.2600, 40.1350, 100</coordinates>
            </LineString>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        val feature = dataset.features.first()
        assertTrue(feature.geometry is RenderGeometry.LineString)
        val line = feature.geometry as RenderGeometry.LineString
        assertEquals(2, line.coordinates.size)
        assertEquals(-105.2500, line.coordinates[0].longitude, 1e-4)
        assertEquals(40.1350, line.coordinates[1].latitude, 1e-4)
    }

    // A8: rings that enclose no area are dropped — a 2-point outer ring is
    // not a polygon, a collinear 3-point outer ring is not a polygon, and a
    // degenerate inner ring drops only itself while the valid outer ring
    // (and its placemark) survives.
    @Test
    fun degeneratePolygonRingsAreDropped() {
        val kml = """
        <kml>
          <Placemark>
            <name>Two Point Ring</name>
            <Polygon>
              <outerBoundaryIs>
                <LinearRing>
                  <coordinates>-105.0,40.0 -104.0,40.0</coordinates>
                </LinearRing>
              </outerBoundaryIs>
            </Polygon>
          </Placemark>
          <Placemark>
            <name>Collinear Ring</name>
            <Polygon>
              <outerBoundaryIs>
                <LinearRing>
                  <coordinates>-105.0,40.0 -104.0,40.0 -103.0,40.0</coordinates>
                </LinearRing>
              </outerBoundaryIs>
            </Polygon>
          </Placemark>
          <Placemark>
            <name>Good Outer Bad Hole</name>
            <Polygon>
              <outerBoundaryIs>
                <LinearRing>
                  <coordinates>-105.0,40.0 -104.0,40.0 -104.0,41.0 -105.0,41.0</coordinates>
                </LinearRing>
              </outerBoundaryIs>
              <innerBoundaryIs>
                <LinearRing>
                  <coordinates>-102.8,40.2 -102.2,40.2</coordinates>
                </LinearRing>
              </innerBoundaryIs>
            </Polygon>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        val feature = dataset.features.first()
        assertEquals(
            RenderProperty.Text("Good Outer Bad Hole"),
            feature.properties["name"],
        )
        assertTrue(feature.geometry is RenderGeometry.Polygon)
        val poly = feature.geometry as RenderGeometry.Polygon
        assertEquals(1, poly.coordinates.size)
        assertEquals(5, poly.coordinates[0].size)
    }

    // A8: winding is normalized to RFC 7946 — the clockwise exterior comes
    // back counterclockwise, and the counterclockwise hole comes back
    // clockwise.
    @Test
    fun exteriorRingIsNormalizedToCounterClockwise() {
        val kml = """
        <kml>
          <Placemark>
            <name>Wound Zone</name>
            <Polygon>
              <outerBoundaryIs>
                <LinearRing>
                  <coordinates>-105.0,40.0 -105.0,41.0 -104.0,41.0 -104.0,40.0</coordinates>
                </LinearRing>
              </outerBoundaryIs>
              <innerBoundaryIs>
                <LinearRing>
                  <coordinates>-102.8,40.2 -102.2,40.2 -102.2,40.8 -102.8,40.8</coordinates>
                </LinearRing>
              </innerBoundaryIs>
            </Polygon>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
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

    // A9: a Placemark opening tag longer than 16 KB, split across read
    // chunks, survives. The 9,000-char test above passes pre-fix only
    // because the '>' arrives in chunk 2; at 20,000 chars the '>' arrives
    // in chunk 3, after the old 8,192-char discard bound wiped the tag.
    @Test
    fun parsesPlacemarkWithVeryLongOpeningTagSplitAcrossReadChunks() {
        val longId = "x".repeat(20000)
        val kml = "<kml><Placemark id=\"$longId\"><name>Long Tag</name>" +
            "<Point><coordinates>-105.2500,40.1250</coordinates></Point>" +
            "</Placemark></kml>"
        val stream = ByteArrayInputStream(kml.toByteArray(StandardCharsets.UTF_8))
        val dataset = KmlStreamingParser.parse(stream)
        assertEquals(1, dataset.features.size)
        assertTrue(dataset.features.first().geometry is RenderGeometry.Point)
        assertEquals(
            RenderProperty.Text("Long Tag"),
            dataset.features.first().properties["name"],
        )
    }

    @Test
    fun parsesPlacemarkWithHundredKilobyteOpeningTagSplitAcrossReadChunks() {
        val longId = "x".repeat(100000)
        val kml = "<kml><Placemark id=\"$longId\"><name>Long Tag</name>" +
            "<Point><coordinates>-105.2500,40.1250</coordinates></Point>" +
            "</Placemark></kml>"
        val stream = ByteArrayInputStream(kml.toByteArray(StandardCharsets.UTF_8))
        val dataset = KmlStreamingParser.parse(stream)
        assertEquals(1, dataset.features.size)
        assertTrue(dataset.features.first().geometry is RenderGeometry.Point)
        assertEquals(
            RenderProperty.Text("Long Tag"),
            dataset.features.first().properties["name"],
        )
    }

    // A16: a '>' inside a quoted attribute value does not end the tag.
    @Test
    fun parsesPlacemarkWithGreaterThanInQuotedAttribute() {
        val kml = """
        <kml>
          <Placemark id="a>b">
            <name>GT</name>
            <Point>
              <coordinates>-105.2500,40.1250</coordinates>
            </Point>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        assertTrue(dataset.features.first().geometry is RenderGeometry.Point)
        assertEquals(
            RenderProperty.Text("GT"),
            dataset.features.first().properties["name"],
        )
    }

    // A16, sharper: the quoted '>' cases that actually lost data pre-fix —
    // a '>' in a <coordinates> attribute corrupted the coordinate text (the
    // point vanished), and a '>' in a <Data name> made attributeValue
    // return null (the property vanished).
    @Test
    fun greaterThanInQuotedAttributeDoesNotCorruptCoordinatesOrData() {
        val kml = """
        <kml>
          <Placemark>
            <name>Quoted</name>
            <ExtendedData>
              <Data name="x>y">
                <value>Yes</value>
              </Data>
            </ExtendedData>
            <Point>
              <coordinates id="a>b">-105.2500,40.1250</coordinates>
            </Point>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(1, dataset.features.size)
        val feature = dataset.features.first()
        assertTrue(feature.geometry is RenderGeometry.Point)
        val pt = feature.geometry as RenderGeometry.Point
        assertEquals(-105.2500, pt.coordinates.longitude, 1e-4)
        assertEquals(40.1250, pt.coordinates.latitude, 1e-4)
        assertEquals(RenderProperty.Text("Yes"), feature.properties["x>y"])
    }

    // A17: one malformed geometry element drops only itself. The Polygon
    // below has no closing tag; the Point after it in the same placemark
    // still parses.
    @Test
    fun malformedGeometryDoesNotDropLaterGeometries() {
        val kml = """
        <kml>
          <Placemark>
            <name>Broken Middle</name>
            <MultiGeometry>
              <Point>
                <coordinates>-105.0,40.0</coordinates>
              </Point>
              <Polygon>
                <outerBoundaryIs>
                  <LinearRing>
                    <coordinates>-105.0,40.0 -104.0,40.0 -104.0,41.0</coordinates>
                  </LinearRing>
                </outerBoundaryIs>
              <Point>
                <coordinates>-104.0,41.0</coordinates>
              </Point>
            </MultiGeometry>
          </Placemark>
        </kml>
        """.trimIndent()

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(2, dataset.features.size)
        assertTrue(dataset.features[0].geometry is RenderGeometry.Point)
        assertTrue(dataset.features[1].geometry is RenderGeometry.Point)
        val second = dataset.features[1].geometry as RenderGeometry.Point
        assertEquals(-104.0, second.coordinates.longitude, 1e-9)
        assertEquals(41.0, second.coordinates.latitude, 1e-9)
    }

    // A17: a truncated inner ring drops only that ring. The 99,994-point
    // LineString leaves a 6-vertex budget for the polygon placemark: its
    // 4-point outer ring fits, its 4-point inner ring does not (2 left),
    // so the inner ring is truncated — and the polygon keeps its outer ring
    // instead of being dropped whole. The preamble tuples are kept short
    // on purpose: at ~20 chars each the placemark would pass the
    // 2,000,000-char placemark cap and be skipped as oversized, which is
    // a different code path.
    @Test
    fun truncatedInnerRingDropsOnlyThatRing() {
        val preamble = (0 until 99994).joinToString(" ") { index ->
            "${index % 10},${index % 10}"
        }
        val kml = "<kml><Placemark><name>Preamble</name>" +
            "<LineString><coordinates>$preamble</coordinates></LineString>" +
            "</Placemark><Placemark><name>Outer Only</name>" +
            "<Polygon>" +
            "<outerBoundaryIs><LinearRing><coordinates>" +
            "-105.0,40.0 -104.0,40.0 -104.0,41.0 -105.0,41.0" +
            "</coordinates></LinearRing></outerBoundaryIs>" +
            "<innerBoundaryIs><LinearRing><coordinates>" +
            "-102.8,40.2 -102.2,40.2 -102.2,40.8 -102.8,40.8" +
            "</coordinates></LinearRing></innerBoundaryIs>" +
            "</Polygon></Placemark></kml>"

        val dataset = KmlStreamingParser.parseString(kml)
        assertEquals(2, dataset.features.size)
        val feature = dataset.features[1]
        assertEquals(
            RenderProperty.Text("Outer Only"),
            feature.properties["name"],
        )
        assertTrue(feature.geometry is RenderGeometry.Polygon)
        val poly = feature.geometry as RenderGeometry.Polygon
        assertEquals(1, poly.coordinates.size)
        assertEquals(5, poly.coordinates[0].size)
    }
}
