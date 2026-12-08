# OruxMaps — REA deep pass (decomp-REA), 2026-12-07

- **Candidate:** OruxMaps (freeware), package `com.orux.oruxmaps`
- **License verdict:** PROPRIETARY / all rights reserved — no LICENSE exists. Ideas-only; nothing from the decompiled code is copied into any repo. Decompiled output is never pasted into any report — only behavioral specs cross from the clean room.
- **Authorization:** Glenn-authorized 2026-12-07 under decision B (12:26–12:27 CST): proprietary candidates may be decompiled into separate clean rooms, understanding-only.
- **Atlas baseline:** GhostMan612/Sovereign-Atlas-Engine main `a937bd2`. Audit lens: `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md` (67 findings, B-track = MBTiles basemap + offline tiles).
- **Pass-1 rank:** #10, "the most direct B-track reference in the proprietary set — a shipping app that serves MBTiles" (`~/workspace/atlas-rea/REA-top10-and-top3-first-pass-2026-12-07.md`).

## Acquisition

- **Source URL:** https://www.oruxmaps.com/OruxMaps7.4.24.apk (vendor site direct download; the downloads page `https://www.oruxmaps.com/cs/en/more/downloads` is JS-rendered and lists no direct APK links in static HTML)
- **Caveat:** the vendor server returns HTTP 406 for a bare curl GET; a browser `Accept: application/vnd.android.package-archive, */*` header (plus Referer) is required. APKPure page returned HTTP 403 (bot wall) — not used. The freeware APK on the vendor site is the last free snapshot (7.4.24, Sep 2021); the current paid GP line is 10.8.x / NG 12.2.0NG and is NOT covered by this decomp.
- **Package:** `com.orux.oruxmaps` (freeware — NOT `com.orux.oruxmapsDonate`)
- **Version:** 7.4.24, versionCode 70424, minSdk 14, targetSdk 28
- **SHA-256:** `9cd8dc346b516dd257e0549f93e0df0d858e023fc84a90fd96eff2f23d62caf0`
- **Size:** 42,666,625 bytes
- **Manifest (androguard 4.1.4):** 20 permissions, 74 activities, 6 services, 3 receivers, 1 provider. Notable: `WRITE_EXTERNAL_STORAGE`, `ACCESS_FINE_LOCATION`, `BLUETOOTH`/`BLUETOOTH_ADMIN`, `com.dsi.ant.permission.ANT`/`ANT_ADMIN` (ANT+ sensors), `SEND_SMS`, `FOREGROUND_SERVICE`, `com.android.vending.BILLING` + `CHECK_LICENSE`.

## Clean room

- `~/workspace/rea-cleanrooms/atlas-engine/oruxmaps/` — subdirs `apk/`, `apktool/`, `jadx/`
- **apktool:** 3.0.3 (`~/workspace/tools/rea-decomp/apktool.jar`) — result TBD
- **jadx:** 1.5.7 (`~/workspace/tools/rea-decomp/jadx/bin/jadx`, JDK 21.0.13.1+2-jre, `-j 1`) — result TBD
- **androguard:** 4.1.4

## Findings (behavioral spec — own words; class/method names and file paths only, no decompiled source)

### Map engine shape (verified, smali)

- Two renderers coexist. Raster maps (incl. raster MBTiles) go through OruxMaps' own engine (`a52` extends `y42`, `v82` map descriptor, `j52` map-file loader). Vector maps go through **VTM / Mapsforge `org.oscim`** (`e32` holds `org/oscim/android/MapView`; `org/oscim/android` present in `apktool-nores/smali/org/oscim/`). The vector path is a separate activity from the raster path.
- Map-type enum `v82$b`: `NO_MAP, BLANCO, RELIEF, OTRK, RMAP, OZF2, IMG, MBTILES, OMDB, GEOPDF, GEOTIFF, MAPSFORGE, MAPSFORGE_ONLINE, MULTI_OFFLINE, MULTI_ONLINE, ONLINE, ONLINE_SUSCRIPTION, OSM, WMS, WMTS, SHADOW, SLOPE`. File-extension dispatch in `v82.F(File, boolean)`: `.rmap`, `.ozf2`, `.img`, `.mbtiles`, `.omdb`, `.map`, `.pdf`, `.tiff`. Projections handled include Mercator variants, equirectangular, `Proj4j`.
- Last-map position persisted per map in prefs as `ultimoMapa_zoom_<name>`, `ultimoMapa_lat_<name>`, `ultimoMapa_lon_<name>` (`v82.K/L/M`).

### MBTiles — open/validate (verified, `gy1`, `j52.f`)

