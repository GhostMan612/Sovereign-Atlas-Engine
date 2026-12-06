// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.map

import android.content.Context
import android.graphics.Color
import android.util.Log
import com.sovereignatlas.atlas.AtlasServices
import com.sovereignatlas.atlas.geo.gis.GisDataset
import com.sovereignatlas.atlas.geo.render.RenderGeometry
import com.sovereignatlas.atlas.geo.AtlasAngles
import com.sovereignatlas.atlas.camera.AtlasCameraState
import com.sovereignatlas.atlas.core.SanbornBlueprint
import com.sovereignatlas.atlas.layers.compositor.LayerCompositor
import com.sovereignatlas.atlas.offline.OfflineBuiltinProviders
import com.sovereignatlas.atlas.offline.mbtiles.mbtilesLayerId
import com.sovereignatlas.atlas.offline.mbtiles.mbtilesSafeId
import com.sovereignatlas.atlas.offline.mbtiles.mbtilesSourceId
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterDemSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.android.style.sources.VectorSource

const val BASE_SOURCE_ID = "atlas-base"
const val BASE_LAYER_ID = "atlas-base-layer"
const val DEM_SOURCE_ID = "atlas-dem"

/** TileSet maxZoom for a pack layer with no journal record (see `ensureMbtilesPackLayer`). */
const val FALLBACK_RASTER_PACK_MAX_ZOOM = 16

const val RING_STEP_INDEX = 3
const val MAX_GRATICULE_LINES = 240

const val OVERVIEW_LAT = 0.0
const val OVERVIEW_LNG = 0.0
const val OVERVIEW_ZOOM = 2.0

const val BLANK_STYLE = """
{
  "version": 8,
  "sources": {},
  "layers": [
    {
      "id": "background",
      "type": "background",
      "paint": { "background-color": "#111111" }
    }
  ]
}
"""

/**
 * Blank style used when a DEM directory exists and no offline map is active.
 *
 * P2 (audit C1): the `terrain` entry names the `atlas-dem` source, so the
 * source must be declared inline here. It used to be `"sources": {}` with
 * the source added later by [ensureDemSource] inside `onStyleLoaded` — which
 * never runs if the style fails to load, leaving a dangling terrain
 * reference and, with no failure listener, a hung splash. The tile URL is
 * the loopback DEM URL from the local tile server and is only known at
 * runtime, so the template carries a `___DEM_TILE_URL___` placeholder (same
 * shape as `___FILE_URI___` in [buildMbtilesStyleJson]) and must be rendered
 * through [blankStyleTerrainJson], never passed to `setStyle` raw.
 */
const val BLANK_STYLE_TERRAIN = """
{
  "version": 8,
  "sources": {
    "atlas-dem": {
      "type": "raster-dem",
      "encoding": "mapbox",
      "tiles": ["___DEM_TILE_URL___"],
      "tileSize": 256
    }
  },
  "terrain": { "source": "atlas-dem", "exaggeration": 1.0 },
  "layers": [
    {
      "id": "background",
      "type": "background",
      "paint": { "background-color": "#111111" }
    }
  ]
}
"""

/** Renders [BLANK_STYLE_TERRAIN] with the live DEM tile URL. */
fun blankStyleTerrainJson(demTileUrl: String): String =
    BLANK_STYLE_TERRAIN.replace("___DEM_TILE_URL___", demTileUrl)

/**
 * Builds the MBTiles offline style JSON from the bundled template.
 *
 * Single-DEM-owner rule (audit C3 / P18): this function performs NO DEM
 * installation. It only substitutes the pack file URI and generates the
 * vector layers from the pack's `vector_layers` metadata (audit B5/C10,
 * P6). Terrain and hillshade are owned exclusively by the runtime path —
 * [ensureDemSource] + [syncTerrainHillshade], invoked from `onStyleLoaded`
 * — so a style built here never carries a second `raster-dem` source or
 * hillshade layer. The `demTileUrl` parameter the old three-argument
 * overload accepted was removed with the string surgery that consumed it;
 * callers pass nothing.
 */
fun buildMbtilesStyleJson(
    context: Context,
    absolutePath: String,
    vectorLayerIds: List<String> = emptyList(),
): String {
    val template = context.assets.open("offline_style.json").bufferedReader().use { it.readText() }
    return buildMbtilesStyleJsonFromTemplate(template, absolutePath, vectorLayerIds)
}

/**
 * Pure half of [buildMbtilesStyleJson]: substitutes the pack file URI into
 * the template, generates the vector layers, and nothing else. Kept
 * separate so the no-DEM-surgery contract is unit-testable on the JVM
 * without an Android [Context].
 */
fun buildMbtilesStyleJsonFromTemplate(
    template: String,
    absolutePath: String,
    vectorLayerIds: List<String> = emptyList(),
): String {
    var json = template.replace("___FILE_URI___", "mbtiles://file://$absolutePath")
    json = json.replace("___VECTOR_LAYERS___", buildVectorLayersJson(vectorLayerIds))
    return json
}

/**
 * Generates the style's vector layers from a pack's `vector_layers`
 * metadata (audit B5/C10).
 *
 * The template used to hardcode `water` / `roads` source-layers, so any
 * pack whose layers were not literally named that way rendered an empty
 * dark background with no error. The layers are now generated here, one
 * fill + line layer per declared id, with the same paint and the same
 * `historical-fill-` / `historical-line-` layer ids that
 * `ensureVectorBaseTemplate` used to install at runtime — the tap
 * interrogation in `AtlasMap` queries those ids. `atlas-offline` is the
 * pack's only vector source; the second `atlas-base` source that used to
 * fetch the same file over loopback HTTP is gone.
 *
 * Returns "" when the pack declares no layers, which leaves the template
 * with just its background layer (valid JSON, no dangling comma).
 */
