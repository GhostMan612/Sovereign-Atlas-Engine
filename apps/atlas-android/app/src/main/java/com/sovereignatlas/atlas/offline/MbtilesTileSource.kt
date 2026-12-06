// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.offline

data class MbtilesTile(
    val data: ByteArray,
    val mimeType: String,
)

interface MbtilesTileSource {
    fun getTile(packName: String, z: Int, x: Int, y: Int): MbtilesTile?

    /**
     * The pack's declared `minzoom`..`maxzoom` from its metadata, or null when
     * the store cannot determine it. Callers fall back to the legacy 0..28
     * window when this returns null; [getTile] must still enforce the range
     * itself so a z past `maxzoom` is never served.
     */
    fun zoomRange(packName: String): IntRange? = null

    /**
     * The pack's raw `format` metadata value (`pbf`, `png`, `jpg`, ...), or
     * null when the store cannot determine it (no such pack, unreadable
     * file). Callers treat null as "not a vector pack" and fall back to the
     * legacy `.png` behaviour; a store that never serves `.mbtiles` files
     * keeps the default.
     *
     * Audit B8: the loopback server and the layer manager decide raster vs
     * vector from this value instead of assuming `.png`.
     */
    fun packFormat(packName: String): String? = null

    /**
     * The pack's declared vector layer ids from its `vector_layers`
     * metadata, in declared order; empty when the pack declares none or the
     * store cannot determine them. Only meaningful for `format=pbf` packs.
     */
    fun vectorLayerIds(packName: String): List<String> = emptyList()

    fun shutdown()
}

/**
 * XYZ y to TMS y. P30/B11: the shift overflows for z >= 31 (`1 shl 31` is
 * negative) and wraps for negative z, so the range is enforced instead of
 * trusting every caller to validate first.
 */
fun xyzToTmsY(z: Int, y: Int): Int {
    require(z in 0..30) { "xyzToTmsY: z must be in 0..30, was $z" }
    return (1 shl z) - 1 - y
}

fun vectorTileTemplateUrl(templated: String): String =
    templated.replace(Regex("\\.png$"), ".pbf")
