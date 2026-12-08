# Locus Map — decomp-REA deep pass (notes, in progress)

- **Date:** 7 Dec 2026
- **Repo:** GhostMan612/Sovereign-Atlas-Engine, main `a937bd2`
- **Authorization:** Glenn, decision B, 2026-12-07 12:26–12:27 CST — proprietary candidates may be decompiled into separate clean rooms, understanding-only. No builds/commits/pushes/PRs/merges; nothing copied into any repo; decompiled output NEVER pasted into a report — only behavioral specs cross.
- **License verdict:** PROPRIETARY / all rights reserved (no LICENSE exists). Ideas-only.
- **Clean room:** `~/workspace/rea-cleanrooms/atlas-engine/locus-map/` (subdirs `apk/`, `apktool/`, `jadx/`)

## Acquisition

- **Package obtained:** `menion.android.locus` (FREE version — the Pro package `menion.android.locus.pro` has NO versions listed on APKPure; apkeep `-l` returned an empty list for it, so the Pro APK was not obtainable from this source)
- **Source:** APKPure via apkeep 1.1.0 (`-d apk-pure -o acknowledge_dangers=true`)
- **Direct APKPure download (`d.apkpure.com`) BLOCKED:** HTTP 403, Cloudflare challenge (`Cf-Mitigated: challenge`)
- **APKMirror:** connection failed (HTTP 000) on first attempt
- **Vendor site (locusmap.app):** reachable, but links only to Google Play — no direct APK
- **Version:** 4.37.1, versionCode 1229, minSdk 28, targetSdk 37 (per XAPK manifest.json)
- **XAPK:** `menion.android.locus@4.37.1.xapk`, 59,029,433 bytes
  - SHA-256: `af844bde607ad1f1d92afdec2949fa6b80143b62879fe8cbfe67e7eefe708b13`
- **Base APK:** `menion.android.locus.apk` (inside XAPK), 29,562,644 bytes
  - SHA-256: `effd785f2cf9cf18e17c2476be7feaf604eabce185e2a35d1816bb0750d2491f`
- **Splits in XAPK:** base + 18 language configs + `config.armeabi_v7a.apk` (23.8 MB native) + `config.xhdpi.apk`. Only the base APK is decompiled here; native libs live in the armeabi_v7a split (not yet examined).

## Tooling

- apktool 3.0.3 (`~/workspace/tools/rea-decomp/apktool`) — run in progress
- androguard 4.1.4 (`~/workspace/tools/rea-decomp/venv/bin/python`) — run in progress (note: 4.x import path is `androguard.core.apk`, not `androguard.core.bytecodes.apk`)
- jadx 1.5.7 (`~/workspace/tools/rea-decomp/jadx/bin/jadx`, JDK Temurin 21.0.13.1, `-j 1 --show-bad-code`) — run in progress
- VM heavily loaded (multiple REA workers concurrent); jadx `-j 1` chosen deliberately.

## Manifest / permissions (androguard 4.1.4 — VERIFIED)

- Package `menion.android.locus`, version 4.37.1 / code 1229
- 44 permissions, 69 activities, 32 services, 20 receivers, 8 providers
- Main activity: `com.asamm.android.library.androidCore.features.startScreen.StartScreen`
- Notable permissions: fine/coarse/background location, FOREGROUND_SERVICE_LOCATION + DATA_SYNC, BLUETOOTH_SCAN/CONNECT, ANT/ANT_ADMIN (Garmin ANT+ sensors), ACTIVITY_RECOGNITION, RECORD_AUDIO, CAMERA, BILLING + CHECK_LICENSE, `com.asamm.locus.permission.SENSOR_ADAPTER`, POST_NOTIFICATIONS
- Features: usb.host, bluetooth(_le), nfc, wifi, gps/network location, microphone, camera
- Manifest intent filters (apktool-res/AndroidManifest.xml): VIEW/SEND for `.gpx`/`.kml`/`.kmz` path patterns + MIME types (`application/gpx`, `application/gpx+xml`, `application/kml`, `application/kml+xml`, `application/kmz`, `application/vnd.google-earth.kml+xml`, `application/vnd.google-earth.kmz`, `application/octet-stream`, `application/xml`, `application/zip`, …); custom schemes `locus-map`, `locus-actions`, `locus-wms`, `locus-ln` (link.locusmap.eu)

## Code layout (dex inventory — VERIFIED)