fun buildVectorLayersJson(vectorLayerIds: List<String>): String {
    if (vectorLayerIds.isEmpty()) return ""
    return vectorLayerIds.joinToString(separator = ",\n    ", prefix = ",\n    ") { layerId ->
        val escaped = escapeJsonString(layerId)
        "{\n" +
            "      \"id\": \"${AtlasLayerIds.HISTORICAL_FILL_PREFIX}$escaped\",\n" +
            "      \"type\": \"fill\",\n" +
            "      \"source\": \"atlas-offline\",\n" +
            "      \"source-layer\": \"$escaped\",\n" +
            "      \"paint\": { \"fill-color\": \"#4A90E2\", \"fill-opacity\": 0.4 }\n" +
            "    },\n" +
            "    {\n" +
            "      \"id\": \"${AtlasLayerIds.HISTORICAL_LINE_PREFIX}$escaped\",\n" +
            "      \"type\": \"line\",\n" +
            "      \"source\": \"atlas-offline\",\n" +
            "      \"source-layer\": \"$escaped\",\n" +
            "      \"paint\": { \"line-color\": \"#003366\", \"line-width\": 1.5 }\n" +
            "    }"
    }
}

private fun escapeJsonString(value: String): String {
    val out = StringBuilder(value.length)
    for (ch in value) {
        when (ch) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            '\b' -> out.append("\\b")
            '\u000C' -> out.append("\\f")
            else -> if (ch < ' ') out.append("\\u%04x".format(ch.code)) else out.append(ch)
        }
    }
    return out.toString()
}

fun applyCameraIntent(map: MapLibreMap, intent: AtlasCameraState) {
    map.moveCamera(
        CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(LatLng(intent.center.latitude, intent.center.longitude))
                .zoom(intent.zoom)
                .bearing(intent.bearing)
                // P30/C14: pitch was silently dropped — a follow/startup
                // intent never reset tilt, so the map kept whatever tilt the
                // last gesture left behind. AtlasCameraState validates pitch
                // to [0, 85], which is the range CameraPosition accepts.
                .tilt(intent.pitch)
                .build(),
        ),
    )
}

fun rotateMap(map: MapLibreMap, bearing: Double) {
    map.moveCamera(
        CameraUpdateFactory.bearingTo(AtlasAngles.normalizeBearingDeg(bearing)),
    )
}

fun syncBlendedProviderLayers(
    style: Style,
    compositor: LayerCompositor,
    cartoKey: String? = null,
) {
    for (layerState in compositor.getAllLayers().sortedBy { it.zIndex }) {
        val compId = layerState.descriptor.id
        if (!compId.startsWith("blend-")) continue
        val providerId = compId.removePrefix("blend-")
        val descriptor = OfflineBuiltinProviders.lookup(providerId) ?: continue
        var template = descriptor.urlTemplate ?: continue
        for ((param, value) in descriptor.params) {
            template = template.replace("{$param}", value)
        }
        template = template.replace("{key}", cartoKey ?: "")

        val sourceId = AtlasLayerIds.BLEND_SOURCE_PREFIX + providerId
        val layerId = AtlasLayerIds.BLEND_LAYER_PREFIX + providerId

        if (layerState.isVisible) {
            if (style.getSource(sourceId) == null) {
                val tileSet = TileSet("2.2.0", template)
                tileSet.minZoom = descriptor.minZoom.toFloat()
                tileSet.maxZoom = descriptor.maxZoom.toFloat()
                style.addSource(RasterSource(sourceId, tileSet, 256))
            }
            if (style.getLayer(layerId) == null) {
                val rasterLayer = RasterLayer(layerId, sourceId).withProperties(
                    PropertyFactory.rasterOpacity(layerState.opacity.coerceIn(0.0f, 1.0f)),
                    PropertyFactory.visibility(Property.VISIBLE),
                )
                rasterLayer.minZoom = descriptor.minZoom.toFloat()
                if (style.getLayer(AtlasLayerIds.WAYPOINTS_LAYER) != null) {
                    style.addLayerBelow(rasterLayer, AtlasLayerIds.WAYPOINTS_LAYER)
                } else {
                    style.addLayer(rasterLayer)
                }
            } else {
                setAtlasLayerVisible(style, layerId, true)
                setAtlasLayerOpacity(style, layerId, layerState.opacity)
            }
        } else {
            if (style.getLayer(layerId) != null) {
                setAtlasLayerVisible(style, layerId, false)
            }
        }
    }
}

fun combineAttribution(baseAttribution: String, compositorRollup: String): String {
    val parts = buildList {
        if (baseAttribution.isNotBlank()) add(baseAttribution)
        if (compositorRollup.isNotBlank()) {
            addAll(compositorRollup.split(" | ").map { it.trim() }.filter { it.isNotBlank() })
        }
    }.distinct()
    return parts.joinToString(" | ")
}

