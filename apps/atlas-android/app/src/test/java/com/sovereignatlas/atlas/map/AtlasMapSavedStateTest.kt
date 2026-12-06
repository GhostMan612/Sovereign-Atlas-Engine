// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.map

import com.sovereignatlas.atlas.core.HistoricalRecord
import com.sovereignatlas.atlas.core.LngLat
import com.sovereignatlas.atlas.core.knowledge.ConfidenceScore
import com.sovereignatlas.atlas.core.knowledge.EntityType
import com.sovereignatlas.atlas.core.knowledge.HistoricalDossier
import com.sovereignatlas.atlas.core.knowledge.HistoricalKnowledgeIndex
import com.sovereignatlas.atlas.core.knowledge.SourceCitation
import com.sovereignatlas.atlas.core.knowledge.TemporalInterval
import com.sovereignatlas.atlas.geo.gis.GisDataset
import com.sovereignatlas.atlas.geo.gis.GisFeature
import com.sovereignatlas.atlas.geo.gis.GisFormat
import com.sovereignatlas.atlas.geo.gis.GisSrid
import com.sovereignatlas.atlas.geo.gis.InMemoryGisRepository
import com.sovereignatlas.atlas.geo.render.RenderGeometry
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Rotation survival (audit C8 / plan P21): the savers are the only part of
 * the restore path that can run on the JVM — the MapView bundle round-trip
 * and the Compose `rememberSaveable` wiring are verified on device (Moto G).
 * Each test drives save -> restore directly, which is exactly the path the
 * SavedStateRegistry takes across a rotation.
 */
final class AtlasMapSavedStateTest {

    private fun record() = HistoricalRecord(
        id = "rec-1",
        title = "Patent 123",
        description = "A surveyed parcel",
        date = "1901",
        sourceLayer = "historical-fill-patents",
    )

    private fun dossier() = HistoricalDossier(
        id = "dossier-1",
        name = "Test Dossier",
        entityType = EntityType.PLACE,
        temporal = TemporalInterval(validFromYear = 1900, validToYear = 1910),
        latitude = 45.0,
        longitude = -93.0,
        description = "A test dossier",
        confidence = ConfidenceScore.CONFIRMED,
        primaryCitation = SourceCitation(
            citationId = "cite-1",
            title = "Test citation",
            authorOrArchive = "Archive",
            publicationYear = 1900,
            urlOrShelfmark = "shelf-1",
            license = "Public domain",
        ),
    )

    private fun feature() = GisFeature(
        id = "feat-1",
        geometry = RenderGeometry.Point(LngLat(longitude = -93.0, latitude = 45.0)),
    )

    private fun dataset() = GisDataset(
        id = "ds-1",
        name = "Survey pins",
        format = GisFormat.GEOJSON,
        srid = GisSrid.WGS84,
        featureCount = 1,
        features = listOf(feature()),
    )

    @Test
    fun recordSaverRoundTrips() {
        val saved = HistoricalRecordFlowSaver.save(MutableStateFlow<HistoricalRecord?>(record()))
        val restored = HistoricalRecordFlowSaver.restore(saved!!)
        assertEquals(record(), restored?.value)
    }

    @Test
    fun recordSaverNullStaysNull() {
        assertNull(HistoricalRecordFlowSaver.save(MutableStateFlow<HistoricalRecord?>(null)))
    }

    @Test
    fun recordSaverRejectsMalformedSave() {
        assertNull(HistoricalRecordFlowSaver.restore(listOf("only", "two"))?.value)
    }

    @Test
    fun dossierSaverRoundTrips() {
        val index = HistoricalKnowledgeIndex().also { it.insert(dossier()) }
        val saver = historicalDossierFlowSaver(index)
        val saved = saver.save(MutableStateFlow<HistoricalDossier?>(dossier()))
        val restored = saver.restore(saved!!)
        assertEquals(dossier(), restored?.value)
    }

    @Test
    fun dossierSaverNullStaysNull() {
        val index = HistoricalKnowledgeIndex().also { it.insert(dossier()) }
        assertNull(historicalDossierFlowSaver(index).save(MutableStateFlow<HistoricalDossier?>(null)))
    }

    @Test
    fun dossierSaverUnknownIdRestoresNull() {
        val index = HistoricalKnowledgeIndex()
        val saver = historicalDossierFlowSaver(index)
        val restored = saver.restore("dossier-1")
        assertNull(restored?.value)
    }

    @Test
    fun gisSaverRoundTrips() {
        val repository = InMemoryGisRepository().also { it.addDataset(dataset()) }
        val saver = gisFeatureSelectionSaver(repository)
        val saved = saver.save(feature() to "Survey pins")
        val restored = saver.restore(saved!!)
        assertEquals(feature() to "Survey pins", restored)
    }

    @Test
    fun gisSaverNullStaysNull() {
        val repository = InMemoryGisRepository().also { it.addDataset(dataset()) }
        assertNull(gisFeatureSelectionSaver(repository).save(null))
    }

    @Test
    fun gisSaverUnknownDatasetRestoresNull() {
        val repository = InMemoryGisRepository()
        val saver = gisFeatureSelectionSaver(repository)
        assertNull(saver.restore(listOf("feat-1", "Survey pins")))
    }

    @Test
    fun gisSaverUnknownFeatureRestoresNull() {
        val repository = InMemoryGisRepository().also { it.addDataset(dataset()) }
        val saver = gisFeatureSelectionSaver(repository)
        assertNull(saver.restore(listOf("feat-999", "Survey pins")))
    }

    @Test
    fun gisSaverRejectsMalformedSave() {
        val repository = InMemoryGisRepository().also { it.addDataset(dataset()) }
        val saver = gisFeatureSelectionSaver(repository)
        assertNull(saver.restore(listOf("only-one-field")))
    }
}
