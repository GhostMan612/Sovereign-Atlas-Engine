// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.geo.gis

import com.sovereignatlas.atlas.core.LngLat

/**
 * RFC 7946 polygon-ring rules, shared by the KML and GeoJSON parsers
 * (audit P17 / A8).
 *
 * A ring is usable only if it encloses an area: at least 3 distinct
 * positions (4 once closed). A 1–2 point "ring" becomes a polygon that
 * paints nothing, so it is dropped rather than carried. A ring whose
 * positions are collinear encloses no area either and is dropped too.
 *
 * Winding is normalized to RFC 7946 §3.1.6 (right-hand rule): exterior
 * rings counterclockwise, holes clockwise. Input winding is not trusted:
 * a hole wound CCW would render as a fill. The signed shoelace area of
 * the ring in the (longitude, latitude) plane decides the winding —
 * positive is counterclockwise — and the ring is reversed when it does
 * not match its role. Reversing a closed ring keeps it closed, since the
 * first and last positions are identical.
 *
 * `RenderGeometry` already documents that ring order follows RFC 7946;
 * this is the enforcement that document was assuming.
 */
internal object PolygonRingRules {

    /**
     * Validates, closes, and winds one ring.
     *
     * @param ring raw positions in input order; closure is optional.
     * @param exterior true for an exterior ring (normalized CCW), false for
     * a hole (normalized CW).
     * @return the closed, correctly wound ring, or null when the ring is
     * degenerate and must be dropped.
     */
    fun normalizeRing(ring: List<LngLat>, exterior: Boolean): List<LngLat>? {
        if (ring.distinct().size < 3) return null
        val closed = ensureClosed(ring)
        val area = signedArea(closed)
        if (area == 0.0) return null
        val isCounterClockwise = area > 0.0
        val wantCounterClockwise = exterior
        return if (isCounterClockwise == wantCounterClockwise) closed else closed.reversed()
    }

    private fun ensureClosed(ring: List<LngLat>): List<LngLat> {
        if (ring.isEmpty()) return ring
        val first = ring.first()
        val last = ring.last()
        return if (first.latitude != last.latitude || first.longitude != last.longitude) {
            ring + first
        } else {
            ring
        }
    }

    /**
     * Signed shoelace area. The ring must be closed (first == last); the
     * closing edge contributes zero either way, so an unclosed ring gives
     * the same sign.
     */
    private fun signedArea(closedRing: List<LngLat>): Double {
        var sum = 0.0
        for (i in 0 until closedRing.size - 1) {
            val a = closedRing[i]
            val b = closedRing[i + 1]
            sum += a.longitude * b.latitude - b.longitude * a.latitude
        }
        return sum / 2.0
    }
}
