# Organic Maps — REA first pass (Atlas)

- **Date read:** 7 Dec 2026
- **Source:** `https://github.com/organicmaps/organicmaps.git`, shallow clone at `~/workspace/atlas-rea/src/organicmaps`
- **HEAD read:** `389c466cf6c90d229cf2256b011a822fe6f36cee` — "Release notes 2026.12.02", commit date 2026-12-05 01:56:03 +0300
- **Live check (gh api, 7 Dec 2026):** last push `2026-12-07T13:00:21Z`, latest release `2026.12.02-5-android` (2 Dec 2026), 16,257 stars. (Push date is newer than the HEAD commit date; the shallow clone's HEAD is the newest commit on master at clone time.)
- **License:** Apache 2.0 (`LICENSE`, verified: "Apache License / Version 2.0, January 2004").
- **Atlas baseline compared against:** main `a937bd2` (6 Dec 2026), audit `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md` (head `ec1b005`).
- **Method:** read-only. No code copied into any repo, nothing built, Atlas repo untouched. All paths below are relative to the Organic Maps repo root unless marked `Atlas:`.

## Architecture caveat (read first)

Organic Maps does **not** use MapLibre and does **not** use MBTiles. Its renderer is a custom C++ engine ("drape", OpenGL/Vulkan/Metal) and its offline maps are proprietary indexed `.mwm` country files plus `.twm` terrain blocks. That makes OM a *pattern* source, not a drop-in reference: several Atlas findings have no OM analogue because the failure mode cannot occur in OM's architecture (notably B5/C10 source-layer hardcoding — OM has no `source-layer` concept anywhere; grep for `source-layer` across `data/styles` and `libs/` returns zero hits). Where a finding has no OM analogue, that is stated explicitly below rather than forced.

## License rules (apply to every pattern below)

Apache 2.0 is the most permissive license in the REA set, but **no OM code was pasted into Atlas and none should be lifted verbatim**. For each pattern I state whether it is a *generic pattern* (an idea, safe to re-implement from the description) or an *implementation detail* (needs a clean-room rewrite from the idea, keeping the Apache notice/attribution if any OM-derived text or structure is adapted). Short snippets (a few lines) are quoted only as evidence, never whole functions.

## Atlas-side status note (verified this session, affects how to read the mappings)

Atlas main `a937bd2` has **already fixed** several audit findings since the audited head `ec1b005`. Verified by grep in `apps/atlas-android/atlas-sdk/src/main/java/com/sovereignatlas/atlas/geo/gis/`:

- A1: altitude now carried as `elevation_m` `RenderProperty.Number` (`KmlStreamingParser.kt:28,155-156`).
- A3: `<SchemaData>/<SimpleData>` now parsed (`KmlStreamingParser.kt:659-664`).
- A4: `sawNetworkLink` detected, explicit error at `:178-186`.
- A5: `truncated`/`skippedVertices`/`skippedPlacemarks` accounting (`:75-77,191-200`).
- A6/A7: GeoJSON expands MultiPoint/MultiLineString/GeometryCollection and enforces a per-feature budget (`GeoJsonParser.kt:33,176-177,211-228`).
- A10/A14/A17: point-drop counting, unsupported-element notices, bad-inner-ring tolerance.

So for A1/A3/A4/A5/A6/A7 the OM patterns below are **confirmations / hardening references**, not new gaps. The live Atlas gaps OM speaks to most directly are **A2 (KML styles — OM has the richest model in the set), A8 (ring normalization), A12 (import-failure surfacing), and the C/D tracks**.

---

## 1. KML import + bookmarks

Parser: SAX-style streaming XML (`libs/coding/parse_xml.hpp:42,68` — `kBufferSize = 16 * 1024`, `ParseXML` reads 16 KB chunks; the whole file is never in memory for KML), dispatching into `KmlParser` (`libs/kml/serdes.cpp:725+`). Import entry: `LoadKmlFile` / `LoadKmlData` (`libs/map/bookmark_helpers.cpp:390,484`). Bookmarks persist as `.kml` files in the bookmarks dir plus a binary `.kmb` cache format; loaded async at startup (`libs/map/bookmark_manager.cpp:2098-2120`).

### 1.1 Altitude — KEPT, with altitude-mode awareness (maps to A1; Atlas already fixed)

- Track/line coordinates: `ParsePointWithAltitude` (`libs/kml/serdes.cpp:690-697`) keeps the third tuple value as `geometry::Altitude`; `ParseLineString` (`:840-857`) stores it per point. Polygon rings: `ParseAreaRing` (`:797-826`) parses the third value into `AreaPoint.m_altitude` (`libs/kml/area_data.hpp:16`).
- Polygon `altitudeMode` / `gx:altitudeMode` is retained (`serdes.cpp:1248-1252`) and round-tripped on save (`:642-648`); a flag records whether polygon altitude is WGS84 (`area_data.hpp:56-57`, `m_altitudeIsWgs84`).
- GeoJSON: track Z kept (`libs/kml/serdes_geojson.cpp:191-213`, `ToAltitude(*c[2])`); polygon Z kept (`:270-287`); **Point bookmarks drop Z** — `BookmarkData.m_point` is a 2-D `m2::PointD` (`libs/kml/types.hpp:386`), with no altitude field on the bookmark type.
- **Generic pattern:** keep altitude as a first-class per-point value in the geometry model (not a property bag), and keep `altitudeMode` as metadata that conditions interpretation. **Implementation detail:** OM's `geometry::Altitude` fixed-point type and `ToAltitude` clamping (`libs/kml/serdes_common.cpp:115-118`) are OM-internal; Atlas's `elevation_m` property approach already achieves the same outcome — no change needed beyond confirming parity.

### 1.2 Styles — FULLY parsed: Style/StyleMap/styleUrl/LineStyle/PolyStyle/IconStyle (maps to A2; Atlas still open)

This is the richest OM pattern in this pass. OM resolves styles in two passes:

- **Document-level `<Style id>`** definitions are collected into lookup tables on `Pop(kStyle)` (`serdes.cpp:1158-1167`): `m_areaStyles[id]`, `m_styleUrl2Color[id]`, `m_styleUrl2IconColor[id]`, `m_styleUrl2Width[id]`.
- **`<StyleMap>` aliases** are resolved to their `normal` target (`serdes.cpp:1463-1476`, `m_mapStyle2Style`), including inside `<styleUrl>` handling (`:1394-1441`), which resolves the alias first and then extracts (a) a predefined bookmark color, (b) a custom `IconStyle` color, (c) a track line color — independently.
- **Inline placemark styles:** `LineStyle` color/width (`:1442-1461`, width clamped to `kMaxLineWidth` at `:1456`), `PolyStyle` fill color + fill/outline flags (`:1255-1271`), `IconStyle` color (`:1463+` region, document-level and inline both land there).
- **Polygon styles deferred:** placemark polygon style references are queued as `m_pendingAreaStyles` and resolved *after* the whole document parses (`ResolveAreaStyles`, `serdes.cpp:773-795`), walking the StyleMap alias chain with a visited-set to avoid cycles. Inline styles apply on top (`m_inlineAreaStyle`).
- **Fallbacks are explicit, not silent:** missing/transparent track color falls back to `kDefaultTrackColor` (`:1186-1190`); a colorless pin is coerced to the default preset (comment at `:98-99`); line width defaults to `kDefaultTrackWidth`.
- On save, OM writes styles back out (`SaveBookmarkData` `:390-425` writes `<styleUrl>`; `:556-558` writes track `<Style><LineStyle>`; `:618-625` writes polygon `<Style>` with LineStyle+PolyStyle), so styles round-trip.
- **Generic pattern:** two-phase style resolution (collect definitions → resolve references, with alias-chain walking and cycle guard), per-feature style storage (color/width/fill as data on the feature, not a global default), and explicit documented fallbacks. **Implementation detail:** OM's preset-color enum and `mwm:` style ids are OM-specific; Atlas needs its own style model (decision G1 in the audit) — the *shape* (lookup tables + deferred resolution + fallback) is the liftable idea, the tables themselves are not.

### 1.3 ExtendedData / SchemaData — only OM's own namespace is kept (maps to A3; Atlas already fixed, OM is *narrower*)

- OM keeps `mwm:`-namespaced ExtendedData properties (`mwm:properties` with a `key` attribute → `m_properties` map, `serdes.cpp:1584-1593`, and category-level `:1358-1362`), plus typed `mwm:` fields (name/description per language, author, rating, featureTypes, minZoom, routerType, stops).
- **Generic `<Data name="…"><value>` and `<SchemaData>/<SimpleData>` have no handler anywhere in OM** — grep for `SimpleData|SchemaData` across `libs/`, `android/`, `iphone/` returns zero hits outside tests. OM drops them exactly as Atlas did at audit time.
- **Implication for Atlas:** Atlas main already goes *further* than OM here (it now parses SimpleData). OM is not a reference for A3; the Atlas fix stands on its own. (Generic pattern worth noting anyway: namespaced, typed ExtendedData with a generic string-map fallback — `m_properties` — is a sound shape; OM just scopes the generic map to its own namespace.)

### 1.4 NetworkLink — written for sharing, never parsed (maps to A4; Atlas already fixed)

- OM **generates** `<NetworkLink>` when sharing a bookmark list (`libs/map/bookmark_manager.cpp:157-161` — writes `<NetworkLink><name>…<Link><href>…`).
- There is **no NetworkLink handler in the KML parser** — no `NetworkLink`/`Link`/`href` read in `serdes.cpp` (grep confirms). A NetworkLink-only file parses as a valid, empty `FileData`.
- **But OM never surfaces this as a silent 0-feature success:** the import path gates on content — `LoadBookmarkRoutine` (`bookmark_manager.cpp:2148-2204`) only saves/loads when `kmlData && kmlData->HasContent()` (`:2193`), and reports `NotifyAboutFile(!collection->empty(), …)` (`:2204`); `FileData::HasContent()` is "any bookmarks, tracks, or areas" (`libs/kml/types.hpp:624`). A content-less file therefore ends in the import-failed branch.
- **Generic pattern:** gate import success on *content produced*, not on *parse succeeded* — the exact fix Atlas already applied (explicit NetworkLink error). OM's version of it is coarser (a generic failure dialog rather than a NetworkLink-specific message); Atlas's specific error is better.

### 1.5 Vertex caps / truncation — NO cap in the KML path; loss is counted, not silent (maps to A5; Atlas already fixed, OM differs)

- **No vertex/point cap exists in OM's KML or GeoJSON parse paths** (grep for `kMax*Points`/`MAX_TRACK`/coordinate caps in `libs/kml/` and `libs/map/` finds nothing applicable). `ParseLineString` (`serdes.cpp:840-857`) tokenizes the whole coordinate string and keeps every parseable point; `ParseAreaRing` likewise.
- What OM *does* count: unparseable `gx:coord` points are recorded in `m_skippedTrackCoordinates` (`serdes.cpp:1203-1208`) and timestamps are realigned around them (`FinishTrackSection`, `:1023-1051`); unsupported `mwm:compilation` subtrees are skipped whole and counted (`Push`, `:935-943`, `++m_droppedCompilations`), then logged once after parse (`libs/kml/serdes.hpp:208-211`: `LOG(LWARNING, ("Ignored", count, "unsupported collections in a KML file"))`).
- Invalid polygons are dropped with a warning (`Pop(kPlacemark)`, `serdes.cpp:1061-1067`: `LOG(LWARNING, ("Ignoring invalid KML polygon", …))`).
- **Generic pattern:** count what you drop and log it in one place at the end of the parse; never let a partial result masquerade as complete. **Atlas note:** Atlas's 100k cap is a deliberate DoS guard OM lacks; the OM lesson is only about *signalling*, which Atlas has now implemented (`truncated` flag). OM offers no cap design to copy — and its unbounded line parse is a shape Atlas should *not* imitate for untrusted files.

### 1.6 GeoJSON — whole file in memory; GeometryCollection/MultiPoint dropped with a log (maps to A6/A7; Atlas already fixed, OM is *narrower*)

- GeoJSON loads the whole file into a string first (`libs/map/bookmark_helpers.cpp:503-507`: `reader.ReadAsString(content)` → `GeoJsonReader::Deserialize`), then parses with glaze into a `glz::generic` tree (`libs/kml/serdes_geojson.cpp:348+`). Same whole-file shape as Atlas A7 — OM has no streaming GeoJSON either.
- Geometry types are a closed variant (`libs/kml/serdes_geojson.hpp:74-76`): Point, LineString, MultiLineString, Polygon, MultiPolygon, Unknown. **There is no GeometryCollection and no MultiPoint** — both fall into `GeoJsonGeometryUnknown` and are logged-and-dropped (`serdes_geojson.cpp:499-501`: `LOG(LWARNING, ("GeoJson contains unsupported geometry type:", …))`). MultiLineString *is* expanded into multiple lines of one track (`:545-575`).
- GeoJSON properties: per-feature `stroke`/`fill`/`fill-opacity`/`stroke-width` style keys are read into track/area styles (`ReadAreaStyle`, `serdes_geojson.cpp:289+`; track `stroke` at `:520-526`); nested `_umap_options` objects are preserved as a JSON string property (`:490-492`, `:530-542`).
- **Implication:** Atlas main now exceeds OM on A6/A7 (it expands GeometryCollection and budgets per feature). OM's only liftable idea here is the *closed-variant + Unknown-with-log* shape, which makes "dropped geometry" greppable rather than silent.

### 1.7 Ring validity — normalized, degenerate rings dropped (maps to A8)

- `NormalizeAreaGeometry` (`libs/kml/area_data.cpp:115-137`): validates every point; normalizes winding (outer CCW, holes CW); drops empty holes and empty polygons; returns false → whole polygon dropped with a warning.
- `NormalizeRing` (`area_data.cpp:71-113`): removes consecutive duplicate vertices, A-B-A spikes, and the closing vertex; unifies a closing vertex whose altitude differs (logs a warning, keeps the first height); **drops rings with <3 points or that are collinear**; reverses winding only when the sign is unambiguous.
- **Generic pattern:** normalize-then-validate at parse time (dedupe → de-spike → min-size → winding), with a warning on the lossy steps. Atlas's `ensureClosed` + a winding rule would be the corresponding shape; OM's exact dedupe/spike logic is an implementation detail.

### 1.8 GroundOverlay / TimeSpan — dropped, no notice (maps to A14; Atlas already fixed with notices)

- Zero hits for `GroundOverlay`/`PhotoOverlay` in `libs/kml/` — OM silently drops them, same as Atlas at audit time. Atlas main now counts them as import notices, which is strictly better. No OM pattern to copy.

### 1.9 Import-failure surfacing — explicit listener chain ending in a dialog (maps to A12)

- User-initiated import: `BookmarkManager.importBookmarksFile` (`android/sdk/src/main/java/app/organicmaps/sdk/bookmarks/data/BookmarkManager.java:463-496`) distinguishes three outcomes on the UI thread — unsupported type → `onBookmarksFileUnsupported(uri)` (`:474`), download failure → `onBookmarksFileDownloadFailed(uri, error)` (`:491`), and parse/content failure → JNI callback `onBookmarksFileLoaded(success=false, …)` (`:171-191`) → `onBookmarksFileImportFailed()`.
- `MwmActivity` shows a non-dismissable-by-accident dialog for each (`MwmActivity.java:2016-2031` unsupported/download-failed with a "report a bug" action; `:2056-2067` import-failed; success is a snackbar at `:2050-2054`).
- Startup load is different by design: corrupt bookmark files in the bookmarks dir are skipped with only a log (`LoadKmlFile`, `bookmark_helpers.cpp:390-405`; `LoadBookmarks` loop, `bookmark_manager.cpp:2074-2095` — `if (kmlData == nullptr) continue;`).
- **Generic pattern:** separate the failure taxonomy (unsupported type / transport failure / parse-or-empty failure) and surface each through one listener interface, with success/failure asymmetry handled at the call site. Atlas's A12 fix should mirror this three-way split rather than a single generic error string.

---

## 2. Offline vector map storage + style layers

### 2.1 Storage: one indexed store per country, hash-verified, broken files tolerated (maps to B3/B7/B10/B13/B14)

- **No MBTiles anywhere** (repo-wide grep for `mbtiles|MBTiles` returns zero hits). Offline maps are `.mwm` country files (a single indexed binary store per country/region, listed in `data/countries.json`), stored under `platform::WritableDir` (`libs/storage/storage.hpp:346,404-411`); terrain is separate `.twm` blocks.
- **Download integrity:** on completion, the file's Blake3 hash is verified against the hash from the country index before the download counts as complete (`libs/storage/storage.cpp:1792-1811`; a second check at `:901-947`). Failure is `DownloadStatus::FailedIntegrityCheck`. Partial/interrupted downloads are resumed, not trusted — this is the B7 antidote in OM form.
- **Broken local files tolerated at startup:** `Framework::RegisterAllMaps()` (`libs/map/framework.cpp:709-737`) registers every local map, and a failed registration is logged/skipped rather than fatal — the app still starts and bookmarks remain exportable (stated as policy in `AGENTS.md`, "Error handling policy"). Terrain is registered separately through a single owner (`m_terrainProvider.RegisterBlock(file)`).
- **Versioning/overlap:** `Storage` resolves overlaps and versions of installed maps/terrain; outdated countries are surfaced, not silently used.
- **Generic pattern:** verify-then-commit on download (hash from a signed index, computed off the UI thread), and make map registration fail-open per file at startup. **Implementation detail:** `.mwm` itself, Blake3-over-whole-file, and the country-tree index are OM-specific; Atlas's MBTiles equivalent is per-pack `metadata` validation + per-tile hashing, which is the same idea in Atlas's own terms.

### 2.2 Styles: compiled MapCSS, no source-layer indirection (maps to B5/C10)

- Styles are authored as MapCSS (`data/styles/default|outdoors|vehicle/{light,dark}/`, e.g. `style.mapcss` imports `Basemap.mapcss`, `Roads.mapcss`, `Icons.mapcss`) and **compiled at build time** into binary `drules_*.bin` (`data/drules_default.bin`, etc.) by the kothic toolchain (`tools/unix/generate_styles.sh`). There is no runtime style JSON and no `source-layer` lookup: rules are keyed to OSM *classificator types* in the single `.mwm` store, so the "style names a layer the pack doesn't have" failure mode cannot occur.
- **Generic pattern (the liftable idea):** derive the style's layer list from the *same source of truth as the data* at build/generation time, so a mismatch is a build error, not a runtime blank map. For Atlas that means generating vector style layers from the pack's `vector_layers` metadata (which the audit already proposes as the B5 fix) — OM is evidence the pattern works at scale, not a code source.

### 2.3 Z-order: a fixed enumerated depth-layer order, not ad-hoc insertion (maps to C5/C11)

- `DepthLayer` enum (`libs/drape_frontend/render_state_extension.hpp:12-30`), in draw order:
  `GeometryLayer(0), Geometry3dLayer, UserLineLayer, MwmBorderLayer, OverlayLayer, TransitSchemeLayer, UserMarkLayer, RoutingBottomMarkLayer, RoutingMarkLayer, SearchMarkLayer, GuiLayer`, plus `SelectedUserLineLayer` (drawn right after `UserLineLayer`) and `UserAreaLayer` (drawn *under* `UserLineLayer` — see the comments on the enum).
- Consequences that map directly onto Atlas findings:
  - User marks/bookmarks (`UserMarkLayer`) always draw **above** base geometry and **above** user lines/areas; search marks and the GUI sit above those. There is no call site that can accidentally insert a raster above the markers — the order is a property of the *layer*, not of insertion order.
  - Track shapes get an explicit numeric depth bump relative to the top layer (`libs/drape_frontend/user_mark_shapes.cpp:136`: `params.m_depth = topLayer.m_depth + 2.0f * kTrackShapeDepthOffset`, offset `1.0f` at `:92`; `:166` adds one offset for a second pass).
  - Terrain hillshade is a renderer shape (`TerrainShadeShape`, `libs/drape_frontend/terrain_shade_shape.hpp`), built in `rule_drawer.cpp:634` — a single owner inside the render pipeline, not a style-layer install (contrast Atlas C3's double-DEM install).
- **Generic pattern:** encode Z-order as a single ordered enum owned by the renderer, with per-shape depth offsets *within* a layer; never let individual `addLayer` call sites decide stacking. **Implementation detail:** the enum values and the drape render-group machinery are OM-internal; Atlas's equivalent is a fixed install order + one documented layer table in `MapStyleSync`/`AtlasLayerInstaller`.

### 2.4 Glyphs and sprites: shipped as build-time assets, runtime fallback (maps to B6/C2)

- **Fonts are real shipped files:** `data/fonts/*.ttf` (Noto family, DejaVu, etc.), packaged in the APK **uncompressed** so FreeType can mmap them on demand (`android/app/build.gradle:193-199` comment: ".ttf fonts (read on demand by FreeType) need in-place random access").
- `GlyphManager` (`libs/drape/glyph_manager.hpp:63-87`) shapes text with FreeType, packs SDF glyphs at runtime, and has explicit fallback: a CJK fallback chain per script (`libs/drape/glyph_manager.cpp:303-314`, falls back to face 0 with a warning), and `FT_Load_Glyph` failure returns null so the caller emits zero-bearing fallback metrics (`:544` comment).
- **Symbols/sprites are generated at build time** from `data/symbols` + `data/symbols-svg` into density buckets (`6plus/default/hdpi/mdpi/xhdpi/xxhdpi/xxxhdpi`) by `tools/unix/generate_symbols.sh` (invoked from `generate_styles.sh`); missing-symbol handling goes through the style reader's resource readers (`libs/drape/symbols_texture.cpp:133-146`).
- **Text handles wait for glyphs:** `libs/drape_frontend/text_handle.cpp:54` — `m_glyphsReady = m_textureManager->AreGlyphsReady(m_glyphs)` — labels are deferred until their glyphs exist rather than rendering blank.
- **Generic pattern:** ship glyphs/sprites as versioned build artifacts (never a runtime URL that can 404), keep a per-script font fallback chain, and defer label drawing until glyphs are ready. This is the direct answer to Atlas B6/C2; the concrete artifact (SDF PBF glyphs + sprite sheet, generated at build time) is the same shape OM uses, just in MapLibre's format instead of OM's.

---

## 3. Lifecycle / rotation / failure handling

### 3.1 Rotation: the launcher activity opts out of recreation; the map activity recreates but the map doesn't (maps to C8)

- `SplashActivity` (the startup gate) declares `android:configChanges="orientation|screenSize|smallestScreenSize|density|screenLayout|uiMode|keyboard|keyboardHidden|navigation"` (`android/app/src/main/AndroidManifest.xml:89-93`, comment: "Allows for config and orientation change without killing/restarting main activity").
- `MwmActivity` (the map screen) declares only `android:configChanges="uiMode"` (`:427-430`) — **rotation does recreate it**. It survives because map state does not live in the Activity:
  - The native `Framework` is a process-lifetime singleton (`android/sdk/src/main/cpp/app/organicmaps/sdk/Framework.cpp:72`: `CheckedPtr<android::Framework> g_framework`), initialized exactly once (`OrganicMaps.java:256-275`, `initNativeFramework` guarded by `mFrameworkInitialized`).
  - The map surface/controller is a lifecycle observer re-attached on recreation (`MwmActivity.java:653-655`: `mMapController = new MapController(findViewById(R.id.map), …); getLifecycle().addObserver(mMapController)`).
  - `onSaveInstanceState` (`MwmActivity.java:960-977`) saves **only UI state** — search sheet state/query, routing state, dialog flags. Camera position, selection, and viewport are *not* in the bundle; they live in the native drape engine and are simply still there after recreation.
- **Generic pattern:** keep map/camera state in a process-scoped owner that outlives the Activity, and save only UI chrome in the instance-state bundle. Atlas (Compose + MapLibre `MapView`) can mirror this by holding camera/selection in a ViewModel/service-scoped holder and forwarding only UI state through `onSaveInstanceState` — the opposite of Atlas's current C8 shape, where everything is lost.

### 3.2 Style-load failure: corrupt overrides fall back to the bundled style, never hang (maps to C1/C6)

- OM has no runtime style fetch to fail: the drawing rules are compiled into the APK. A *user/designer override* in `WritableDir/styles/` is attempted first, and any failure falls back to the bundled file with a warning (`libs/indexer/drawing_rules.cpp:306-330`: "a stale/truncated override must not crash the release app"; foreign format → `LOG(LWARNING, ("Ignoring a drules override with a foreign format; using the bundled file."))`; corrupt → same with the exception message). The decoder traps structurally broken bodies with a debug-only assert so designers catch it while building.
- **Startup failure is a dialog, never a hang:** `SplashActivity.init()` catches `IOException` from core init and shows a fatal-error dialog with a bug-report action (`SplashActivity.java:120-142`). Map readiness is a gate (`OrganicMaps.java:261-266`, `mMapsReadiness.complete()`), not an unbounded wait with no error path.
- **Generic pattern:** every style/map load path needs (a) a fallback artifact that is guaranteed present, (b) a failure signal that reaches the UI, and (c) no path where the splash/loading state can persist forever. Atlas's C1/C6 fix (declare the DEM source inline + a failure listener + a splash timeout) is the MapLibre-shaped version of exactly this.

### 3.3 Low-memory / lifecycle forwards (maps to C12)

- OM's `MapController` is a `LifecycleObserver` (`MwmActivity.java:655`) and the native side has explicit `onLowMemory` handling through the framework/platform layer (OM's `Framework`/`Map` forward the standard Android lifecycle to the drape engine). Not deeply verified in this pass — see "Could not verify".

---

## 4. Compass / heading (maps to C15)

- Sensor: `TYPE_ROTATION_VECTOR`, falling back to `TYPE_GEOMAGNETIC_ROTATION_VECTOR` when absent (`android/sdk/src/main/java/app/organicmaps/sdk/location/SensorHelper.java:130-144`), registered at **`SENSOR_DELAY_UI`** (`:144`) — the same rate Atlas uses.
- **The throttling is a 1° deadband in the native layer, not in the sensor registration:**
  `android/sdk/src/main/cpp/app/organicmaps/sdk/Framework.cpp:145-155`:
  ```cpp
  static double const COMPASS_THRESHOLD = math::DegToRad(1.0);
  /// @todo Do not emit compass bearing too often.
  /// Need to make more experiments in future.
  if (forceRedraw || fabs(ang::GetShortestDistance(m_lastCompass, info.m_bearing)) >= COMPASS_THRESHOLD)
  ```
  Only changes ≥1° (shortest angular distance, so the 359°→0° wrap is handled) reach the renderer. The TODO is candid: OM has **no time-based throttle** either — the deadband is the whole mechanism.
- Heading-up rotation applies **only in `FollowAndRotate` mode** and is animated, not a raw camera jump (`libs/drape_frontend/my_position_controller.cpp:534-549`: `if (m_isPositionAssigned && m_mode == location::FollowAndRotate && !AlmostCurrentAzimut(…)) { AnimateArrow(…); m_isDirtyViewport = true; }`). It also yields to GPS bearing while a recent GPS fix exists (`:542-543`, `kGpsBearingLifetimeSec`) and is suppressed while the arrow is glued in routing (`:537-538`).
- Unreliable sensor data is dropped before it reaches the deadband (`SensorHelper.java:60-66`: `SENSOR_STATUS_UNRELIABLE` → return; accuracy drops surface calibration prompts instead).
- **Generic pattern:** deadband on shortest angular distance at the native/framework boundary (1° is OM's tuned value), applied *after* accuracy gating, with heading-up rotation confined to one explicit follow mode and animated. **Implementation detail:** the exact 1° value and the `AnimateArrow` easing are OM tuning; Atlas can adopt the deadband shape directly (a one-line change in spirit: ignore deltas under ~0.5–1° before calling `rotateMap`).

---

## 5. Release + lightweight packaging (maps to D1–D7)

- **SDK levels (single source of truth in `android/gradle.properties:1-4`):** `propMinSdkVersion=21`, `propTargetSdkVersion=36`, `propCompileSdkVersion=37`, `propNdkVersion=29.0.14206865`. Applied via a shared script (`android/groovy/common-config.gradle:5-12`). Target 36 already satisfies the Play API-36 floor that Atlas D1 is blocked on.
- **16 KB page size:** no explicit `-Wl,-z,max-page-size` flag was found anywhere in the repo (grep across `android/`, `tools/`, CMake files returns nothing). NDK 29 is pinned; NDK r28+ defaults native code to 16 KB page alignment, so OM gets it from the toolchain rather than a flag. **Not verified as a deliberate policy** — see "Could not verify".
- **R8/minify:** `release` and `beta` build types both set `minifyEnabled true` + `shrinkResources = true` with `proguard-android-optimize.txt` + `proguard-rules.pro` (`android/app/build.gradle:146-164`). Per `android/AGENTS.md`, ProGuard **obfuscation is disabled** (`-dontobfuscate`), line numbers preserved — a deliberate debuggability trade-off, not an omission.
- **Versioning — the D4 antidote, and the cleanest pattern in this pass:** one script, `tools/unix/version.sh`, derives everything from git history. `android_name` = `<date>-<count>` (date of the last commit, count of that day's commits); `android_code` = `YYMMDDCC` (with the Play `versionCode` ceiling documented in the script comments). The Gradle build calls it at configuration time (`android/build.gradle:31-39`), and the same script serves iOS (`ios_version`/`ios_build`), Qt, and Windows. There is exactly one version source; every artifact name embeds it (`app/build.gradle:66-77,91-112`, including per-flavor suffixes and a Huawei `versionCode` base offset).
- **APK size:** per-ABI splits (`android/app/build.gradle:124-130`: `x86`, `armeabi-v7a`, `arm64-v8a`, `x86_64`, plus a universal APK) with the ABI selected by a Gradle property (`-Parm64` default, `android/sdk/build.gradle:55-70`); fonts and `.mwm` assets are stored **uncompressed** in the APK for mmap random access rather than compressed-and-inflated (`app/build.gradle:193-199`).
- **Release evidence:** the release workflow publishes a SHA-256 alongside the APK (`.github/workflows/android-release.yaml:223-227`: `sha256sum … > ….apk.sha256sum`, uploaded as an artifact and echoed in the release notes). CI has separate `android-release.yaml`, `android-release-metadata.yaml`, and `android-check.yaml` workflows.
- **Generic patterns:** (1) version derived from the VCS at build time, in exactly one script, consumed by every platform; (2) minify+shrink in every non-debug build type, with obfuscation as an explicit separate decision; (3) publish a checksum manifest with every release artifact. **Implementation detail:** the `YYMMDDCC` encoding and the date+count scheme are OM's; Atlas needs a SemVer/tag-derived scheme per its D4 fix, but the *one-script* shape is directly portable.

---

## What I could NOT verify

- **MapLibre equivalents:** OM does not use MapLibre, MBTiles, or runtime style JSON, so B1/C7 (gzip header on loopback PBF), B2 (two pack directories), B4 (zoom-range enforcement), B8 (`.png` vs `.pbf` tile URLs), B9 (tile quota), C4 (base swap stripping vector layers), C5 (`addLayerBelow` non-painting layers), C13 (double `applyBaseSource`), C14 (pitch drop), C16–C18, C20–C24, and D5/D6 have **no OM analogue**. Nothing in this pass speaks to them.
- **16 KB alignment as a deliberate policy:** NDK 29 is pinned but no explicit page-size flag, linker setting, or CI `zipalign -c -P 16` check was found. OM likely inherits 16 KB support from NDK r28+ defaults; that is an inference, not a verified fact.
- **Device behavior:** no build, no device run, no emulator. All claims are from source reads. In particular I did not verify: whether OM's 1° compass deadband feels smooth on a real device, whether the `SplashActivity` config-changes path behaves on foldables, or the actual APK size / download size of the current release.
- **`onLowMemory` forwarding (C12):** I confirmed the `MapController` lifecycle-observer shape but did not trace the full `onLowMemory` path through the JNI/drape layers in this pass.
- **Glyph fallback rendering:** I verified the fallback *metrics* path and the `AreGlyphsReady` gate, but did not trace what the user sees for a glyph missing from every font (tofu box vs blank) in the drape text path.
- **KML import of very large files:** OM has no vertex cap, so there is no truncation behavior to verify; memory behavior on a multi-hundred-MB KML was not tested (and should not be assumed safe — the SAX parser streams the XML, but each parsed track line is materialized whole in `ParseLineString`).
- **License header hygiene in the clone:** the `LICENSE` file was verified as Apache 2.0, but per-file license headers were not audited.

## Headline findings (for the parent agent)

1. **KML styles (A2) is the highest-value OM pattern:** two-phase resolution (collect `<Style>`/`<StyleMap>` into lookup tables, resolve `<styleUrl>` with alias-chain walking and cycle guard, deferred polygon-style resolution), per-feature color/width/fill storage, and explicit fallbacks. Atlas has no style model yet (needs G1); OM shows the shape that works.
2. **Altitude (A1):** OM keeps it as a first-class per-point value with `altitudeMode` metadata — Atlas's `elevation_m` property already matches; no change needed.
3. **Failure surfacing (A12/C1/C6):** OM never lets a failed import or a bad style override hang or silently succeed — three-way import failure taxonomy ending in dialogs, drules override falling back to the bundled style, fatal startup errors as dialogs with bug-report actions. Atlas's C1/C6 fix should copy this *shape* (fallback artifact + failure listener + no unbounded wait).
4. **Z-order (C5/C11):** OM encodes stacking as a single ordered `DepthLayer` enum owned by the renderer, with user marks guaranteed above base geometry and areas below lines. Atlas's ad-hoc `addLayer`/`addLayerBelow` call sites are the exact anti-pattern.
5. **Compass (C15):** same `SENSOR_DELAY_UI` rate as Atlas, but a **1° shortest-angular-distance deadband** in the native layer (`Framework.cpp:147-153`), heading-up confined to `FollowAndRotate` mode and animated. The deadband is a one-line-shaped fix for Atlas.
6. **Release (D1–D4):** targetSdk 36 / compileSdk 37 / NDK 29 already; R8+shrink in release/beta with obfuscation deliberately off; **versioning from one script** (`tools/unix/version.sh`, git-date + daily count) consumed by every platform; SHA-256 published with every release APK.
7. **Where OM is narrower than Atlas main:** OM drops generic `<Data>`/`<SchemaData>` entirely, never parses `<NetworkLink>`, drops GeometryCollection/MultiPoint in GeoJSON, loads GeoJSON whole-file, and has no vertex cap. Atlas main `a937bd2` already exceeds OM on A1/A3/A4/A5/A6/A7 — those OM patterns are confirmations, not gaps to chase.