- 3 dex files, 26,085 classes total: classes.dex 10,543 / classes2.dex 10,980 / classes3.dex 4,562
- App code: `com/asamm/` 1,249 classes (incl. `com/asamm/locus/` 590); NO `menion/android/locus/` classes — package name is legacy only
- Map renderer: **Mapsforge** (`org/mapsforge/map/android/view/MapView`, `input/MapZoomControls` — only 2 classes keep the package name; the rest of the mapsforge lib is R8-repackaged into single-letter packages). Render themes in `assets/themes/mapsforgeV4/` (see below). **No MapLibre, no MBTiles: zero hits for "mbtiles"/"MBTiles" anywhere in smali or strings.**
- Native libs (config.armeabi_v7a split, 15 .so): `liblocusrust.so` (401 KB — Rust: elevation/HGT store + distance/path helpers only), `libmacore.so` (11 KB JNI shim: `createMapBitmapFull`, `prepareShaderData`, …), `libgeos.so`, `libproj.so`, `mod_spatialite.so` (13 MB), `libsqlite3.so` + `libsqliteJni.so`. All stripped.
- Offline routing: **BRouter** (`btools/router/*`, `com/asamm/brouterwrapper/*`); routing profiles bundled in `assets/brouter/*.brf` (Car-Eco/Fast/FastEco, Hiking-Alpine-SAC4, Hiking-Mountain-SAC3, River, Trekking-FCR-dry/Fast/LCR-dry/MTB-medium, Walking-SAC1-SHRP, Walking, Wheelchair) + `assets/brouter_ex/*.brf`
- Elevation: Rust `ElevationStore` (JNI `com/asamm/android/rust/ElevationStore`: `nativeOpen(path)`, `nativeElevations`, `nativeTilesToDownload`, `nativeWriteTile`, `nativeMarkSea`, `nativeClose`, `nativeReload`) over HGT tiles; strings show "HGT tile is not a square grid"
- R8-obfuscated: most app internals are single-letter packages (`a20`, `ae`, `b00`, `a10`, …); kept packages are `com/asamm/locus/*`, `com/asamm/android/library/*`, `com/asamm/brouterwrapper/*`

## Findings (behavioral spec — own words; class/method names + file paths only, NEVER decompiled source)

### LoMaps offline vector packs (B2/B7/B9)

- **Format is Mapsforge `.map`, NOT MBTiles.** LoMaps are Mapsforge-format vector files served by the Mapsforge renderer with V4 render themes. No MBTiles code exists in the app (verified: zero "mbtiles" hits in all smali + strings + dex class names).
- **Storage layout:** vector map files live under a `mapsVector/` directory (path-rewrite logic in `a20/n.smali` relocates stored paths under `mapsVector/` relative to the map root).
- **Per-map metadata model** (`com/asamm/locus/maps/sources/manager/MapSourceInfo`, serialized via `readObject`/`writeObject` with a custom binary stream `or0/b`/`or0/c`, **model version 8**): fields `loSource`, `loMapVer` (version), `loMapValid` (validity flag), `loAddressVer` (address-DB version), `loPoiVer` (POI version), `areaPrim`/`areaSec`/`areaReg` (coverage areas), `coverage`, `mapFormat`, `filePath`, `title`. Generic string-attribute getter `MapSourceInfo.c(String)`. UI reads `loMapValid` (`a20/o.smali`) and drives UI state from it — validity is a stored per-map flag, surfaced in UI. `loMapValid` is stored as the string "1"/"0" derived from a boolean on the map descriptor; `loMapVer` stores a version-enum name resolved from the map file itself; `areaPrim/Sec/Reg` are omitted when blank; the record also carries the file's canonical path, its size, and a per-layer list (`MapSourceLayerInfo`: name + id + index, sorted). (jadx single-class decompile of `MapSourceInfo`, 1 decompile error, read 7 Dec 2026 — behavior described here, no source pasted.)
- **Offline-first with online fallback:** pref `KEY_B_LOMAPS_ONLINE_AS_BACKUP` — "Use online LoMap automatically for areas with missing offline coverage". Out-of-coverage prompt: "The current area is not fully covered by the offline LoMaps. We recommend downloading the missing LoMaps for full offline coverage." (strings.xml: `offline_lomaps_out_of_coverage*`)
- **Versioning/obsolescence:** LoPoints from LoMaps older than 6/2025 are "deprecated offline LoPoints"; UI nudges to update downloaded LoMaps (`other_pois_hint_3/4`). Address DB: "Selected address database is obsolete or damaged. Update?" — damaged/obsolete data is a **warn + offer-update**, not a crash.
- **Map health monitoring:** `a10/b.smali` (map-content manager) has a `health_monitor` log channel (count/value/start) and logs "invalid existing map content: …" with coordinates when stored map content fails validation (`getNearestItems(…)` path) — validation failures are logged, not fatal.
- **Map viewport configs are versioned binary records too:** `com/asamm/locus/maps/core/MapConfig` (model version 1) carries tile size, pixel dimensions, a scale factor (default 1.0), a transform + viewport, and a list of tile quads; it has an explicit validity predicate (dimensions > 0, finite tile size, projection set, viewport + transform present) and a scale-compare with 1% tolerance. (jadx single-class decompile, 1 method `d()` failed to decompile — 667 instructions, type-inference error.)
- **Download behavior:** single-download mutex ("Another map is already being downloaded."); abort prompt: "Are you sure you want to abort the download and keep an unfinished map?" — partial downloads may be kept. Provider daily tile limit surfaced: "Download of this map is limited by its provider to %s map tiles per day." (`map_download_limit_X`). Interrupted-download string: "Downloading of %s was interrupted".
- **Integrity:** NO hash/checksum verification found — zero hits for sha256/md5/checksum in smali; no per-tile hash in any string. (Assumed: validation = `loMapValid` flag + Mapsforge file-header parse, not cryptographic. Untested: whether the store download verifies size.)
- **Raster offline maps are Locus's own SQL tile stores, not MBTiles:** download types `download_type_sql_cached` ("Temporary download for faster browsing of online maps"), `download_type_sql_personal` ("Creates a new offline map"), `download_type_sql_supplementary` ("Updates or supplements already downloaded map with additional map tiles. The same map type only."). Error: "%s cannot create or edit the map. Check the app working directory settings."

