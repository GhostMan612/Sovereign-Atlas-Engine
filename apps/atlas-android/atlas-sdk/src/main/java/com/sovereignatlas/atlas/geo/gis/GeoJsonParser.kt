// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.geo.gis

import com.sovereignatlas.atlas.core.LngLat
import com.sovereignatlas.atlas.geo.render.RenderGeometry
import com.sovereignatlas.atlas.geo.render.RenderProperty
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import java.util.UUID

object GeoJsonParser {

    const val MAX_VERTICES = 100_000

    /**
     * Property key carrying a parsed coordinate altitude (RFC 7946 third
     * position value) into the feature bag. `LngLat` has no altitude field by
     * design, so elevation rides as a [RenderProperty.Number] instead of in
     * the geometry. An explicit `properties.elevation_m` wins over the parsed
     * altitude.
     */
    private const val ELEVATION_PROPERTY = "elevation_m"

    // A6: GeometryCollections nest; cap the recursion like the KML path caps
    // MultiGeometry nesting, so a hostile file cannot stack-overflow the parser.
    private const val MAX_GEOMETRY_COLLECTION_DEPTH = 16

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * Per-import vertex budget (A7). The cap is enforced *inside* each geometry
     * as its coordinates are read, so one pathological feature can no longer
     * swallow the whole 100,000-vertex budget in a single geometry: coordinates
     * past the budget are counted in [skippedVertices] and dropped, the kept
     * prefix stays, and [truncated] flags the loss. A feature whose geometry
     * keeps nothing (e.g. a LineString truncated below two points) counts once
     * toward [skippedPlacemarks]. The counts are lower bounds for what the
     * parser observed being dropped; `truncated` is the authoritative signal.
     */
    private class VertexBudget {
        var remaining: Int = MAX_VERTICES
        var truncated: Boolean = false
        var skippedVertices: Int = 0
        var skippedPlacemarks: Int = 0

        /** Consume one vertex if budget remains; otherwise record it as skipped. */
        fun take(): Boolean {
            if (remaining > 0) {
                remaining--
                return true
            }
            truncated = true
            skippedVertices++
            return false
        }
    }

    fun parse(
        jsonString: String,
        datasetId: String = UUID.randomUUID().toString(),
        datasetName: String = "GeoJSON Layer",
        sourcePathOrUri: String? = null,
    ): GisDataset {
        val root = json.parseToJsonElement(jsonString)
        val features = ArrayList<GisFeature>()
        val budget = VertexBudget()

        when (root) {
            is JsonObject -> {
                val type = (root["type"] as? JsonPrimitive)?.content
                when (type) {
                    "FeatureCollection" -> {
                        val array = root["features"] as? JsonArray
                        if (array != null) {
                            for (item in array) {
                                if (item is JsonObject) {
                                    features.addAll(parseFeature(item, features.size, budget))
                                }
                            }
                        }
                    }
                    "Feature" -> {
                        features.addAll(parseFeature(root, 0, budget))
                    }
                    else -> {
                        // Bare geometry object (or a GeometryCollection) at the root.
                        val skippedBefore = budget.skippedVertices
                        val geometries = parseGeometries(root, budget)
                        if (geometries.isEmpty() && budget.skippedVertices > skippedBefore) {
                            budget.skippedPlacemarks += 1
                        }
                        // A1: a bare Point (or the first point of a bare
                        // MultiPoint) carries its altitude as elevation_m,
                        // matching the Feature path.
                        val elevationM = representativeAltitude(root)
                        val props = if (elevationM != null) {
                            mapOf(ELEVATION_PROPERTY to RenderProperty.Number(elevationM))
                        } else {
                            emptyMap()
                        }
                        features.addAll(toFeatures(geometries, "feature-0", props))
                    }
                }
            }
            is JsonArray -> {
                for (item in root) {
                    if (item is JsonObject) {
                        features.addAll(parseFeature(item, features.size, budget))
                    }
                }
            }
            else -> {}
        }

        return GisDataset(
            id = datasetId,
            name = datasetName,
            format = GisFormat.GEOJSON,
            srid = GisSrid.WGS84,
            featureCount = features.size,
            features = features,
            sourcePathOrUri = sourcePathOrUri,
            truncated = budget.truncated,
            skippedVertices = budget.skippedVertices,
            skippedPlacemarks = budget.skippedPlacemarks,
        )
    }