fun applyOverlayVisibility(
    style: Style,
    compositor: LayerCompositor? = null,
    showGraticule: Boolean,
    showMgrsGrid: Boolean,
    showRings: Boolean,
    showWaypoints: Boolean,
    showTrack: Boolean,
    showMeasure: Boolean,
    cartoKey: String? = null,
) {
    compositor?.setVisibility("graticule", showGraticule)
    compositor?.setVisibility("mgrs", showMgrsGrid)
    compositor?.setVisibility("rings", showRings)
    compositor?.setVisibility("waypoints", showWaypoints)
    compositor?.setVisibility("track", showTrack)
    compositor?.setVisibility("measure", showMeasure)

    compositor?.setVisibility(AtlasLayerIds.GRATICULE_LAYER, showGraticule)
    compositor?.setVisibility(AtlasLayerIds.MGRS_LINE_LAYER, showMgrsGrid)
    compositor?.setVisibility(AtlasLayerIds.MGRS_LABEL_LAYER, showMgrsGrid)
    compositor?.setVisibility(AtlasLayerIds.RINGS_LAYER, showRings)
    compositor?.setVisibility(AtlasLayerIds.WAYPOINTS_LAYER, showWaypoints)
    compositor?.setVisibility(AtlasLayerIds.TRACK_LAYER, showTrack)
    compositor?.setVisibility(AtlasLayerIds.MEASURE_LAYER, showMeasure)
    compositor?.setVisibility(AtlasLayerIds.MEASURE_DOTS_LAYER, showMeasure)

    setAtlasLayerVisible(style, AtlasLayerIds.GRATICULE_LAYER, showGraticule)
    setAtlasLayerVisible(style, AtlasLayerIds.MGRS_LINE_LAYER, showMgrsGrid)
    setAtlasLayerVisible(style, AtlasLayerIds.MGRS_LABEL_LAYER, showMgrsGrid)
    setAtlasLayerVisible(style, AtlasLayerIds.RINGS_LAYER, showRings)
    setAtlasLayerVisible(style, AtlasLayerIds.WAYPOINTS_LAYER, showWaypoints)
    setAtlasLayerVisible(style, AtlasLayerIds.TRACK_LAYER, showTrack)
    setAtlasLayerVisible(style, AtlasLayerIds.MEASURE_LAYER, showMeasure)
    setAtlasLayerVisible(style, AtlasLayerIds.MEASURE_DOTS_LAYER, showMeasure)

    if (compositor != null) {
        compositor.getLayer("graticule")?.let {
            setAtlasLayerOpacity(style, AtlasLayerIds.GRATICULE_LAYER, it.opacity)
        }
        compositor.getLayer("mgrs")?.let {
            setAtlasLayerOpacity(style, AtlasLayerIds.MGRS_LINE_LAYER, it.opacity)
            setAtlasLayerOpacity(style, AtlasLayerIds.MGRS_LABEL_LAYER, it.opacity)
        }
        compositor.getLayer("rings")?.let {
            setAtlasLayerOpacity(style, AtlasLayerIds.RINGS_LAYER, it.opacity)
        }
        compositor.getLayer("waypoints")?.let {
            setAtlasLayerOpacity(style, AtlasLayerIds.WAYPOINTS_LAYER, it.opacity)
        }
        compositor.getLayer("track")?.let {
            setAtlasLayerOpacity(style, AtlasLayerIds.TRACK_LAYER, it.opacity)
        }
        compositor.getLayer("measure")?.let {
            setAtlasLayerOpacity(style, AtlasLayerIds.MEASURE_LAYER, it.opacity)
            setAtlasLayerOpacity(style, AtlasLayerIds.MEASURE_DOTS_LAYER, it.opacity)
        }
        compositor.getLayer("historical-dossiers")?.let {
            setAtlasLayerVisible(style, AtlasLayerIds.HISTORICAL_DOSSIERS_LAYER, it.isVisible)
            setAtlasLayerOpacity(style, AtlasLayerIds.HISTORICAL_DOSSIERS_LAYER, it.opacity)
        }
        compositor.getLayer("historical-patents")?.let {
            setAtlasLayerVisible(style, AtlasLayerIds.HISTORICAL_PATENTS_FILL, it.isVisible)
            setAtlasLayerVisible(style, AtlasLayerIds.HISTORICAL_PATENTS_BORDER, it.isVisible)
            setAtlasLayerOpacity(style, AtlasLayerIds.HISTORICAL_PATENTS_FILL, it.opacity * 0.45f)
            setAtlasLayerOpacity(style, AtlasLayerIds.HISTORICAL_PATENTS_BORDER, it.opacity)
        }
        compositor.getLayer("historical-blueprints")?.let { blueprintState ->
            for (layer in style.layers) {
                if (layer.id.startsWith(AtlasLayerIds.HISTORICAL_RASTER_LAYER_PREFIX)) {
                    setAtlasLayerVisible(style, layer.id, blueprintState.isVisible)
                    setAtlasLayerOpacity(style, layer.id, blueprintState.opacity)
                }
            }
        }
        compositor.getLayer("cot-markers")?.let {
            setAtlasLayerVisible(style, AtlasLayerIds.MARKER_LAYER, it.isVisible)
            setAtlasLayerOpacity(style, AtlasLayerIds.MARKER_LAYER, it.opacity)
        }
        compositor.getLayer("pli-mesh")?.let {
            setAtlasLayerVisible(style, AtlasLayerIds.PLI_LAYER, it.isVisible)
            setAtlasLayerVisible(style, AtlasLayerIds.MESH_TRACK_LAYER, it.isVisible)
            setAtlasLayerOpacity(style, AtlasLayerIds.PLI_LAYER, it.opacity)
            setAtlasLayerOpacity(style, AtlasLayerIds.MESH_TRACK_LAYER, it.opacity)
        }
        compositor.getLayer("ops-graphics")?.let {
            setAtlasLayerVisible(style, AtlasLayerIds.OPS_ZONE_LAYER, it.isVisible)
            setAtlasLayerVisible(style, AtlasLayerIds.OPS_LINE_LAYER, it.isVisible)
            setAtlasLayerOpacity(style, AtlasLayerIds.OPS_LINE_LAYER, it.opacity)
        }
        compositor.getLayer("fence")?.let {
            setAtlasLayerVisible(style, AtlasLayerIds.FENCE_LAYER, it.isVisible)
            setAtlasLayerOpacity(style, AtlasLayerIds.FENCE_LAYER, it.opacity)
        }
        compositor.getLayer("route")?.let {
            setAtlasLayerVisible(style, AtlasLayerIds.ROUTE_LAYER, it.isVisible)
            setAtlasLayerOpacity(style, AtlasLayerIds.ROUTE_LAYER, it.opacity)
        }
        syncBlendedProviderLayers(style, compositor, cartoKey)
    }
}

