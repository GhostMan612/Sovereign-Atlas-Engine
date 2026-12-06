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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Rotation survival (audit C8 / plan P21): the save/restore conversions
 * behind the savers, driven directly. That is exactly the path the
 * SavedStateRegistry takes across a rotation, minus the framework's
 * `Saver` wrapper — which needs a Compose `SaverScope` to invoke and is
 * therefore not callable from a plain unit test. The MapView bundle
 * round-trip and the Compose `rememberSaveable` wiring are verified on
 * device (Moto G).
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
    fun recordRoundTrips() {
        assertEquals(record(), restoreHistoricalRecord(saveHistoricalRecord(record())!!))
    }

    @Test
    fun recordNullStaysNull() {
        assertNull(saveHistoricalRecord(null))
    }

    @Test
    fun recordRejectsMalformedSave() {
        assertNull(restoreHistoricalRecord(listOf("only", "two")))
    }

    @Test
    fun dossierRoundTrips() {
        val index = HistoricalKnowledgeIndex().also { it.insert(dossier()) }
        val saved = saveHistoricalDossierId(dossier())
        assertEquals(dossier(), restoreHistoricalDossier(index, saved!!))
    }

    @Test
    fun dossierNullStaysNull() {
        assertNull(saveHistoricalDossierId(null))
    }

    @Test
    fun dossierUnknownIdRestoresNull() {
        assertNull(restoreHistoricalDossier(HistoricalKnowledgeIndex(), "dossier-1"))
    }

    @Test
    fun gisSelectionRoundTrips() {
        val repository = InMemoryGisRepository().also { it.addDataset(dataset()) }
        val saved = saveGisFeatureSelection(feature() to "Survey pins")
        assertEquals(
            feature() to "Survey pins",
            restoreGisFeatureSelection(repository, saved!!),
        )
    }

    @Test
    fun gisSelectionNullStaysNull() {
        assertNull(saveGisFeatureSelection(null))
    }

    @Test
    fun gisSelectionUnknownDatasetRestoresNull() {
        assertNull(
            restoreGisFeatureSelection(
                InMemoryGisRepository(),
                listOf("feat-1", "Survey pins"),
            ),
        )
    }

    @Test
    fun gisSelectionUnknownFeatureRestoresNull() {
        val repository = InMemoryGisRepository().also { it.addDataset(dataset()) }
        assertNull(
            restoreGisFeatureSelection(repository, listOf("feat-999", "Survey pins")),
        )
    }

    @Test
    fun gisSelectionRejectsMalformedSave() {
        val repository = InMemoryGisRepository().also { it.addDataset(dataset()) }
        assertNull(restoreGisFeatureSelection(repository, listOf("only-one-field")))
    }
}