    private fun parseFeature(obj: JsonObject, index: Int, budget: VertexBudget): List<GisFeature> {
        val geomObj = obj["geometry"] as? JsonObject ?: return emptyList()
        val idVal = (obj["id"] as? JsonPrimitive)?.content ?: "feature-$index"

        val propObj = obj["properties"] as? JsonObject
        val props = HashMap<String, RenderProperty>()
        if (propObj != null) {
            for ((key, value) in propObj) {
                when (value) {
                    is JsonPrimitive -> {
                        val bool = value.booleanOrNull
                        val num = value.doubleOrNull
                        when {
                            bool != null -> props[key] = RenderProperty.Flag(bool)
                            num != null -> props[key] = RenderProperty.Number(num)
                            else -> props[key] = RenderProperty.Text(value.content)
                        }
                    }
                    // A6: nested objects/arrays used to be dropped silently.
                    // RenderProperty has no nested case, so keep the JSON text.
                    is JsonObject, is JsonArray -> props[key] = RenderProperty.Text(value.toString())
                    else -> {}
                }
            }
        }
        // RFC 7946 third position value (A1), carried as a property because
        // the geometry model has no altitude field. Only a Point — or the
        // first point of a MultiPoint — carries a single representative
        // altitude. An explicit elevation_m in the feature's own properties
        // wins over the coordinate altitude.
        val elevationM = representativeAltitude(geomObj)
        if (elevationM != null && !props.containsKey(ELEVATION_PROPERTY)) {
            props[ELEVATION_PROPERTY] = RenderProperty.Number(elevationM)
        }

        // A6: a feature's geometry may expand to several features (MultiPoint,
        // MultiLineString, GeometryCollection). The whole feature counts as
        // dropped by the cap only when the expansion keeps nothing.
        val skippedBefore = budget.skippedVertices
        val geometries = parseGeometries(geomObj, budget)
        if (geometries.isEmpty()) {
            if (budget.skippedVertices > skippedBefore) {
                budget.skippedPlacemarks += 1
            }
            return emptyList()
        }
        return toFeatures(geometries, idVal, props)
    }

    /**
     * One feature per geometry. A single geometry keeps the base id; an
     * expansion suffixes it (`survey-0`, `survey-1`, …) so expanded features
     * stay individually addressable, matching the KML path's one-feature-per-
     * geometry shape.
     */
    private fun toFeatures(
        geometries: List<RenderGeometry>,
        baseId: String,
        properties: Map<String, RenderProperty>,
    ): List<GisFeature> {
        if (geometries.isEmpty()) return emptyList()
        if (geometries.size == 1) {
            return listOf(GisFeature(id = baseId, geometry = geometries[0], properties = properties))
        }
        return geometries.mapIndexed { i, geometry ->
            GisFeature(id = "$baseId-$i", geometry = geometry, properties = properties)
        }
    }

    /**
     * Expand a geometry object into its render geometries. MultiPoint and
     * MultiLineString become one geometry per element; GeometryCollection
     * recurses into its members (A6). Returns empty when the geometry is
     * unknown, null, or keeps nothing within the vertex budget.
     */
    private fun parseGeometries(
        obj: JsonObject,
        budget: VertexBudget,
        depth: Int = 0,
    ): List<RenderGeometry> {
        val type = (obj["type"] as? JsonPrimitive)?.content ?: return emptyList()
        return when (type) {
            "Point" -> parsePoint(obj["coordinates"], budget)?.let { listOf(it) } ?: emptyList()
            "LineString" -> parseLineString(obj["coordinates"], budget)?.let { listOf(it) } ?: emptyList()
            "Polygon" -> parsePolygon(obj["coordinates"], budget)?.let { listOf(it) } ?: emptyList()
            "MultiPolygon" -> parseMultiPolygon(obj["coordinates"], budget)?.let { listOf(it) } ?: emptyList()
            "MultiPoint" -> parseMultiPoint(obj["coordinates"], budget)
            "MultiLineString" -> parseMultiLineString(obj["coordinates"], budget)
            "GeometryCollection" -> {
                if (depth >= MAX_GEOMETRY_COLLECTION_DEPTH) return emptyList()
                val members = obj["geometries"] as? JsonArray ?: return emptyList()
                val geometries = ArrayList<RenderGeometry>()
                for (member in members) {
                    if (member is JsonObject) {
                        geometries.addAll(parseGeometries(member, budget, depth + 1))
                    }
                }
                geometries
            }
            else -> emptyList()
        }
    }

    private fun parsePoint(coords: JsonElement?, budget: VertexBudget): RenderGeometry.Point? {
        val arr = coords as? JsonArray ?: return null
        val pt = parseCoord(arr) ?: return null
        if (!budget.take()) return null
        return RenderGeometry.Point(pt.position)
    }

    private fun parseLineString(coords: JsonElement?, budget: VertexBudget): RenderGeometry.LineString? {
        val arr = coords as? JsonArray ?: return null
        val pts = ArrayList<LngLat>(arr.size)
        for (item in arr) {
            val pt = parseCoord(item as? JsonArray) ?: continue
            // A7: the budget is enforced per coordinate, so a 1M-point line
            // keeps its first MAX_VERTICES points and flags the rest skipped.
            if (budget.take()) pts.add(pt.position)
        }
        if (pts.size < 2) return null
        return RenderGeometry.LineString(pts)
    }

    /** One ring of a polygon: coordinates capped by the budget, then closed. */
    private fun parseRing(ringArr: JsonArray, budget: VertexBudget): List<LngLat> {
        val ringPts = ArrayList<LngLat>(ringArr.size)
        for (item in ringArr) {
            val pt = parseCoord(item as? JsonArray) ?: continue
            if (budget.take()) ringPts.add(pt.position)
        }
        if (ringPts.isNotEmpty()) {
            val first = ringPts.first()
            val last = ringPts.last()
            if (first != last) {
                ringPts.add(first)
            }
        }
        return ringPts
    }