fun ensureBaseLayer(style: Style, providerId: String, key: String? = null) {
    val descriptor = OfflineBuiltinProviders.lookup(providerId) ?: return
    var template = descriptor.urlTemplate ?: return
    for ((param, value) in descriptor.params) {
        template = template.replace("{$param}", value)
    }
    template = template.replace("{key}", key ?: "")
    ensureBaseTemplate(style, template, descriptor.minZoom, descriptor.maxZoom)
}

fun ensureBaseTemplate(style: Style, template: String, minZoom: Int, maxZoom: Int) {
    removeBaseLayer(style)
    val tileSet = TileSet("2.2.0", template)
    tileSet.minZoom = minZoom.toFloat()
    tileSet.maxZoom = maxZoom.toFloat()
    style.addSource(RasterSource(BASE_SOURCE_ID, tileSet, 256))
    val layer = RasterLayer(BASE_LAYER_ID, BASE_SOURCE_ID)
    layer.minZoom = minZoom.toFloat()
    if (style.getLayer(AtlasLayerIds.WAYPOINTS_LAYER) != null) {
        style.addLayerBelow(layer, AtlasLayerIds.WAYPOINTS_LAYER)
    } else {
        style.addLayer(layer)
    }
}

/**
 * Removes the base layer and its source — and nothing else.
 *
 * C4 (P19): this used to also sweep every layer whose id starts with
 * `historical-fill-` / `historical-line-`, which are the vector-pack base
 * layers generated into the style JSON by [buildMbtilesStyleJson] and bound
 * to the `atlas-offline` source. Any live base swap ([applyBaseSource])
 * therefore silently deleted an active vector MBTiles base. The removal is
 * now scoped to layers that actually belong to the base source
 * ([isBaseOwnedLayer]): the raster base layer plus any layer reading from
 * `atlas-base`. A layer that merely shares the prefix but reads from another
 * source — the vector pack's fill/line layers read from `atlas-offline` —
 * is left alone, so no re-install is needed after a swap. Layers are removed
 * before the source so the source is never torn down while still referenced.
 */
fun removeBaseLayer(style: Style) {
    val ownedIds = style.layers
        .filter { isBaseOwnedLayer(it.id, layerSourceId(it)) }
        .map { it.id }
    for (id in ownedIds) {
        style.removeLayer(id)
    }
    if (style.getSource(BASE_SOURCE_ID) != null) {
        style.removeSource(BASE_SOURCE_ID)
    }
}

/**
 * Whether a layer belongs to the base and must go when the base is swapped:
 * the raster base layer itself, or any layer reading from the base source.
 * The id alone never decides — a `historical-fill-` / `historical-line-`
 * layer bound to another source is not base-owned.
 */
internal fun isBaseOwnedLayer(layerId: String, sourceId: String?): Boolean {
    return layerId == BASE_LAYER_ID || sourceId == BASE_SOURCE_ID
}

/**
 * The source a layer reads from, or null when the layer has none / its type
 * never binds to the base source. Only [FillLayer], [LineLayer] and
 * [RasterLayer] expose a source id; the base [Layer] class exposes no
 * `sourceId`, so the concrete types are matched explicitly. (The vector
 * pack's fill/line layers read from `atlas-offline`, not the base source,
 * so they are never base-owned — that is the point of the scoping.)
 */
private fun layerSourceId(layer: Layer): String? {
    return when (layer) {
        is FillLayer -> layer.sourceId
        is LineLayer -> layer.sourceId
        is RasterLayer -> layer.sourceId
        else -> null
    }
}

fun syncHistoricalBlueprintLayers(
    style: Style,
    inView: List<SanbornBlueprint>,
) {
    val visible = inView.associateBy { blueprint -> historicalRasterLayerId(blueprint.id) }

    for (blueprint in inView) {
        if (blueprint.filePath.isEmpty()) continue
        val layerId = historicalRasterLayerId(blueprint.id)
        if (style.getLayer(layerId) != null) continue
        val tileSet = TileSet("2.2.0", "mbtiles://file://${blueprint.filePath}")
        blueprint.maxZoom?.let { tileSet.maxZoom = it }
        blueprint.minZoom?.let { tileSet.minZoom = it }
        style.addSource(RasterSource(historicalRasterSourceId(blueprint.id), tileSet))
        // C11: a blueprint raster sits below the navigational overlays (lowest:
        // WAYPOINTS_LAYER), never on top of them. Plain addLayer only — see
        // insertLayerBelowAnchor for why addLayerBelow is not used.
        insertLayerBelowAnchor(
            style,
            RasterLayer(layerId, historicalRasterSourceId(blueprint.id)),
            AtlasLayerIds.WAYPOINTS_LAYER,
        )
    }

    for (layer in style.layers) {
        val id = layer.id
        if (!id.startsWith(AtlasLayerIds.HISTORICAL_RASTER_LAYER_PREFIX)) continue
        val shouldShow = visible.containsKey(id)
        val current = layer.visibility?.value
        val target = if (shouldShow) Property.VISIBLE else Property.NONE
        if (current == target) continue
        layer.setProperties(PropertyFactory.visibility(target))
    }
}

