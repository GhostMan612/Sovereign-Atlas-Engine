// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.map

import androidx.compose.runtime.saveable.Saver
import com.sovereignatlas.atlas.core.HistoricalRecord
import com.sovereignatlas.atlas.core.knowledge.HistoricalDossier
import com.sovereignatlas.atlas.core.knowledge.HistoricalKnowledgeIndex
import com.sovereignatlas.atlas.geo.gis.GisFeature
import com.sovereignatlas.atlas.geo.gis.GisRepository
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Rotation survival (audit C8 / plan P21).
 *
 * The MapView itself round-trips the camera through its own saved state (see
 * [MAP_VIEW_SAVED_STATE_KEY] in `AtlasMapScreen`); the Compose-level
 * selection state below is what the MapView cannot carry, so each selection
 * is saved by a stable id and re-resolved against the application-scoped
 * repositories, which outlive the activity. Nothing here holds a MapLibre,
 * Android, or Compose-runtime type beyond the `Saver` contract itself.
 *
 * Each conversion is a plain function under its saver so the round-trip is
 * unit-testable on the JVM without touching the `Saver` API (see
 * `AtlasMapSavedStateTest`): the savers are thin adapters over them.
 *
 * The one selection that does not fit a saver is the catalogue asset
 * (`HistoricalAsset`): its repository lookup is a suspend filesystem scan
 * with no synchronous path. That id is mirrored in a `rememberSaveable`
 * holder in `AtlasMapScreen` and re-resolved in a `LaunchedEffect` instead.
 */

/** SavedStateRegistry key for the MapView's own `onSaveInstanceState` bundle. */
internal const val MAP_VIEW_SAVED_STATE_KEY = "atlas-map-view"

/**
 * Saves a tapped historical record as its five plain-text fields; restores
 * the record verbatim. A malformed save (wrong field count) restores to no
 * selection rather than a corrupt sheet.
 */
internal fun saveHistoricalRecord(record: HistoricalRecord?): List<String>? =
    record?.let { listOf(it.id, it.title, it.description, it.date, it.sourceLayer) }

internal fun restoreHistoricalRecord(saved: List<String>): HistoricalRecord? =
    saved.takeIf { it.size == 5 }?.let {
        HistoricalRecord(
            id = it[0],
            title = it[1],
            description = it[2],
            date = it[3],
            sourceLayer = it[4],
        )
    }

internal val HistoricalRecordFlowSaver: Saver<MutableStateFlow<HistoricalRecord?>, List<String>> =
    Saver(
        save = { flow -> saveHistoricalRecord(flow.value) },
        restore = { saved -> MutableStateFlow(restoreHistoricalRecord(saved)) },
    )

/**
 * Saves a selected dossier as its id; restores by lookup in the
 * application-scoped knowledge index. An id that no longer resolves (index
 * rebuilt without it) restores to no selection.
 */
internal fun saveHistoricalDossierId(dossier: HistoricalDossier?): String? = dossier?.id

internal fun restoreHistoricalDossier(
    index: HistoricalKnowledgeIndex,
    id: String,
): HistoricalDossier? = index.get(id)

internal fun historicalDossierFlowSaver(
    index: HistoricalKnowledgeIndex,
): Saver<MutableStateFlow<HistoricalDossier?>, String> =
    Saver(
        save = { flow -> saveHistoricalDossierId(flow.value) },
        restore = { id -> MutableStateFlow(restoreHistoricalDossier(index, id)) },
    )

/**
 * Saves a selected GIS feature as its feature id plus the dataset's display
 * name — the same pair the sheet renders — and restores by resolving the
 * dataset by name, then the feature by id, in the application-scoped GIS
 * repository. A name or id that no longer resolves restores to no selection.
 */
internal fun saveGisFeatureSelection(selection: Pair<GisFeature, String>?): List<String>? =
    selection?.let { (feature, datasetName) -> listOf(feature.id, datasetName) }

internal fun restoreGisFeatureSelection(
    repository: GisRepository,
    saved: List<String>,
): Pair<GisFeature, String>? =
    saved.takeIf { it.size == 2 }?.let { (featureId, datasetName) ->
        repository.datasets.value
            .firstOrNull { it.name == datasetName }
            ?.let { dataset ->
                repository.getFeature(dataset.id, featureId)?.let { it to datasetName }
            }
    }

internal fun gisFeatureSelectionSaver(
    repository: GisRepository,
): Saver<Pair<GisFeature, String>?, List<String>> =
    Saver(
        save = { selection -> saveGisFeatureSelection(selection) },
        restore = { saved -> restoreGisFeatureSelection(repository, saved) },
    )