    /**
     * One polygon's ring array, validated and wound per RFC 7946 (A8).
     *
     * @return the surviving rings (exterior first); empty when no valid
     * exterior ring survives — a polygon without an exterior is nothing.
     * Degenerate holes are dropped individually; a degenerate exterior
     * drops the whole polygon.
     */
    private fun parsePolygonRings(coords: JsonElement?, budget: VertexBudget): List<List<LngLat>> {
        val ringsArr = coords as? JsonArray ?: return emptyList()
        val rings = ArrayList<List<LngLat>>(ringsArr.size)
        var firstRing = true
        for (ringElem in ringsArr) {
            val ringArr = ringElem as? JsonArray ?: continue
            val ringPts = parseRing(ringArr, budget)
            if (firstRing) {
                firstRing = false
                val exterior = PolygonRingRules.normalizeRing(ringPts, exterior = true)
                    ?: return emptyList()
                rings.add(exterior)
            } else {
                val hole = PolygonRingRules.normalizeRing(ringPts, exterior = false)
                if (hole != null) rings.add(hole)
            }
        }
        return rings
    }

    private fun parsePolygon(coords: JsonElement?, budget: VertexBudget): RenderGeometry.Polygon? {
        val rings = parsePolygonRings(coords, budget)
        if (rings.isEmpty()) return null
        return RenderGeometry.Polygon(rings)
    }

    private fun parseMultiPolygon(coords: JsonElement?, budget: VertexBudget): RenderGeometry.MultiPolygon? {
        val polyArr = coords as? JsonArray ?: return null
        val polys = ArrayList<List<List<LngLat>>>(polyArr.size)
        for (pElem in polyArr) {
            val rings = parsePolygonRings(pElem, budget)
            if (rings.isNotEmpty()) {
                polys.add(rings)
            }
        }
        if (polys.isEmpty()) return null
        return RenderGeometry.MultiPolygon(polys)
    }

    /** A6: one Point feature per element — the old code kept only the first. */
    private fun parseMultiPoint(coords: JsonElement?, budget: VertexBudget): List<RenderGeometry> {
        val arr = coords as? JsonArray ?: return emptyList()
        val points = ArrayList<RenderGeometry>(arr.size)
        for (item in arr) {
            val pt = parseCoord(item as? JsonArray) ?: continue
            if (budget.take()) points.add(RenderGeometry.Point(pt.position))
        }
        return points
    }

    /** A6: one LineString feature per element — the old code kept only the first. */
    private fun parseMultiLineString(coords: JsonElement?, budget: VertexBudget): List<RenderGeometry> {
        val arr = coords as? JsonArray ?: return emptyList()
        val lines = ArrayList<RenderGeometry>(arr.size)
        for (lineElem in arr) {
            val lineArr = lineElem as? JsonArray ?: continue
            val pts = ArrayList<LngLat>(lineArr.size)
            for (item in lineArr) {
                val pt = parseCoord(item as? JsonArray) ?: continue
                if (budget.take()) pts.add(pt.position)
            }
            if (pts.size >= 2) {
                lines.add(RenderGeometry.LineString(pts))
            }
        }
        return lines
    }

    /**
     * The single representative altitude of a geometry object (A1): the
     * third coordinate of a Point, or of the first point of a MultiPoint.
     * LineString, Polygon, MultiPolygon and MultiLineString carry one
     * altitude per vertex, which no single property can represent, so they
     * return null. A GeometryCollection's members are expanded separately
     * and carry no feature-level altitude.
     */
    private fun representativeAltitude(geomObj: JsonObject): Double? {
        val type = (geomObj["type"] as? JsonPrimitive)?.content ?: return null
        val coords = geomObj["coordinates"] as? JsonArray ?: return null
        val first: JsonArray? = when (type) {
            "Point" -> coords
            "MultiPoint" -> coords.firstOrNull() as? JsonArray
            else -> null
        }
        if (first == null || first.size < 3) return null
        return (first[2] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
    }

    /** A parsed position: lon/lat plus the optional RFC 7946 third value (altitude, metres). */
    private class ParsedCoord(
        val position: LngLat,
        val altitude: Double?,
    )

    private fun parseCoord(arr: JsonArray?): ParsedCoord? {
        if (arr == null || arr.size < 2) return null
        val lon = (arr[0] as? JsonPrimitive)?.doubleOrNull ?: return null
        val lat = (arr[1] as? JsonPrimitive)?.doubleOrNull ?: return null
        if (!lon.isFinite() || !lat.isFinite()) return null
        if (lon < -180.0 || lon > 180.0 || lat < -90.0 || lat > 90.0) return null
        val altitude = if (arr.size >= 3) {
            (arr[2] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
        } else {
            null
        }
        return ParsedCoord(LngLat(lon, lat), altitude)
    }
}