/**
 * Inserts [layer] immediately below [anchorId] using only plain [Style.addLayer].
 *
 * C11 needs a layer below the lowest navigational overlay (WAYPOINTS_LAYER).
 * C5 rules out the direct call: `addLayerBelow` has produced layers that exist
 * in `style.layers` but never paint, while plain `addLayer` is the form
 * verified to paint on device. Plain `addLayer` only appends, so the insert
 * re-stacks: the layers at and above the anchor are removed and re-added in
 * their original order around the new layer. Layer objects keep their paint
 * and layout properties across remove/add; sources and images are untouched.
 * Falls back to a plain top-of-stack add when the anchor is absent (overlays
 * not installed yet — they install above the new layer afterwards).
 *
 * Device check still owed: confirm the re-added overlays paint and the new
 * layer sits below them. Needs a live Style, so it is not JVM-testable.
 */
private fun insertLayerBelowAnchor(style: Style, layer: Layer, anchorId: String) {
    val layers = style.layers
    val anchorIndex = layers.indexOfFirst { it.id == anchorId }
    if (anchorIndex < 0) {
        style.addLayer(layer)
        return
    }
    val above = layers.subList(anchorIndex, layers.size).toList()
    for (existing in above) {
        style.removeLayer(existing.id)
    }
    style.addLayer(layer)
    for (existing in above) {
        style.addLayer(existing)
    }
}

fun historicalRasterSourceId(assetId: String): String =
    AtlasLayerIds.HISTORICAL_RASTER_SOURCE_PREFIX + mbtilesSafeId(assetId)

fun historicalRasterLayerId(assetId: String): String =
    AtlasLayerIds.HISTORICAL_RASTER_LAYER_PREFIX + mbtilesSafeId(assetId)

fun ensureMbtilesPackLayer(style: Style, services: AtlasServices, packId: String) {
    val sourceId = mbtilesSourceId(packId)
    if (style.getSource(sourceId) != null) return
    val url = services.tiles.tileUrl(packId) ?: return
    val tileSet = TileSet("2.2.0", url)
    // The downloaded-pack journal carries the real built range; a pack with
    // no journal record gets a raster cap of 16 rather than an open ceiling,
    // so it is never asked for literal z24 tiles — MapLibre overzooms instead.
    val record = services.offline.lookup(packId)
    tileSet.minZoom = (record?.zMin ?: 0).toFloat()
    tileSet.maxZoom = (record?.zMax ?: FALLBACK_RASTER_PACK_MAX_ZOOM).toFloat()
    if (url.endsWith(".pbf")) {
        // A pbf pack cannot render through a raster source: its tiles are
        // protobuf, so it mounts as a VectorSource with one fill/line layer
        // per declared source layer (B8), with the same paint
        // buildVectorLayersJson uses for the active-map path. The URL
        // already carries the `.pbf` extension — tileUrl decides it from
        // the pack's `format` metadata — so this branch keys off the URL
        // rather than repeating the lookup.
        style.addSource(VectorSource(sourceId, tileSet))
        val vectorLayerIds = services.tiles.vectorLayerIds(packId)
        if (vectorLayerIds.isEmpty()) {
            Log.w(
                "MapStyleSync",
                "Vector pack $packId declares no vector_layers; its source has " +
                    "no layers and renders nothing.",
            )
        }
        for (internalLayerId in vectorLayerIds) {
            val fillLayerId = mbtilesLayerId(packId) + "-" + internalLayerId + "-fill"
            if (style.getLayer(fillLayerId) == null) {
                val fillLayer = FillLayer(fillLayerId, sourceId)
                    .withSourceLayer(internalLayerId)
                    .withProperties(
                        PropertyFactory.fillColor("#4A90E2"),
                        PropertyFactory.fillOpacity(0.4f),
                    )
                addPackLayer(style, fillLayer)
            }
            val lineLayerId = mbtilesLayerId(packId) + "-" + internalLayerId + "-line"
            if (style.getLayer(lineLayerId) == null) {
                val lineLayer = LineLayer(lineLayerId, sourceId)
                    .withSourceLayer(internalLayerId)
                    .withProperties(
                        PropertyFactory.lineColor("#003366"),
                        PropertyFactory.lineWidth(1.5f),
                    )
                addPackLayer(style, lineLayer)
            }
        }
        return
    }
    style.addSource(RasterSource(sourceId, tileSet))
    val layer = RasterLayer(mbtilesLayerId(packId), sourceId)
    layer.minZoom = (record?.zMin ?: 0).toFloat()
    addPackLayer(style, layer)
}

/**
 * Installs a pack layer below the waypoints when they exist, else on top —
 * the one anchor rule for both the raster pack path and the vector pack
 * path, so the two sit at the same Z.
 */
private fun addPackLayer(style: Style, layer: Layer) {
    if (style.getLayer(AtlasLayerIds.WAYPOINTS_LAYER) != null) {
        style.addLayerBelow(layer, AtlasLayerIds.WAYPOINTS_LAYER)
    } else {
        style.addLayer(layer)
    }
}

fun removeMbtilesPackLayer(style: Style, packId: String) {
    val layerId = mbtilesLayerId(packId)
    // A vector pack mounts one fill + line layer per declared source layer,
    // all sharing this pack's layer id as their prefix (B8); remove them
    // with the raster layer. The `-fill` / `-line` suffix guard keeps a
    // sibling pack whose id merely extends this one (e.g. `foo-bar` vs
    // `foo`) from losing its own layer.
    for (layer in style.layers.toList()) {
        val id = layer.id
        if (id == layerId ||
            (id.startsWith("$layerId-") && (id.endsWith("-fill") || id.endsWith("-line")))
        ) {
            style.removeLayer(id)
        }
    }
    val sourceId = mbtilesSourceId(packId)
    if (style.getSource(sourceId) != null) {
        style.removeSource(sourceId)
    }
}

