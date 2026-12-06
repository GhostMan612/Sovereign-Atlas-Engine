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

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(
        jsonString: String,
        datasetId: String = UUID.randomUUID().toString(),
        datasetName: String = "GeoJSON Layer",
        sourcePathOrUri: String? = null,
    ): GisDataset {
        val root = json.parseToJsonElement(jsonString)
        val features = ArrayList<GisFeature>()
        var vertexCount = 0
        // A5: truncation accounting. Features parsed after the vertex budget
        // is exhausted are dropped; each dropped feature counts once toward
        // skippedPlacemarks (GeoJSON has no placemarks — these are skipped
        // features) with its vertices in skippedVertices. A single feature
        // that alone exceeds the budget is still added wholesale (see A7);
        // that hole is out of P15 scope and is not flagged here.
        var truncated = false
        var skippedVertices = 0
        var skippedPlacemarks = 0

        fun checkVertexBudget() = vertexCount < MAX_VERTICES

        fun addOrSkipFeature(f: GisFeature?) {
            if (f == null) return
            if (checkVertexBudget()) {
                features.add(f)
                vertexCount += f.geometry.allCoordinates().size
            } else {
                truncated = true
                skippedPlacemarks += 1
                skippedVertices += f.geometry.allCoordinates().size
            }
        }

        when (root) {
            is JsonObject -> {
                val type = (root["type"] as? JsonPrimitive)?.content
                when (type) {
                    "FeatureCollection" -> {
                        val array = root["features"] as? JsonArray
                        if (array != null) {
                            for (item in array) {
                                if (item is JsonObject) {
                                    addOrSkipFeature(parseFeature(item, features.size))
                                }
                            }
                        }
                    }
                    "Feature" -> {
                        val f = parseFeature(root, 0)
                        if (f != null) features.add(f)
                    }
                    else -> {
                        val parsed = parseGeometry(root)
                        if (parsed != null) {
                            val props = if (parsed.elevationM != null) {
                                mapOf(ELEVATION_PROPERTY to RenderProperty.Number(parsed.elevationM))
                            } else {
                                emptyMap()
                            }
                            features.add(
                                GisFeature(
                                    id = "feature-0",
                                    geometry = parsed.geometry,
                                    properties = props,
                                ),
                            )
                        }
                    }
                }
            }
            is JsonArray -> {
                for (item in root) {
                    if (item is JsonObject) {
                        addOrSkipFeature(parseFeature(item, features.size))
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
            truncated = truncated,
            skippedVertices = skippedVertices,
            skippedPlacemarks = skippedPlacemarks,
        )
    }

    private fun parseFeature(obj: JsonObject, index: Int): GisFeature? {
        val geomObj = obj["geometry"] as? JsonObject ?: return null
        val parsed = parseGeometry(geomObj) ?: return null
        val geometry = parsed.geometry
        val idVal = (obj["id"] as? JsonPrimitive)?.content ?: "feature-$index"

        val propObj = obj["properties"] as? JsonObject
        val props = HashMap<String, RenderProperty>()
        if (propObj != null) {
            for ((key, value) in propObj) {
                if (value is JsonPrimitive) {
                    val bool = value.booleanOrNull
                    val num = value.doubleOrNull
                    when {
                        bool != null -> props[key] = RenderProperty.Flag(bool)
                        num != null -> props[key] = RenderProperty.Number(num)
                        else -> props[key] = RenderProperty.Text(value.content)
                    }
                }
            }
        }
        // RFC 7946 third position value, carried as a property because the
        // geometry model has no altitude field. An explicit elevation_m in
        // the feature's own properties wins over the coordinate altitude.
        if (parsed.elevationM != null && !props.containsKey(ELEVATION_PROPERTY)) {
            props[ELEVATION_PROPERTY] = RenderProperty.Number(parsed.elevationM)
        }

        return GisFeature(
            id = idVal,
            geometry = geometry,
            properties = props,
        )
    }

    /**
     * A parsed geometry plus the elevation of its representative coordinate,
     * if any. Only a [RenderGeometry.Point] carries one: a LineString or
     * Polygon has one altitude per vertex, which no single property can
     * represent, so those keep `elevationM` null.
     */
    private class ParsedGeometry(
        val geometry: RenderGeometry,
        val elevationM: Double?,
    )

    private fun parseGeometry(obj: JsonObject): ParsedGeometry? {
        val type = (obj["type"] as? JsonPrimitive)?.content ?: return null
        val coords = obj["coordinates"] ?: return null

        return when (type) {
            "Point" -> parsePoint(coords)
            "LineString" -> parseLineString(coords)?.let { ParsedGeometry(it, null) }
            "Polygon" -> parsePolygon(coords)?.let { ParsedGeometry(it, null) }
            "MultiPolygon" -> parseMultiPolygon(coords)?.let { ParsedGeometry(it, null) }
            "MultiPoint" -> parseMultiPoint(coords)
            "MultiLineString" -> parseMultiLineString(coords)?.let { ParsedGeometry(it, null) }
            else -> null
        }
    }

    private fun parsePoint(coords: JsonElement): ParsedGeometry? {
        val arr = coords as? JsonArray ?: return null
        val pt = parseCoord(arr) ?: return null
        return ParsedGeometry(RenderGeometry.Point(pt.position), pt.altitude)
    }

    private fun parseLineString(coords: JsonElement): RenderGeometry.LineString? {
        val arr = coords as? JsonArray ?: return null
        val pts = ArrayList<LngLat>(arr.size)
        for (item in arr) {
            val pt = parseCoord(item as? JsonArray) ?: continue
            pts.add(pt.position)
        }
        if (pts.size < 2) return null
        return RenderGeometry.LineString(pts)
    }

    private fun parsePolygon(coords: JsonElement): RenderGeometry.Polygon? {
        val ringsArr = coords as? JsonArray ?: return null
        val rings = ArrayList<List<LngLat>>(ringsArr.size)
        for (ringElem in ringsArr) {
            val ringArr = ringElem as? JsonArray ?: continue
            val ringPts = ArrayList<LngLat>(ringArr.size)
            for (item in ringArr) {
                val pt = parseCoord(item as? JsonArray) ?: continue
                ringPts.add(pt.position)
            }
            if (ringPts.isNotEmpty()) {
                val first = ringPts.first()
                val last = ringPts.last()
                if (first != last) {
                    ringPts.add(first)
                }
                rings.add(ringPts)
            }
        }
        if (rings.isEmpty()) return null
        return RenderGeometry.Polygon(rings)
    }

    private fun parseMultiPolygon(coords: JsonElement): RenderGeometry.MultiPolygon? {
        val polyArr = coords as? JsonArray ?: return null
        val polys = ArrayList<List<List<LngLat>>>(polyArr.size)
        for (pElem in polyArr) {
            val ringsArr = pElem as? JsonArray ?: continue
            val rings = ArrayList<List<LngLat>>(ringsArr.size)
            for (ringElem in ringsArr) {
                val ringArr = ringElem as? JsonArray ?: continue
                val ringPts = ArrayList<LngLat>(ringArr.size)
                for (item in ringArr) {
                    val pt = parseCoord(item as? JsonArray) ?: continue
                    ringPts.add(pt.position)
                }
                if (ringPts.isNotEmpty()) {
                    val first = ringPts.first()
                    val last = ringPts.last()
                    if (first != last) {
                        ringPts.add(first)
                    }
                    rings.add(ringPts)
                }
            }
            if (rings.isNotEmpty()) {
                polys.add(rings)
            }
        }
        if (polys.isEmpty()) return null
        return RenderGeometry.MultiPolygon(polys)
    }

    private fun parseMultiPoint(coords: JsonElement): ParsedGeometry? {
        val arr = coords as? JsonArray ?: return null
        val first = arr.firstOrNull() as? JsonArray ?: return null
        val pt = parseCoord(first) ?: return null
        return ParsedGeometry(RenderGeometry.Point(pt.position), pt.altitude)
    }

    private fun parseMultiLineString(coords: JsonElement): RenderGeometry.LineString? {
        val arr = coords as? JsonArray ?: return null
        val first = arr.firstOrNull() as? JsonArray ?: return null
        val pts = ArrayList<LngLat>(first.size)
        for (item in first) {
            val pt = parseCoord(item as? JsonArray) ?: continue
            pts.add(pt.position)
        }
        if (pts.size < 2) return null
        return RenderGeometry.LineString(pts)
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
