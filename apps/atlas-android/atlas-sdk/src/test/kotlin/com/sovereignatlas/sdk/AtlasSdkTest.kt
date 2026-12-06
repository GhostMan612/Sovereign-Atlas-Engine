// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.sdk

import com.sovereignatlas.atlas.core.AtlasBoundingBox
import com.sovereignatlas.atlas.core.knowledge.ConfidenceScore
import com.sovereignatlas.atlas.core.knowledge.EntityType
import com.sovereignatlas.atlas.core.knowledge.HistoricalDossier
import com.sovereignatlas.atlas.core.knowledge.SourceCitation
import com.sovereignatlas.atlas.core.knowledge.TemporalInterval
import com.sovereignatlas.atlas.geo.AtlasCoordinate
import com.sovereignatlas.atlas.geo.navigation.RoadClass
import com.sovereignatlas.atlas.geo.navigation.RoadNetworkGraph
import com.sovereignatlas.atlas.geo.navigation.RoadRouteRequest
import com.sovereignatlas.atlas.geo.navigation.TravelProfile
import com.sovereignatlas.atlas.layers.compositor.LayerAttribution
import com.sovereignatlas.atlas.layers.compositor.LayerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AtlasSdkTest {

    @Test
    fun sdkVersionIsStableAndPublished() {
        // P25 (D4): the value is asserted against the single version source
        // by VersionContractTest; only the shape is pinned here so a version
        // bump does not need a second edit in every consumer test.
        assertTrue(AtlasSdk.VERSION.matches(Regex("\\d+\\.\\d+\\.\\d+")))
    }

    @Test
    fun sdkSpatialCalculatesDistancesAndBearings() {
        val denver = AtlasCoordinate(39.7392, -104.9903)
        val boulder = AtlasCoordinate(40.0150, -105.2705)

        val distanceMeters = AtlasSdk.Spatial.distanceMeters(denver, boulder)
        assertTrue(distanceMeters in 38000.0..42000.0)

        val bearingDeg = AtlasSdk.Spatial.bearingDegrees(denver, boulder)
        assertTrue(bearingDeg in 310.0..330.0)

        val mgrs = AtlasSdk.Spatial.toMgrs(denver)
        assertTrue(mgrs.startsWith("13S"))
    }

    @Test
    fun sdkNavigationPlansRouteWithResultType() {
        val graph = RoadNetworkGraph.Builder()
            .addNode(1L, 37.7749, -122.4194)
            .addNode(2L, 37.7755, -122.4180)
            .addEdge(101L, 1L, 2L, 150.0, 50.0, "Market St", RoadClass.PRIMARY)
            .build()

        val engine = AtlasSdk.Navigation.createRoutingEngine(graph)
        val request = RoadRouteRequest(1L, 2L, TravelProfile.DRIVING)
        val result = AtlasSdk.Navigation.planRoute(engine, request)

        assertTrue(result.isSuccess)
        val route = result.getOrNull()
        assertNotNull(route)
        assertEquals(150.0, route!!.totalDistanceMeters, 0.001)
    }

    @Test
    fun sdkLayersCompositorManagesRenderOrderAndAttribution() {
        val compositor = AtlasSdk.Layers.createCompositor()
        val topo = AtlasSdk.Layers.createDescriptor(
            id = "topo",
            title = "USGS Topo",
            type = LayerType.BASEMAP,
            defaultZIndex = 1,
            attribution = LayerAttribution("USGS", "Public Domain", "USGS National Map"),
        )
        val roads = AtlasSdk.Layers.createDescriptor(
            id = "roads",
            title = "Road Overlay",
            type = LayerType.VECTOR_OVERLAY,
            defaultZIndex = 10,
            attribution = LayerAttribution("OSM", "ODbL", "© OpenStreetMap"),
        )
        compositor.registerLayer(roads)
        compositor.registerLayer(topo)

        val sorted = compositor.getRenderStack()
        assertEquals("topo", sorted[0].descriptor.id)
        assertEquals("roads", sorted[1].descriptor.id)

        val rollup = compositor.getAttributionRollup()
        assertTrue(rollup.contains("USGS"))
        assertTrue(rollup.contains("OpenStreetMap"))
    }

    @Test
    fun sdkKnowledgeIndexesAndQueriesTemporalDossiers() {
        val index = AtlasSdk.Knowledge.createIndex()
        val dossier = HistoricalDossier(
            id = "fort-point",
            name = "Fort Point",
            entityType = EntityType.STRUCTURE,
            temporal = TemporalInterval(1853, 1914),
            latitude = 37.8106,
            longitude = -122.4770,
            description = "Seacoast fortification",
            confidence = ConfidenceScore.CONFIRMED,
            primaryCitation = SourceCitation("NPS-FP", "HABS CA-1230", "NPS", 1934, "NPS", "Public Domain"),
        )
        index.insert(dossier)

        val queryBox = AtlasBoundingBox(37.80, -122.48, 37.82, -122.46)
        val hits = index.querySpatial(queryBox)
        assertEquals(1, hits.size)
        assertEquals("Fort Point", hits.first().name)
    }

    @Test
    fun sdkTacticalExposesMeshAndDtnFacets() {
        val payload = "RADAR-REPORT".toByteArray()
        val frame = AtlasSdk.Tactical.encodeMeshtasticFrame(payload)
        val decoded = AtlasSdk.Tactical.decodeMeshtasticStream(frame)
        assertEquals(1, decoded.frames.size)

        val report = com.sovereignatlas.atlas.tactical.mesh.FragmentAckReport(
            transferId = "xfer-facade",
            round = 2,
            totalChunks = 5,
            contiguousHigh = 2,
            windowBase = 2,
            missing = booleanArrayOf(true, false, true),
        )
        val encodedReport = AtlasSdk.Tactical.encodeAckReports(listOf(report))
        val decodedReport = AtlasSdk.Tactical.decodeAckReports(encodedReport)
        assertNotNull(decodedReport)
        assertEquals(5, decodedReport!!.first().totalChunks)

        val store = AtlasSdk.Tactical.createFragmentStore()
        val outcome = store.registerInbound(
            transferId = "xfer-facade",
            chunkIndex = 0,
            totalChunks = 3,
            tier = com.sovereignatlas.atlas.tactical.dtn.FragmentTier.PUBLIC,
            counterpartyId = "peer-alpha",
            expiresAt = 0L,
            frame = "P0".toByteArray(),
        )
        assertEquals(com.sovereignatlas.atlas.tactical.dtn.RegisterOutcome.STORED, outcome)

        val ledger = AtlasSdk.Tactical.createPeerPenaltyLedger<String>()
        assertFalse(ledger.isBlocked("node-ok"))
    }
}