fun mountedMbtilesSafeIds(style: Style): Set<String> {
    // Derived from sources, not layers: a vector pack mounts one source with
    // several layers, so a layer-derived id would carry a layer suffix and
    // never match the pack's safe id (B8). One source per pack, so the
    // source-derived set is exact.
    return style.sources
        .map { it.id }
        .filter { it.startsWith(AtlasLayerIds.MBTILES_SOURCE_ID_PREFIX) }
        .map { it.removePrefix(AtlasLayerIds.MBTILES_SOURCE_ID_PREFIX) }
        .toSet()
}

fun syncMbtilesPackLayers(style: Style, services: AtlasServices, activePacks: Set<String>) {
    val wanted = activePacks.map { mbtilesSafeId(it) }.toSet()
    for (safeId in mountedMbtilesSafeIds(style) - wanted) {
        removeMbtilesPackLayer(style, safeId)
    }
    for (packId in activePacks) {
        ensureMbtilesPackLayer(style, services, packId)
    }
}

fun ensureDemSource(style: Style, demUrl: String) {
    // P2 (C1): add-if-absent only. The blank terrain style now declares
    // atlas-dem inline, so tearing it down here and re-adding it would
    // remove a source the style's terrain entry still references — a
    // removal the engine may refuse — for no gain: the loopback DEM URL is
    // stable within a session, so an existing source already points at the
    // right tiles. A genuinely different URL needs an explicit
    // removeDemSource + ensureDemSource pair, not a silent re-add.
    if (style.getSource(DEM_SOURCE_ID) != null) return
    val tileSet = TileSet("2.2.0", demUrl)
    tileSet.minZoom = 0f
    tileSet.maxZoom = 15f
    tileSet.encoding = "mapbox"
    style.addSource(RasterDemSource(DEM_SOURCE_ID, tileSet, 256))
}

fun removeDemSource(style: Style) {
    if (style.getSource(DEM_SOURCE_ID) != null) {
        style.removeSource(DEM_SOURCE_ID)
    }
}

fun syncTerrainHillshade(
    style: Style,
    demUrl: String,
    exaggeration: Float = 0.8f,
) {
    if (style.getSource(DEM_SOURCE_ID) == null) {
        ensureDemSource(style, demUrl)
    }
    if (style.getLayer(AtlasLayerIds.TERRAIN_HILLSHADE_LAYER) == null) {
        val hillshadeLayer = org.maplibre.android.style.layers.HillshadeLayer(
            AtlasLayerIds.TERRAIN_HILLSHADE_LAYER,
            DEM_SOURCE_ID,
        ).withProperties(
            PropertyFactory.hillshadeExaggeration(exaggeration),
            PropertyFactory.hillshadeShadowColor(Expression.color(Color.parseColor("#10151C"))),
            PropertyFactory.hillshadeHighlightColor(Expression.color(Color.parseColor("#FFFFFF"))),
            PropertyFactory.hillshadeAccentColor(Expression.color(Color.parseColor("#39C5F3"))),
        )
        if (style.getLayer(AtlasLayerIds.WAYPOINTS_LAYER) != null) {
            style.addLayerBelow(hillshadeLayer, AtlasLayerIds.WAYPOINTS_LAYER)
        } else {
            style.addLayer(hillshadeLayer)
        }
    }
}

fun applyBaseSource(
    style: Style,
    services: AtlasServices,
    providerId: String,
    packId: String?,
    key: String? = null,
): String {
    if (packId != null) {
        val pack = services.offline.lookup(packId)
        val url = services.tiles.tileUrl(packId)
        if (pack != null && url != null) {
            ensureBaseTemplate(style, url, pack.zMin, pack.zMax)
            return "${pack.providerTitle} (offline)"
        }
    }
    ensureBaseLayer(style, providerId, key)
    return OfflineBuiltinProviders.lookup(providerId)?.attribution ?: ""
}

fun isCartoProvider(providerId: String): Boolean {
    return providerId == "carto-positron" || providerId == "carto-dark-matter"
}

/**
 * Fill opacity derived from the alpha channel of an 8-digit `#AARRGGBB` hex
 * (A19). The default style (`"#2039C5F3"`) and the palette (`"#33"` + 6-digit
 * hex) both carry their opacity in the hex, never as a property — so a future
 * 6-digit fill hex would silently become fully opaque. A 6-digit hex, or
 * anything unparseable, derives to fully opaque, which is the current visual
 * behaviour for those inputs.
 */
fun gisFillOpacity(fillColorHex: String): Float {
    val hex = fillColorHex.removePrefix("#")
    if (hex.length != 8) return 1.0f
    val alpha = hex.substring(0, 2).toIntOrNull(16) ?: return 1.0f
    return (alpha / 255f).coerceIn(0.0f, 1.0f)
}

/**
 * The 6-digit RGB half of a fill hex (A19). An 8-digit `#AARRGGBB` hex loses
 * its alpha so [gisFillOpacity] can carry it as an explicit `fillOpacity`
 * property instead — the alpha is then applied exactly once, and the pixels
 * are unchanged. Anything else passes through untouched.
 */
fun gisFillColorRgb(fillColorHex: String): String {
    val hex = fillColorHex.removePrefix("#")
    if (hex.length != 8) return fillColorHex
    if (hex.substring(0, 2).toIntOrNull(16) == null) return fillColorHex
    return "#" + hex.substring(2)
}

/**
 * User-GIS layer ids grouped by type across datasets (A19): every fill, then
 * every line, then every circle. The order this returns is the order
 * [syncUserGisLayers] installs layers in, so a later-imported dataset's fill
 * can never paint above an earlier dataset's circle markers.
 */