### KML/GPX import handling (A1–A7, A12)

- **Model is "Map Items", NOT import-into-DB:** `map_items_inner_desc1`: "Map items are autonomous files (KML/KMZ/GPX…) with maps, tracks or points that can be displayed in Locus without importing them." Files live in a 'Map Items' folder; the active set is persisted and restored at startup ("Restoring map items…", `init_reload_map_items`). Separate from the data-manager import path (`import_data`: "Add content from outside of Locus" into points/tracks DB).
- **GroundOverlay IS supported** (contrast Atlas A14 which drops it): string `kml_ground_overlay` = "Ground overlay"; `active_items_no_visible_no_desc`: "Activate some KML/KMZ files from Map items".
- **Failure surfacing (strings):** `file_not_have_data_for_import` = "Can't find any importable points or tracks in the file(s)"; `cannot_import_different_formats` = "Only files in the same format can be imported in a batch"; `for_import_store_it_on_card` = "Whoops! The import failed. Close the app and try to import again or save the file in the storage and import it from within the app." — failures are explicit user-facing messages, not silent.
- **Scale guard is a warning, not a cap:** `page_oom_solution_map_items*`: "Some KML/KMZ maps or other files stored in the 'Map Items' folder can be very large and may affect the app's performance." / "Do not display too many map items, or items that are too large" — no vertex cap found; the mitigation is guidance + a help page, not truncation.
- **KML parser location UNVERIFIED:** no KML parser class by name in the dex (only BRouter's `btools/router/FormatKml`/`FormatGpx` for routing output, plus MIME-type strings). The importer lives in R8-obfuscated packages and was not isolated in this pass — styles/NetworkLink/altitude/vertex-cap behavior could not be verified from the Java layer. The native Rust lib contains no KML/GPX strings. Status: **untested** for A1–A7 specifics (see §Verified list).

### Tile cache layout and quota/expiry (B9)

- **Online-map tile cache:** strings `cache_of_online_maps` ("Cache of online maps"), `cache_max_X_tiles` ("Max %s tiles"), `cache_timeout` / `cache_timeout_max` ("Maximum cache timeout"), `cache_timeout_set_X`. So the cache has BOTH a max-tiles quota AND a timeout/expiry setting. Referenced from `a20/y.smali` (`0x7f120212` = `cache_timeout`).
- **Cache destination is selectable:** pref `KEY_B_MAP_CACHE_TO_DATABASE` — cache tiles to DB (SQLite) vs files.
- **Per-map cache clearing:** `clear_online_map_cache` = "Clear temporary cache of selected map?" — cache is per-map and clearable individually; `clear_cache` = "Clear map cache".
- **Zoom reuse:** pref `KEY_B_MAP_TILES_REUSE_FOR_ZOOM` — tiles are reused across zoom levels (overzoom), and `KEY_B_MAP_TILES_ANIMATE_LOAD` animates tile loading; empty tiles get a fill color `DEFAULT_MAP_EMPTY_TILES_COLOR = #ECE8E5` (never blank/black).
- **Layout/quota numbers UNVERIFIED:** default max-tiles and default timeout values were not found in strings/defaults; the cache directory name and eviction order (LRU vs FIFO) were not isolated — the tile-store implementation sits in the obfuscated mapsforge core. Status: shape verified, numbers untested.

### Style layers and Z-order model (B5/C10/C11, G5)

- **Z-order is theme-owned, not call-site-owned.** The Mapsforge V4 render theme (`assets/themes/mapsforgeV4/base/theme.xml`, 14,326 lines, 4,733 `<rule>` elements, Apache-2.0 header "LOCUS INTERNAL THEME FOR LOMAPS, Copyright 2024 Asamm Software") declares drawing order via rule order + numeric `priority` attributes (observed values: 0, 1, 200, 209, 210, 211, 352, 354, 385, 389). Element types: 1,972 `<line>`, 585 `<pathText>`, 192 `<area>`, 134 `<caption>`, 39 `<symbol>`, 22 `<circle>`.
- **Toggleable theme layers:** `<stylemenu id="r4menu">` with `<layer>` entries (city, cycling_routes, mtb_trails, hiking_trails, via_ferrata, pistes_nordic, snowmobiles, car layers…) gating rule groups via `cat="base_car|base_city|base_summer|base_winter|base_topo"` — i.e. user-togglable overlay categories inside one theme, not separate style files. Separate POI theme variants exist (`theme_car.poi.xml`, `theme_city.poi.xml`, `theme_hike_bike.poi.xml`, `theme_ski.xml`, dark variants) plus a world theme (`theme_world.xml`, 94 rules, renderTheme v4).
- **No per-feature style model in the Java layer:** no `addLayerBelow`-style call sites exist (Locus has no MapLibre); layer order is entirely a property of the render theme + the mapsforge core. This is the strongest available precedent for Atlas G5 (own Z-order in one place): Locus owns it in the theme file.
- **Map-item line label placement:** prefs `PREF_MAP_ITEMS_LINE_ABOVE` (default 1) / `PREF_MAP_ITEMS_LINE_BELOW` (default 0) control label entries above/below auxiliary lines in route planner/measurement — a narrow label-placement control, not a general Z-order API.

### Heading / compass throttle (C15)

- **Sensor fusion, magnetic-field based:** `ae/b.smali` registers `SensorManager.getDefaultSensor(2)` = `TYPE_MAGNETIC_FIELD` with rate `2` = `SENSOR_DELAY_UI`, listener `eh/l` (class lives in classes.dex; smali tree for classes.dex is incomplete — see tooling notes — so the listener body was not read). No `TYPE_ROTATION_VECTOR`, no `SENSOR_DELAY_*` constants elsewhere; no `getRotationMatrix`/`getOrientation` calls in the decoded app smali (only ads SDK + ScaleView hits) — heading math lives in the obfuscated core or the missing classes.dex smali.
- **Compass UI is a dumb view:** `CompassView` (`com/asamm/locus/maps/gui/custom/CompassView`) only `onDraw` + `setMapContent`/`getMapContent` — it reads a rotation value off the map-content object, negates it, and applies it to the compass bitmap via a rotation matrix (plus an optional bearing text label); no throttle/deadband in the view, rotation is consumed raw from map-content state. `MapScreenView` contains no rotate/bearing/heading references. (jadx single-class decompile, clean, read 7 Dec 2026 — behavior described here, no source pasted.)
- **Deadband/throttle: UNVERIFIED** — no numeric deadband found in the decoded layer. Do not cite Locus as a 1° confirmation; the evidence is consistent with SENSOR_DELAY_UI + fusion, throttle unknown.
- **Headings without GPS:** pref `pref_map_items_headings_without_gps`: "Rotate and display 'heading line' and 'show view' even when GPS is not enabled".

### Offline routing

- **Present and offline, via BRouter.** Bundled profiles in `assets/brouter/*.brf` + `assets/brouter_ex/*.brf` (see code-layout section). Routing data = `.rd5` tiles named `[EW]\d+_[NS]\d+.rd5` (regex in `TileMissing`: `.*([EW]\d+_[NS]\d+).rd5.*`).
- **Typed routing-error taxonomy** (`com/asamm/brouterwrapper/service/model/*`): `TileMissing` (missing .rd5 tile, tile name parsed out of the BRouter message with regex `.*([EW]\d+_[NS]\d+).rd5.*` — the UI can name the exact missing tile, e.g. E12_N50), `StartEndNotFound`, `IslandDetected`, `InternalError`, `GeoJsonResponse` (`brouterMessage`, `httpStatus`, `loggingMessage`) — routing goes through a local HTTP-like service returning GeoJSON (missing-tile errors surface as HTTP 500 in the response model); failures are typed and surfaced, not generic. (jadx single-class decompile of `TileMissing`, clean, read 7 Dec 2026 — behavior described here, no source pasted.)
- **Routing-data downloader UI:** `brh_segments_map` = "Routing data downloader — Here you can view, download or update data for route planning or navigation."

### Corrupt / mismatched pack handling (B3/B4 posture)

- **Warn, don't crash — consistently.** Address DB obsolete/damaged → "Update?" prompt. Invalid stored map content → `health_monitor` log, map presumably skipped. Import failure → explicit "Whoops! The import failed…" message with a retry path. No crash-on-corrupt-pack evidence anywhere; no "app hangs on bad style" analogue (style is a theme file; a bad theme would fail theme parse — untested).
- **No metadata-range validation surfaced:** no `bounds`/`minzoom`/`maxzoom` strings or checks found for LoMaps (coverage is expressed as `areaPrim/Sec/Reg` + `coverage` in MapSourceInfo, not zoom bounds). Out-of-coverage is handled at runtime by the online-backup fallback, not by rejecting the pack.

## Tooling notes (affect what could be verified)

- apktool 3.0.3 full run was killed mid-resource-decode (VM memory pressure from concurrent REA workers); smali tree is PARTIAL: 11,269 .smali files vs 26,085 dex classes (classes.dex only 4,087/10,543 decoded). Findings drawn from smali are therefore biased toward classes2.dex (com/asamm code), which is largely present. A second apktool run with `-s` (no smali) completed and produced the manifest + resources used above.
- jadx 1.5.7 full-APK run OOM-killed (exit 137) after ~4 min; a foreground `--single-class` run against the whole APK was also OOM-killed. Per-dex single-class runs (classes2.dex only, `-Xmx800m`) in progress at time of writing — see `jadx-single2.log`; if they complete, MapSourceInfo/MapConfig/TileMissing/GeoJsonResponse/CompassView/StorageTar/MapItemsActivity/MapItemAction Java will be in `jadx-single/`.
- androguard 4.1.4 worked (APK-only parse; the `AnalyzeAPK` dx cross-ref path was too slow and was dropped).

## Verified / assumed / untested

**Verified (seen in decompiled output / APK contents):**
- APK identity: free `menion.android.locus` 4.37.1 (1229), SHA-256 `effd785f…2491f` (base APK), XAPK SHA-256 `af844bde…708b13`, source APKPure via apkeep 1.1.0; Pro package unobtainable from APKPure (empty version list); d.apkpure.com Cloudflare-403; vendor site Play-only
- Proprietary / all rights reserved (no LICENSE); ideas-only
- Manifest counts, permissions, main activity, KML/GPX/KMZ intent filters
- Mapsforge renderer + V4 themes (4,733 rules, priorities, stylemenu layers); no MBTiles anywhere; no MapLibre
- LoMaps = Mapsforge `.map` under `mapsVector/`; MapSourceInfo metadata keys incl. `loMapValid`
- Map-Items model (display-in-place, no import); GroundOverlay string present; explicit import-failure strings
- SQL tile-store download types (cached/personal/supplementary); cache max-tiles + timeout settings exist; per-map cache clear; tile reuse for zoom; empty-tile color
- BRouter offline routing, .brf profiles, .rd5 tiles, typed error taxonomy
- ElevationStore Rust JNI (HGT); sensor registration TYPE_MAGNETIC_FIELD @ SENSOR_DELAY_UI
- Warn-don't-crash posture for damaged/obsolete map data

**Assumed (consistent with evidence, not directly seen):**
- LoMaps validation = `loMapValid` flag + Mapsforge header parse, not cryptographic (no hash strings anywhere)
- Tile-cache eviction is per-map with LRU-ish behavior (shape only; eviction order not seen)
- KML import parses via obfuscated code (not isolated); Map-Items display path likely streams the file rather than loading it whole (inferred from "very large files may affect performance" warning, not verified)

**Untested / not verified:**
- KML specifics: styles/styleUrl, altitude handling, NetworkLink, vertex caps, failure taxonomy beyond the three strings (A1–A7, A12 detail)
- Tile-cache defaults (max tiles, timeout value), cache dir layout, eviction order, quota-exhaustion surfacing (B9 numbers)
- Heading deadband/throttle value (C15 number); rotation-vector vs fusion internals (listener class in undecoded classes.dex smali)
- LoMaps download integrity (hash? size check?), corrupt-pack UI flow end-to-end, theme-parse failure behavior
- Any runtime/device behavior (no install, no run)
