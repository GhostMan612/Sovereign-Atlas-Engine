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

    fun shutdown()
}

fun xyzToTmsY(z: Int, y: Int): Int = (1 shl z) - 1 - y

fun vectorTileTemplateUrl(templated: String): String =
    templated.replace(Regex("\\.png$"), ".pbf")