- Reader is `gy1` (path in constructor field `a`; `SQLiteDatabase` field `b`).
- Open `gy1.f()`: `SQLiteDatabase.openDatabase(path, null, 0x11)` = OPEN_READONLY | NO_LOCALIZED_COLLATORS. On `SQLiteException` whose message contains "attempt to write a readonly database" (WAL-mode DB), it re-opens with flags `0x10`, closes, then re-opens read-only — a checkpoint/recovery workaround for WAL packs. Any other `SQLiteException` is rethrown. No busy-timeout is configured.
- Bounds `gy1.b()`: queries `metadata` table for `name='bounds'`, splits on `,`, parses 4 doubles into `[minLat, maxLat, minLon, maxLon]`; default world `{-85, 85, -180, 180}` when absent/unparseable; parse exceptions swallowed. Bounds are **never sanity-checked** (no min<max or range check).
- Zoom range `gy1.g()`: `SELECT MIN(zoom_level) FROM tiles` / `SELECT MAX(zoom_level) FROM tiles` — derived from **actual tile rows, not `metadata` minzoom/maxzoom** (those keys are never read anywhere in `gy1`). Defaults `{0, 21}` when the DB is closed; `{0, 20}` default in the `j52.f` caller.
- Tile-size probe `gy1.e()`: decodes the first `tile_data` blob with `BitmapFactory.decodeByteArray`; returns the side length if the bitmap is square, else 0; decode failure → 0 (exception printed, not thrown).
- Validation gate `j52.f(File)` (throws `Exception`): after open+bounds+zoom+size probe, the pack is **rejected unless tile size is 256–1024 and a multiple of 256** — error string `Tile size not supported: <size>`. An empty `tiles` table (size 0) is therefore rejected at load, fail-loud with an exception. `format` metadata is **never read** — no format check, no PBF-vs-raster distinction at open; any blob is fed to the bitmap decoder.
- Tile fetch `gy1.c(x, y, z, size)` → `Bitmap` and `gy1.d(x, y, z)` → raw `byte[]`: query `tiles` where `tile_column=<x> AND tile_row=(1<<z)-1-<y> AND zoom_level=<z>` — i.e. the reader does the **TMS→XYZ Y-flip internally** (`tile_row = (2^z − 1) − y`). Selection built by string concatenation of ints. Missing tile → null (cursor `getCount()==0`); any exception → swallowed, null returned; cursor always closed. No coordinate validation (no z/x/y range check; `1<<z` unguarded).
- Raster serving `a52` (extends `y42`): constructor opens `gy1` via `z()` → `gy1.f()`; tile paint path `s(k92)` calls `gy1.c(x, y, z, size)` → `Bitmap`, decoded/scaled by `k92.d(byte[], w, h)`. So raster MBTiles are decoded to `Bitmap` per tile — **raster-only in this reader; a PBF blob decodes to a null bitmap** (no vector handling in `gy1` at all).

### MBTiles over loopback HTTP — vector path (verified, `ik2`, `e32`, `a32`)

- Local tile server `ik2`: `ServerSocket` on port **8998** (`0x2326`), started by `d()` (spawns a thread, sets flag `c`), stopped by `e()` (closes socket, clears flag). **Single-threaded, synchronous accept loop** — one connection at a time, handled inline then closed; no thread pool.
- Request handler `ik2.b(Socket)`: reads the request line, extracts the path after `GET /`. Routing:
  - URL contains `.json` → serves the bundled asset **`osm-bright.json`** with `Content-Type: application/json` + `Content-Length` (read in 16 KB chunks).
  - URL contains `.mbtiles` → extracts the filename after the last `/`, opens a `gy1` on `<map-dir>/<name>` (`Aplicacion.mv0.B0` map directory) via `gy1.f()` and stores it as the server's active pack (field `a`).
  - Otherwise (tile request) → `c(url)`; if bytes non-null: `HTTP/1.0 200 OK`, `Content-Type: <a(ext)>`, `Content-Length: <len>`, and **for `.pbf`/`.mvt` (case-insensitive) also `Content-Encoding: gzip`** — the stored blob is served verbatim with the gzip header (per-spec MBTiles PBF blobs are already gzipped; no re-gzip). If null → `f()` = bare `HTTP/1.0 500 Internal Server Error`, no body, no `Content-Length`. **No 404 is ever emitted; a missing tile is a 500.** No quota, no cache headers, no per-tile logging.
- Content-Type map `ik2.a(ext)`: `jpg` → `image/jpeg`; `mvt`/`pbf` → `application/x-protobuf`; `png` → `image/png`; anything else → `application/octet-stream`.
- Tile fetch `ik2.c(url)`: parses `.../{z}/{x}/{y}.pbf` by string splits (y between last `/` and last `.pbf`, x middle, z first segment) and calls `gy1.d(x, y, z)` (raw blob; TMS flip inside `gy1`). Parse failure or any exception → `printStackTrace` + null → 500. Note: the parser keys on the literal `.pbf` suffix, so a `.png` tile URL cannot be parsed by this path (would throw → 500); this server path is effectively vector-only.
- Vector activity `e32.c(Activity, tm1, String url, boolean)`: scheme dispatch on the map URL —
  - `mbtiles://<path>` → strip scheme, build `a32` (thin `ri3` tile-source wrapper holding a `gy1`) and install as the VTM layer.
  - `openmaptiles://` → `ui3` builder with a hardcoded API-key string literal (present in the binary; not reproduced here).
  - otherwise → default tile template `http://localhost/{Z}/{X}/{Y}.vtm` (i.e. the `ik2` server on port 8998); if the URL ends `.json`, a style/theme loader (`e32$a`) is built instead; else a `vi3` tile-source builder with the URL template + theme.
- Tile cache: `e32` constructs `li3` with name `"tile.db"` and calls `li3.b(0x80000)` (524288 — capacity in bytes or tiles, unconfirmed), but **`li3` is a stub in this build — constructor, `a()` and `b(int)` are all empty no-ops**. So the named on-disk tile cache is effectively absent/disabled in 7.4.24; no other quota/capacity logic was found in the vector path. (B2/B9 analogue: no quota at all on the server side either — `ik2` has no counters.)
- Style: the vector theme is the bundled `osm-bright.json` asset served by the same loopback server; no glyph/sprite asset handling was found in `ik2` (style JSON is served verbatim).

_Work in progress — KML/GPX, GeoPDF, DEM 3D, cache, heading throttle still to come._
