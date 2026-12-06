// ============================================================
// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.
// ============================================================

package com.sovereignatlas.atlas.android.offline

import android.content.Context
import java.io.File

/**
 * Name of the canonical MBTiles pack directory (decision G2, 6 Dec 2026).
 *
 * Audit finding B2: the tile cache, the layer-manager scanner and the
 * Maps-tab repository each named a different directory, so a `.mbtiles`
 * selected in the Maps tab could never serve a tile — the cache looked in
 * internal `filesDir/offline_packs` while the repository scanned external
 * `getExternalFilesDir("mbtiles")`. Glenn decided the external directory
 * wins. Every `.mbtiles` reader resolves its directory through
 * [canonicalPackDirectory] so the three can never disagree again.
 *
 * The download journal is deliberately NOT part of this: `OfflineStore`
 * keeps its `index.json` and per-pack tile directories under internal
 * `filesDir/offline_packs`, and `PackTileServer`'s `packsDir` stays pointed
 * there because it serves those downloaded pack directories. Only
 * `.mbtiles` files live in the canonical directory.
 */
const val MBTILES_DIR_NAME = "mbtiles"

/**
 * The single canonical MBTiles pack directory.
 *
 * Returns `getExternalFilesDir("mbtiles")` when external storage is
 * available. When it is not (returns null), falls back to an internal
 * directory of the same name that nothing ever writes to, so callers still
 * get a usable [File] and simply see no packs — startup never crashes and
 * the cache and the repository still agree (both empty) instead of the
 * cache silently falling back to the legacy journal directory.
 */
fun Context.canonicalPackDirectory(): File {
    return getExternalFilesDir(MBTILES_DIR_NAME) ?: File(filesDir, MBTILES_DIR_NAME)
}
