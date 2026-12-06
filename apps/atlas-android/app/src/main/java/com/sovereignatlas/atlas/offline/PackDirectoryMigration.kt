// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.offline

import java.io.File
import java.util.UUID

/**
 * Result of one [migrateLegacyPackFiles] run. Every list holds pack file
 * names (e.g. `survey.mbtiles`), never paths.
 */
data class PackMigrationResult(
    /** Files copied from the legacy directory into the canonical directory. */
    val copied: List<String>,
    /** Files already present in the canonical directory with the same size; left untouched. */
    val skippedAlreadyPresent: List<String>,
    /** Files present in the canonical directory with a different size; never overwritten. */
    val skippedConflicts: List<String>,
    /** Files that could not be copied; the legacy original is left in place. */
    val failed: List<String>,
    /** True when the canonical directory could not be created or used at all. */
    val canonicalUnavailable: Boolean = false,
)

/**
 * One-time migration for decision G2 (6 Dec 2026; audit finding B2): copy
 * the `.mbtiles` files users already have in the legacy internal directory
 * (`filesDir/offline_packs`) into the canonical external pack directory
 * (`getExternalFilesDir("mbtiles")`).
 *
 * Pure and safe to call from anywhere:
 * - **Copy, never move.** The legacy original is left in place; nothing is
 *   deleted, so a failed or interrupted run loses no user data.
 * - **Idempotent.** Re-running is a no-op for files already copied: a
 *   destination that exists with the same size is skipped. A destination
 *   that exists with a different size is treated as a conflict and is never
 *   overwritten — the user's canonical copy wins over the legacy one.
 * - **Atomic per file.** Each file is copied to a temporary name inside the
 *   canonical directory and renamed into place, so a reader never sees a
 *   half-copied `.mbtiles` (a partial SQLite file would fail to open and
 *   could poison a cached database handle).
 * - **Never throws.** A failure for one file (or for the canonical
 *   directory itself) is recorded in the result and the remaining files are
 *   still attempted; startup must never crash because of this migration.
 * - **Only top-level `.mbtiles` files move.** The journal (`index.json`)
 *   and the downloaded per-pack tile directories (`pack-000001/` and
 *   siblings) stay where they are — they belong to `OfflineStore`, not to
 *   the pack directory.
 */
fun migrateLegacyPackFiles(legacyDir: File, canonicalDir: File): PackMigrationResult {
    val copied = mutableListOf<String>()
    val skippedAlreadyPresent = mutableListOf<String>()
    val skippedConflicts = mutableListOf<String>()
    val failed = mutableListOf<String>()

    val candidates: List<File> = try {
        if (!legacyDir.isDirectory) {
            return PackMigrationResult(emptyList(), emptyList(), emptyList(), emptyList())
        }
        if (legacyDir.canonicalFile == canonicalDir.canonicalFile) {
            return PackMigrationResult(emptyList(), emptyList(), emptyList(), emptyList())
        }
        legacyDir.listFiles { file -> file.isFile && file.name.endsWith(".mbtiles") }
            ?.sortedBy { it.name }
            ?: emptyList()
    } catch (_: Throwable) {
        return PackMigrationResult(emptyList(), emptyList(), emptyList(), emptyList())
    }

    val canonicalReady = try {
        canonicalDir.isDirectory || (canonicalDir.mkdirs() && canonicalDir.isDirectory)
    } catch (_: Throwable) {
        false
    }
    if (!canonicalReady) {
        return PackMigrationResult(
            copied = emptyList(),
            skippedAlreadyPresent = emptyList(),
            skippedConflicts = emptyList(),
            failed = candidates.map { it.name },
            canonicalUnavailable = true,
        )
    }

    for (source in candidates) {
        val dest = File(canonicalDir, source.name)
        try {
            if (dest.exists()) {
                if (dest.isFile && dest.length() == source.length()) {
                    skippedAlreadyPresent += source.name
                } else {
                    skippedConflicts += source.name
                }
                continue
            }
            val tmp = File(canonicalDir, ".${source.name}.migrating-${UUID.randomUUID()}")
            try {
                source.copyTo(tmp, overwrite = true)
                if (tmp.length() != source.length() || !tmp.renameTo(dest)) {
                    failed += source.name
                    continue
                }
                if (!dest.isFile || dest.length() != source.length()) {
                    failed += source.name
                    continue
                }
                copied += source.name
            } finally {
                if (tmp.exists()) tmp.delete()
            }
        } catch (_: Throwable) {
            failed += source.name
        }
    }

    return PackMigrationResult(
        copied = copied,
        skippedAlreadyPresent = skippedAlreadyPresent,
        skippedConflicts = skippedConflicts,
        failed = failed,
    )
}
