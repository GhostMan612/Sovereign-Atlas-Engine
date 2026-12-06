// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.offline.mbtiles

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

data class MbtilesPack(val packId: String, val name: String, val description: String)

/**
 * Reads an MBTiles metadata table. Pure interface so the pack scanner and the
 * historical catalogue can be tested on the JVM with a fake; the Android SQLite
 * implementation lives in the adapter layer.
 */
interface MetadataReader {
    fun read(file: File): Pair<String, String>?

    /**
     * The complete `metadata` table as key-value pairs, or null when the file is
     * not a readable MBTiles database.
     *
     * [read] is a two-field projection of this and is what the pack list needs.
     * Consumers that want zoom range, format, or bounds need the whole table,
     * and re-querying per field would reopen the database per field.
     *
     * The default derives a two-entry map from [read] so a reader that only cares
     * about name and description keeps working without implementing this. A
     * reader that overrides this should leave [read] alone unless the pair is
     * genuinely derivable, otherwise the two can disagree.
     */
    fun readAll(file: File): Map<String, String>? = read(file)?.let { (name, description) ->
        buildMap {
            if (name.isNotEmpty()) put("name", name)
            if (description.isNotEmpty()) put("description", description)
        }
    }
}

interface MbtilesScanner {
    suspend fun scanPacks(): List<MbtilesPack>
}

private val PACK_NAME_PATTERN = Regex("^[A-Za-z0-9_.\\-]+$")

fun isServablePackName(name: String): Boolean = PACK_NAME_PATTERN.matches(name)

fun mbtilesSourceId(packId: String): String = "mbtiles-source-${mbtilesSafeId(packId)}"

fun mbtilesLayerId(packId: String): String = "mbtiles-layer-${mbtilesSafeId(packId)}"

fun mbtilesSafeId(packId: String): String = packId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

class DefaultMbtilesScanner(
    private val packsDir: () -> File,
    private val metadataReader: MetadataReader,
    /**
     * P30/B13: called for every file skipped as a broken pack (unreadable
     * metadata, or no `format` entry). The scanner itself stays free of
     * android.util.Log so its JVM tests keep running; the composition root
     * wires this to Log.
     */
    private val onSkipped: (file: File, reason: String) -> Unit = { _, _ -> },
) : MbtilesScanner {
    override suspend fun scanPacks(): List<MbtilesPack> = withContext(Dispatchers.IO) {
        val dir = packsDir()
        if (!dir.exists()) return@withContext emptyList()

        val files = dir.listFiles { _, name -> name.endsWith(".mbtiles") } ?: return@withContext emptyList()
        val results = mutableListOf<MbtilesPack>()

        for (file in files) {
            if (!isActive) return@withContext emptyList()

            if (!isServablePackName(file.name)) continue

            // P30/B13: a pack is listed only when its metadata table is
            // actually readable AND declares a format. A non-SQLite file, a
            // missing metadata table, or a corrupt DB used to be listed under
            // its filename and only fail later as per-tile 404s. readAll (not
            // the name/description projection) is the read that proves the
            // table exists; a missing/blank format means the file is not a
            // servable pack, so it is skipped and reported, not listed.
            val metadata = runCatching { metadataReader.readAll(file) }.getOrNull()
            val format = metadata?.get("format")?.trim().orEmpty()
            if (metadata == null || format.isEmpty()) {
                onSkipped(
                    file,
                    if (metadata == null) "metadata unreadable" else "metadata has no format",
                )
                continue
            }
            val name = metadata["name"].orEmpty().ifEmpty { file.name }
            val description = metadata["description"].orEmpty()
            results.add(MbtilesPack(packId = file.name, name = name, description = description))
        }
        results.sortedBy { it.packId }
    }
}