fun orderedUserGisLayerIds(datasetIds: List<String>): List<String> {
    val fills = datasetIds.map { "${AtlasLayerIds.USER_GIS_FILL_PREFIX}$it" }
    val lines = datasetIds.map { "${AtlasLayerIds.USER_GIS_LINE_PREFIX}$it" }
    val circles = datasetIds.map { "${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}$it" }
    return fills + lines + circles
}

fun syncUserGisLayers(style: Style, datasets: List<GisDataset>) {
    val activeIds = datasets.map { it.id }.toSet()
    val existingSourceIds = style.sources
        .map { it.id }
        .filter { it.startsWith(AtlasLayerIds.USER_GIS_SOURCE_PREFIX) }
        .map { it.removePrefix(AtlasLayerIds.USER_GIS_SOURCE_PREFIX) }
        .toSet()

    for (oldId in existingSourceIds - activeIds) {
        val fillId = "${AtlasLayerIds.USER_GIS_FILL_PREFIX}$oldId"
        val lineId = "${AtlasLayerIds.USER_GIS_LINE_PREFIX}$oldId"
        val circleId = "${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}$oldId"
        val clusterCircleId = "${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}$oldId-cluster"
        val sourceId = "${AtlasLayerIds.USER_GIS_SOURCE_PREFIX}$oldId"
        if (style.getLayer(fillId) != null) style.removeLayer(fillId)
        if (style.getLayer(lineId) != null) style.removeLayer(lineId)
        if (style.getLayer(circleId) != null) style.removeLayer(circleId)
        if (style.getLayer(clusterCircleId) != null) style.removeLayer(clusterCircleId)
        if (style.getSource(sourceId) != null) style.removeSource(sourceId)
        gisClusterEnabled.remove(oldId)
    }

    for (dataset in datasets) {
        val sourceId = "${AtlasLayerIds.USER_GIS_SOURCE_PREFIX}${dataset.id}"
        val fillId = "${AtlasLayerIds.USER_GIS_FILL_PREFIX}${dataset.id}"
        val lineId = "${AtlasLayerIds.USER_GIS_LINE_PREFIX}${dataset.id}"
        val circleId = "${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}${dataset.id}"
        val clusterCircleId = "${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}${dataset.id}-cluster"

        // P30/C17: clustering is decided when the source is (re)created.
        // GeoJsonOptions are fixed at construction, so when a dataset grows
        // past (or shrinks below) the threshold the source and its layers
        // are dropped and rebuilt with the other shape.
        val wantsCluster = dataset.features.count { it.geometry is RenderGeometry.Point } >=
            GIS_CLUSTER_POINT_THRESHOLD
        if (style.getSource(sourceId) != null && gisClusterEnabled[dataset.id] != wantsCluster) {
            if (style.getLayer(fillId) != null) style.removeLayer(fillId)
            if (style.getLayer(lineId) != null) style.removeLayer(lineId)
            if (style.getLayer(circleId) != null) style.removeLayer(circleId)
            if (style.getLayer(clusterCircleId) != null) style.removeLayer(clusterCircleId)
            style.removeSource(sourceId)
        }

        if (style.getSource(sourceId) == null) {
            val options = if (wantsCluster) {
                GeoJsonOptions()
                    .withCluster(true)
                    .withClusterMaxZoom(GIS_CLUSTER_MAX_ZOOM)
                    .withClusterRadius(GIS_CLUSTER_RADIUS_PX)
            } else {
                null
            }
            style.addSource(
                if (options != null) GeoJsonSource(sourceId, options) else GeoJsonSource(sourceId),
            )
            gisClusterEnabled[dataset.id] = wantsCluster
        }
    }

    // A19: plain addLayer only appends, so the fill/line/circle grouping is
    // fixed by creation order. Whenever any layer is missing (new dataset,
    // fresh style) the whole GIS stack is rebuilt in grouped order; a rebuild
    // only ever runs on a layer-set change, so a style-slider drag — which
    // re-runs this sync on every tick — updates properties in place and never
    // churns the stack.
    val needsRebuild = datasets.any { dataset ->
        style.getLayer("${AtlasLayerIds.USER_GIS_FILL_PREFIX}${dataset.id}") == null ||
            style.getLayer("${AtlasLayerIds.USER_GIS_LINE_PREFIX}${dataset.id}") == null ||
            style.getLayer("${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}${dataset.id}") == null
    }
    if (needsRebuild) {
        for (dataset in datasets) {
            val fillId = "${AtlasLayerIds.USER_GIS_FILL_PREFIX}${dataset.id}"
            val lineId = "${AtlasLayerIds.USER_GIS_LINE_PREFIX}${dataset.id}"
            val circleId = "${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}${dataset.id}"
            val clusterCircleId = "${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}${dataset.id}-cluster"
            if (style.getLayer(fillId) != null) style.removeLayer(fillId)
            if (style.getLayer(lineId) != null) style.removeLayer(lineId)
            if (style.getLayer(circleId) != null) style.removeLayer(circleId)
            if (style.getLayer(clusterCircleId) != null) style.removeLayer(clusterCircleId)
        }
        val layersById = datasets.flatMap { dataset ->
            val sourceId = "${AtlasLayerIds.USER_GIS_SOURCE_PREFIX}${dataset.id}"
            // P30/C17: a clustered source splits points in two — the plain
            // circle keeps only lone points (no point_count); clusters get
            // their own size-stepped circle layer, installed per dataset
            // after the grouped rebuild below.
            val wantsCluster = dataset.features.count { it.geometry is RenderGeometry.Point } >=
                GIS_CLUSTER_POINT_THRESHOLD
            val circleLayer = if (wantsCluster) {
                CircleLayer("${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}${dataset.id}", sourceId)
                    .withFilter(Expression.not(Expression.has("point_count")))
            } else {
                CircleLayer("${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}${dataset.id}", sourceId)
            }
            listOf(
                "${AtlasLayerIds.USER_GIS_FILL_PREFIX}${dataset.id}" to
                    FillLayer("${AtlasLayerIds.USER_GIS_FILL_PREFIX}${dataset.id}", sourceId),
                "${AtlasLayerIds.USER_GIS_LINE_PREFIX}${dataset.id}" to
                    LineLayer("${AtlasLayerIds.USER_GIS_LINE_PREFIX}${dataset.id}", sourceId),
                "${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}${dataset.id}" to circleLayer,
            )
        }.toMap()
        for (layerId in orderedUserGisLayerIds(datasets.map { it.id })) {
            style.addLayer(layersById.getValue(layerId))
        }
    }

    for (dataset in datasets) {
        val fillId = "${AtlasLayerIds.USER_GIS_FILL_PREFIX}${dataset.id}"
        val lineId = "${AtlasLayerIds.USER_GIS_LINE_PREFIX}${dataset.id}"
        val circleId = "${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}${dataset.id}"
        val visibility = if (dataset.isVisible) Property.VISIBLE else Property.NONE

        // A19: fill opacity is an explicit property now, derived from the
        // alpha the old 8-digit hex carried, with the color stripped to RGB
        // so the alpha applies exactly once — same pixels as before.
        style.getLayer(fillId)?.setProperties(
            PropertyFactory.fillColor(Color.parseColor(gisFillColorRgb(dataset.style.fillColorHex))),
            PropertyFactory.fillOpacity(gisFillOpacity(dataset.style.fillColorHex)),
            PropertyFactory.visibility(visibility),
        )
        style.getLayer(lineId)?.setProperties(
            PropertyFactory.lineColor(Color.parseColor(dataset.style.strokeColorHex)),
            PropertyFactory.lineWidth(dataset.style.strokeWidthDp),
            PropertyFactory.visibility(visibility),
        )
        style.getLayer(circleId)?.setProperties(
            PropertyFactory.circleColor(Color.parseColor(dataset.style.pointColorHex)),
            PropertyFactory.circleRadius(dataset.style.pointRadiusDp),
            PropertyFactory.visibility(visibility),
        )
    }

    // P30/C17: cluster layers live outside the grouped rebuild above — a
    // dataset only has one when it crosses the point threshold. The layer
    // is a circle, not a symbol with a count label: count bubbles need
    // glyphs, which are not shipped (B6), so the stepped radius is what
    // marks a cluster as a cluster. Properties are refreshed on every sync
    // like the plain circle's; the layer is appended on top, which is where
    // points belong.
    for (dataset in datasets) {
        val sourceId = "${AtlasLayerIds.USER_GIS_SOURCE_PREFIX}${dataset.id}"
        val clusterCircleId = "${AtlasLayerIds.USER_GIS_CIRCLE_PREFIX}${dataset.id}-cluster"
        val visibility = if (dataset.isVisible) Property.VISIBLE else Property.NONE
        val wantsCluster = dataset.features.count { it.geometry is RenderGeometry.Point } >=
            GIS_CLUSTER_POINT_THRESHOLD
        if (wantsCluster) {
            if (style.getLayer(clusterCircleId) == null) {
                val clusterLayer = CircleLayer(clusterCircleId, sourceId)
                    .withFilter(Expression.has("point_count"))
                clusterLayer.setProperties(
                    PropertyFactory.circleColor(Color.parseColor(dataset.style.pointColorHex)),
                    PropertyFactory.circleRadius(
                        Expression.step(
                            Expression.get("point_count"),
                            Expression.literal(dataset.style.pointRadiusDp),
                            Expression.literal(10),
                            Expression.literal(dataset.style.pointRadiusDp * 2),
                            Expression.literal(100),
                            Expression.literal(dataset.style.pointRadiusDp * 3),
                        ),
                    ),
                    PropertyFactory.visibility(visibility),
                )
                style.addLayer(clusterLayer)
            } else {
                style.getLayer(clusterCircleId)?.setProperties(
                    PropertyFactory.circleColor(Color.parseColor(dataset.style.pointColorHex)),
                    PropertyFactory.visibility(visibility),
                )
            }
        } else if (style.getLayer(clusterCircleId) != null) {
            style.removeLayer(clusterCircleId)
        }
    }
}

/**
 * P30/C17: GeoJSON clustering for user-GIS overlay sources. A dataset with at
 * least this many point features gets a clustered source (clusters form up
 * to [GIS_CLUSTER_MAX_ZOOM], 50 px radius); smaller datasets keep the plain
 * source. Lines and polygons are never clustered by MapLibre — only points
 * aggregate — so the threshold counts points only.
 *
 * The waypoint and marker sources installed by [installAtlasLayers] are
 * deliberately NOT clustered here: waypoint taps resolve through the
 * sink's root-id contract, and a cluster carries no waypoint id, so
 * clustering that source would trade tap-to-select for fewer dots. If those
 * sources ever grow dense enough to need it, the cluster decision has to
 * live with the tap handler, not the source options.
 */
const val GIS_CLUSTER_POINT_THRESHOLD = 100
const val GIS_CLUSTER_MAX_ZOOM = 14
const val GIS_CLUSTER_RADIUS_PX = 50

/** Cluster decision per user-GIS dataset id, so a threshold crossing rebuilds the source. */
private val gisClusterEnabled = mutableMapOf<String, Boolean>()
