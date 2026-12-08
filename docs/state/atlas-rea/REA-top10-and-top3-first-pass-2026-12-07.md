# Sovereign Atlas Engine — REA (Reverse-Engineering Analysis): Top 10 + Top-3 First Pass

- **Date:** 7 Dec 2026
- **Repo:** GhostMan612/Sovereign-Atlas-Engine, main `a937bd2`
- **Lens:** adversarial audit 4 Dec 2026 (`~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md` — 3 blockers, 29 majors, 67 findings) + reconciliation log (`~/workspace/atlas-reconciliation/PROGRESS.md`)
- **Method:** read-only research. No code copied into the repo, nothing built. Open-source apps: actual source read via GitHub (clone/API). Proprietary apps: ideas-only from listings and public descriptions — no decompiling, no code lifted, and every proprietary entry says so.
- **Verification date for every entry below:** 7 Dec 2026 (GitHub API + web search, same day).

## Atlas purpose (what the REA is for)

Offline-first native Kotlin Android atlas: MapLibre vector/raster basemaps from MBTiles packs, KML/GeoJSON import and overlay, tactical pins and waypoints, field sensors (GNSS, heading, barometer), Meshtastic/mesh radio, Minnesota atlas data, offline tile download and caching.

Audit surfaces the REA maps onto: tile cache/pack management (B2/B7/B9), KML/GeoJSON parsing (A1–A7), style layers and Z-order (B5/C10/C11), lifecycle/rotation (C8), heading throttle (C15), mesh + Meshtastic licensing (issue #16), offline packaging, release/16 KB (D-track).

## Step 1 — Top 10 (ranked, all verified live 7 Dec 2026)

Rank is by REA value for Atlas, not popularity. "License" is what the repo's own LICENSE file states (read, not assumed from the API's SPDX field, which returned NOASSERTION for OsmAnd, Organic Maps, and ATAK-CIV).

| Rank | App | License | Platform | Verified live | Why it matters to Atlas / what to learn |
|---|---|---|---|---|---|
| 1 | **OsmAnd** — [osmandapp/OsmAnd](https://github.com/osmandapp/OsmAnd) | GPLv3 (code); artwork CC-BY-NC-ND 4.0 | Android, iOS | Repo active, last push 2026-12-07; LICENSE file read: "code covered by GPLv3" | The deepest overlap: offline map files + tile cache, KML/GPX import (styles, altitude), download integrity, offline packaging, compass/heading. Maps to B2/B7/B9, A1/A2/A5, C15, offline packaging. |
| 2 | **Organic Maps** — [organicmaps/organicmaps](https://github.com/organicmaps/organicmaps) | Apache 2.0 | Android, iOS | Release `2026.12.02-5-android` (2 Dec 2026); 16,257 stars; LICENSE file read (Apache 2.0) | Offline vector maps + KML/bookmarks in a modern, lightweight codebase; the most permissive license of the set. Maps to A-track (KML import), B5/C10/C11 (style layers, Z-order), C8, D-track (lightweight packaging). |
| 3 | **Meshtastic app** — [meshtastic/Meshtastic-Android](https://github.com/meshtastic/Meshtastic-Android) | GPL-3.0 | Android | Release v2.8.5 (27 Nov 2026); 1,966 stars; LICENSE file read | The only mesh-radio app in the list, and the reference for Atlas's live distribution blocker. Maps to issue #16 (Meshtastic protobuf licensing — how a shipping app handles it) plus the offline map stack it sits on. |
| 4 | **ATAK-CIV** — [deptofdefense/AndroidTacticalAssaultKit-CIV](https://github.com/deptofdefense/AndroidTacticalAssaultKit-CIV) (current mirror [TAK-Product-Center/atak-civ](https://github.com/TAK-Product-Center/atak-civ)) | Public domain (US federal work) / permissive mix per LICENSE.md; API SPDX is NOASSERTION | Android | Play listing: ATAK-CIV 5.6.0.12 (Mar 2026), Play updated 31 Jan 2026; DoD repo last pushed 2024-10-18 (stale snapshot); mirror updated 2026-12-05 | The tactical-awareness reference: CoT messaging, markers/pins, offline maps, plugin architecture. Maps to Atlas's tactical pins/waypoints surface. Second-pass candidate. |
| 5 | **QField** — [opengisch/QField](https://github.com/opengisch/QField) | GPL-2.0 | Android, iOS | Release v4.4.0 "Euphrates" (6 Dec 2026); 1,424 stars | Field GIS: GeoPackage, offline editing, QGIS project sync. Maps to the A-track GIS surface (field data model, offline editing). |
| 6 | **Locus Map** — Play-listed, proprietary freemium | Proprietary | Android (+ iOS Lite) | Play Store listing verified live (search, 7 Dec 2026) | Offline vector maps (LoMaps), KML/GPX, offline routing, extreme customization. Ideas-only. Maps to B-track (offline vector packs) and power-user map UX. |
| 7 | **Mergin Maps** — [merginmaps/mobile](https://github.com/merginmaps/mobile) | GPL-2.0 | Android, iOS, web | Release 2026.4.2 (16 Nov 2026); 393 stars | Field data collection with offline sync to QGIS projects. Maps to offline sync/conflict handling (Atlas has no sync yet — the shape to study, not copy). |
| 8 | **Avenza Maps** — Play-listed, proprietary freemium | Proprietary | Android, iOS | Play Store listing verified live (4.3★, ~113k reviews) | Georeferenced PDF/GeoTIFF offline with live GPS dot. Ideas-only. Maps to Atlas's blueprint-raster/historical-map surface (C11 Z-order: rasters must sit under markers/labels). |
| 9 | **onX Hunt** — Play-listed, proprietary subscription | Proprietary | Android, iOS, web | Play Store listing verified live (search, 7 Dec 2026) | Hunting GPS: public/private land boundaries, 3D maps, offline navigation. Ideas-only. Maps to Atlas's MN hunting context and land-ownership layering. |
| 10 | **OruxMaps** — Play-listed, proprietary, free/ad-free | Proprietary | Android | Play Store listing verified live (OruxMaps GP) | Opens MBTiles natively, plus GeoPDF and DEM 3D views. Ideas-only. The most direct B-track reference in the proprietary set — a shipping app that serves MBTiles. |

### Alternates (verified live, edged out of the top 10 with reasons)

- **Gaia GPS** (#11) — proprietary freemium, Play-listed. Layered offline topo/satellite + route planning is the best layering reference, but OruxMaps' native MBTiles support is more directly useful to Atlas's B-track, so Gaia sits first alternate.
- **OSMTracker** — [labexp/osmtracker-android](https://github.com/labexp/osmtracker-android), GPL-3.0, release v2026.11 (29 Nov 2026). GPS track recording; narrower than the top 10 (Atlas records tracks but the track surface is not an audit finding).
- **AlpineQuest** — proprietary paid, Play-listed (Explorer Lite 4.4★, Off-Road Explorer 4.7★). Offline topo + GPS; overlaps Locus/Gaia without adding a new surface.
- **Guru Maps** — proprietary, Play-listed (Pro $89.99 lifetime). Offline nav + 3D terrain + device sync; overlaps Organic Maps/OruxMaps.
- **HuntStand** — proprietary, Play-listed ("HuntStand: GPS Maps & Tools"). Hunting maps; overlaps onX Hunt.
- **Here WeGo** — proprietary free, Play-listed. Offline country maps, driving-focused; no field/offline-pack surface for Atlas.

### Spread check

Offline maps: OsmAnd, Organic Maps, Locus Map, OruxMaps, Gaia (alt). Field GIS: QField, Mergin Maps. Tactical awareness: ATAK-CIV. Hunting/outdoors: onX Hunt, Avenza, AlpineQuest/HuntStand (alts). Mesh radio: Meshtastic app.

## Step 2 — Top-3 first pass

Chosen: **OsmAnd, Organic Maps, Meshtastic app** — the three with the most direct mapping onto the audit's live surfaces (tiles/packs, KML/style layers, mesh + issue #16), all open-source with directly readable source. ATAK-CIV is the named second-pass candidate (tactical pins/waypoints).

Per-app notes: `notes/osmand-first-pass-2026-12-07.md`, `notes/organicmaps-first-pass-2026-12-07.md`, `notes/meshtastic-first-pass-2026-12-07.md`.

## Step 2 — Top-3 first pass

Chosen: **OsmAnd, Organic Maps, Meshtastic app** — the three with the most direct mapping onto the audit's live surfaces (tiles/packs, KML/style layers, mesh + issue #16), all open-source with directly readable source. ATAK-CIV is the named second-pass candidate (tactical pins/waypoints).

Per-app notes (full detail, file:line evidence, license notes): `notes/osmand-first-pass-2026-12-07.md`, `notes/organicmaps-first-pass-2026-12-07.md`, `notes/meshtastic-first-pass-2026-12-07.md`. Source clones (read-only): `src/osmand`, `src/organicmaps`, `src/meshtastic-android`.

**How to read the mappings:** the audit was taken against `ec1b005`, but Atlas main is now `a937bd2` — the reconciliation merged P1–P30, so several audit findings the REA maps to are already fixed (A1, A3, A4, A5, A6/A7, B1, B2, B5, C15, C8, and more). Where a finding is already fixed, the REA pattern is a confirmation/hardening reference, not a new gap. The live gaps the REA speaks to most directly are **G1 (KML style model), G3 (glyph/sprite sourcing), G5 (addLayerBelow), issue #16 (Meshtastic licensing), and the D-track remainder**.

### 2.1 OsmAnd (osmandapp/OsmAnd, HEAD `54846c9`, 7 Dec 2026, GPLv3 code)

- **B2 — single root + single index kills it by construction.** `ResourceManager.indexingMaps` (`ResourceManager.java:540`) is the only funnel: it collects `*.obf` from one app root + typed subdirs (`tiles/`, `srtm/`, `roads/`), validates each, and registers them in one `indexFiles` map the renderer reads. No second directory list exists. Atlas's P1 fix (single canonical external dir) is the same shape, arrived at independently.
- **B7 — the fix, minus hashing.** Downloads use a `.download` temp file + `Range` resume (15 tries, 8 s gap, `DownloadFileHelper.java:39-40,121`) + delete-old/rename-new on success (`FileUtils.java:528-534`) + delete partial on failure. Integrity is server `contentSize`/`dateModified` only — a repo-wide grep for md5/sha/checksum across download + binary dirs returned zero hits. **OsmAnd has no hash; Atlas's manifest-hash idea (P8) would be an addition, not a precedent.**
- **B3/B4 — answered in the file header.** `.obf` carries VERSION + DATECREATED, with a VERSIONCONFIRM trailer that must match the opening version or the file is rejected as corrupt (`BinaryMapIndexReader.java:222-226,314-317`); wrong-version files become a *warning*, not a crash (`ResourceManager.java:621-631`). The warn-don't-crash posture is worth copying for Atlas's metadata validation.
- **KML — no parser; streaming KML→GPX conversion.** `ImportGpx.kt` pull-parses and streams GPX out (flush every 100 elements). Altitude is **kept**. Styles, SchemaData/ExtendedData, and NetworkLink are all **silently dropped** (zero hits for NetworkLink/SchemaData in the whole tree) — so A2/A3/A4 are industry-normal drops, but A4's silent empty import is a shared weakness worth an explicit signal. (Atlas P14 already rejects NetworkLink explicitly — Atlas is ahead here.) No vertex cap found anywhere (A5 has no OsmAnd model; Atlas P15's truncation accounting is ahead).
- **C15 — four layers.** `SENSOR_DELAY_UI` + executor/re-entrancy guard ("sensor produces a lot of events & can hang the system") + 50-sample sin/cos moving average or Kalman 0.04 + **1° deadband before `setRotate`** (`COMPASS_HEADING_THRESHOLD = 1.0f`, `MapViewTrackingUtilities.java:60,203-205`) + 1 s post-reset lockout. Two shipping apps independently land on 1° (see Organic Maps below) — a data point for Glenn's D11 numbers call (the Geo book says ≥3°/≤5 Hz).
- **C8 — rotation recreates the activity** (`configChanges="uiMode"` only); state survives via continuously persisted viewport prefs (lat/lon/zoom/rotation per app mode, saved in `onPause`, restored in `OsmandMapTileView.buildViewportForCurrentState`), not the Bundle.
- **B1/B8 — no PBF-over-HTTP exists.** Vector is native-rendered `.obf`; raster is `ITileSource` (SQLite `.sqlitedb` blob tiles, default `.png`). MVT exists only as internally generated bytes. Tile downloads set no `Accept-Encoding` and never gunzip — OsmAnd sidesteps the gzip bug class entirely, so the gzip header is Atlas's own responsibility (P4 already ships it).
- **C1 posture — never block startup on one resource.** No style-load failure listener; bad files degrade to a warnings list and the rest of the map loads.
- **Could not verify:** native OsmAndCore renderer internals (glyphs/sprites — no MapLibre analogue in the Java/Kotlin layer); whether the server signs `indexes.xml`; GPX cap possibly hiding in native/track-render paths; exact tile-expiry rule in `TilesCache`; live/delta `.obf` format; end-to-end UI surfacing of KML import errors; iOS paths. (§7 of the notes.)
- **License:** every pattern labelled generic (safe to reimplement from the idea) vs GPL detail (clean-room rewrite only). OsmAnd has no MapLibre, so transferable lessons are architectural, not rendering code.

### 2.2 Organic Maps (organicmaps/organicmaps, HEAD `389c466`, 5 Dec 2026, Apache 2.0)

- **A2/G1 — the highest-value pattern in the whole pass.** OM resolves KML styles in two passes: document `<Style>`/`<StyleMap>` collected into lookup tables, `<styleUrl>` resolved with alias-chain walking + cycle guard, polygon styles deferred until after the full parse (`libs/kml/serdes.cpp:773-795, 1394-1461`). LineStyle color/width, PolyStyle fill/outline, IconStyle color all land as per-feature data with explicit fallbacks. Atlas has no style model yet (needs G1); **this is the shape to copy** — it answers the G1 choice (per-feature properties + match expressions) with a working precedent.
- **A1 — altitude kept first-class** with `altitudeMode` metadata (`serdes.cpp:690-697, 797-826, 1248-1252`). Atlas's `elevation_m` property already matches; no change needed.
- **Failure surfacing (A12/C1/C6) — copy this shape.** Three-way import-failure taxonomy (unsupported type / download failure / parse-or-empty) ending in dialogs (`BookmarkManager.java:171-191, 463-496`; `MwmActivity.java:2016-2067`); corrupt style overrides fall back to the bundled compiled style with a warning (`drawing_rules.cpp:306-330`); startup errors are dialogs, never hangs.
- **Z-order (C5/C11) — a single ordered `DepthLayer` enum owned by the renderer** (`render_state_extension.hpp:12-30`): user marks always above base geometry, areas below lines. Atlas's ad-hoc `addLayerBelow` call sites are the anti-pattern; the enum is the architectural answer for G5.
- **C15 — 1° shortest-angular-distance deadband** in the native layer (`Framework.cpp:147-153`), same `SENSOR_DELAY_UI` rate as Atlas, heading-up confined to `FollowAndRotate` mode and animated. One-line-shaped fix for Atlas; second independent confirmation of 1°.
- **Release (D1–D4).** targetSdk 36 / compileSdk 37 / NDK 29; R8+shrink in release/beta with obfuscation deliberately off; **versioning from one script** (`tools/unix/version.sh`, git-date + daily count) consumed by every platform; SHA-256 published with every release APK. The single-script versioning is the direct precedent for Atlas's D4 (P25's Gradle half).
- **Atlas-main status correction (verified by grep this session):** Atlas main `a937bd2` already fixes A1, A3, A4, A5, A6/A7, A10, A14, A17 — OM is *narrower* than Atlas on those (OM drops generic `<Data>`/`<SchemaData>`, never parses `<NetworkLink>`, drops GeometryCollection/MultiPoint, loads GeoJSON whole-file, has no vertex cap). Those OM patterns are confirmations, not gaps to chase.
- **Caveats:** OM uses neither MapLibre nor MBTiles (custom drape renderer, `.mwm` country files), so B1/C7, B2, B4, B8, B9, C4, C5, C13–C24, D5/D6 have **no OM analogue**. Could not verify: 16 KB alignment as a deliberate policy (NDK 29 pinned, no explicit flag or CI check found), the full `onLowMemory` path, device behavior, glyph-missing-from-every-font rendering.
- **License:** Apache 2.0 — most permissive in the set; patterns still described rather than pasted, with attribution/notice kept if any OM-derived structure is adapted.

### 2.3 Meshtastic app (meshtastic/Meshtastic-Android, HEAD `57b484b`, 7 Dec 2026, GPL-3.0-or-later)

- **Licensing posture (§1 of the notes — the big one, maps to Atlas issue #16).** The app is GPL-3.0-or-later throughout, so the protobuf artifact costs it nothing. It does **not** vendor or generate protobufs — it consumes `org.meshtastic:protobufs:2.8.3` as a Maven dependency (`gradle/libs.versions.toml:392-393`; zero `.proto` files in-tree). The artifact's license was verified independently (GitHub API: GPL-3.0; Maven Central 2.8.3: GPL 3.0; JSR: GPL-3.0-only). Compliance is enforced structurally: GPL headers on every file via Spotless/Detekt templates, About screen with source + GPL links and a "Meshtastic® Copyright Meshtastic LLC" footer, generated Acknowledgements screen (AboutLibraries). `CONTRIBUTING.md:133-165` spells out the fork rules (keep LICENSE, publish Corresponding Source, keep notices, no trademark use). **For Atlas #16, the app's posture confirms the only clean paths are go-GPL (and then solve the 13 proprietary Play AARs — note the app has an F-Droid flavor precisely to ship without Google bits) or stop depending on the GPL artifact.** One structural option worth flagging: depending on the pre-generated Maven artifact instead of Wire-generating in-tree would make Atlas's generated-KDoc question disappear.
- **Mesh architecture.** BLE is Kable via Meshtastic's own SDK artifacts (`sdk-core`/`sdk-transport-ble` 0.7.0), not hand-rolled. `MeshService` is a thin foreground-service shell (foreground-first, 5 s address-settle wait, 30-min wake lock); packets dispatch by `PortNum` in `MeshDataHandlerImpl`; positions merge in `NodeManagerImpl` with a notable rule — (0,0) and coarsened fixes never clobber a better stored fix. Nodes reach the map as a GeoJSON FeatureCollection for a clustered source, fix-less nodes dropped (never at 0,0).
- **Offline maps (B2/B7/B9 — the most transferable section).** Two implementations. Google flavor extracts PMTiles → one `.mbtiles` per region under `filesDir/offline_regions/` with a co-located `manifest.json`: write-then-rename atomic manifest, manifest-last, partial archives deleted on failure *and* cancel, single download mutex, three-axis quota (2,000 tiles/region, 10 regions, 300 MB total), pre-count before fetch, bounded gzip decompression. Terrain store is single-region with orphan purge. MapLibre flavor uses `maplibre-compose` 0.21.0 (FFI-based, *not* Atlas's classic 13.3.1 SDK) with native `OfflineManager` packs.
- **Rotation (C8).** Camera persisted to DataStore, restored as the *initial* camera before first frame (no post-open jump), saved only when settled; durable state in ViewModel, downloads in a repository-owned scope so rotation can't cancel them. Transient dialog state is plain `remember` and is knowingly lost.
- **Heading (C15).** Pose thinned to ~15 Hz when hot, sensor rate drops under thermal pressure, rotation-vector with geomagnetic fallback, one-euro smoothing, sensors on a dedicated thread; map heading is follow-gated with `BearingUpdate.TrackHeading/Ignore`.
- **Release (D-track).** targetSdk 37 / minSdk 26; R8 minify + shrinkResources in release only. **16 KB: not demonstrated in-tree** — only a changelog line for PR #6606 ("ship 16 KB-compatible GeoPackage SQLite"); no geopackage code exists in the repo and no NDK/zipalign check was found, so Atlas D3 can't cite the app as evidence.
- **Could not verify:** #6606 and #6620 mechanics (changelog lines only, shallow clone has no history); the build-time-generated AboutLibraries JSON actually listing the protobufs entry; MapLibre-flavor pack internals (native `OfflineManager` call sites untraced); per-flavor terrain-store wiring; SDK internals (Maven artifacts only).
- **License:** every pattern labelled generic vs GPL detail. The licensing findings are the deliverable that matters most here — they sharpen issue #16 rather than closing it.

### 2.4 Cross-app synthesis — what the three passes agree on

- **Heading throttle (C15): three independent confirmations of ~1°.** OsmAnd: 1° deadband + Kalman/moving-average + 1 s lockout. Organic Maps: 1° shortest-angular-distance deadband. Meshtastic: ~15 Hz thinning + one-euro smoothing. All three run the sensor at `SENSOR_DELAY_UI` and throttle downstream, never at the sensor. Data point for Glenn's D11 numbers call (Geo book: ≥3°/≤5 Hz).
- **Failure surfacing (C1/C6/A12): degrade, don't hang.** OsmAnd: bad files become warnings, rest of map loads. Organic Maps: three-way failure taxonomy ending in dialogs; corrupt styles fall back to the bundled style with a warning. Meshtastic: camera restore before first frame, no post-open jump. The shared shape is *a failure path that always lands somewhere visible*, never a silent hang.
- **Pack integrity (B7): atomicity is universal, hashing is not.** OsmAnd: temp file + rename, no hash. Meshtastic: manifest-last + write-then-rename + delete-on-cancel, no hash mentioned. Atlas's P8 manifest-hash design is an addition on top of both precedents, not a copy of either.
- **KML styles (A2/G1): the industry is split — OM keeps them, OsmAnd drops them.** OM's two-pass Style/StyleMap resolution is the only working style model in the set and the direct precedent for G1's per-feature-properties shape.
- **Z-order (C5/C11/G5): own it in one place.** OM's single `DepthLayer` enum owned by the renderer is the architectural answer; Atlas's scattered `addLayerBelow` call sites are the anti-pattern it replaces.
- **Versioning (D4): one script, one source.** OM's `tools/unix/version.sh` (git-date + daily count, consumed by every platform) is the precedent for P25's single-version-source half.
- **Meshtastic licensing (issue #16): sharpened, not closed.** The shipping app's posture is "GPL throughout, consume the GPL protobuf artifact as a Maven dep, comply structurally." Atlas's clean paths remain go-GPL (then solve the proprietary Play AARs) or stop depending on the GPL artifact — plus the new structural option of depending on the pre-generated Maven artifact instead of Wire-generating in-tree.
- **No REA app answers G3 (glyph/sprite sourcing).** OsmAnd's renderer is native with no MapLibre analogue; OM's is custom drape; Meshtastic's MapLibre flavor uses native `OfflineManager` packs whose internals were untraced. G3 stays a Glenn decision with the Geo book + P7 spec as the only sources.


## License posture (applies to everything below)

- GPL (OsmAnd GPLv3, Meshtastic GPL-3.0, QField/Mergin GPL-2.0): ideas and generic patterns may be reimplemented; code must not be pasted into Atlas. Anything taken from a GPL implementation needs a clean-room rewrite from the idea, not the code.
- Apache 2.0 (Organic Maps): the most permissive in the set; adaptation still requires keeping the license notice/attribution. Code is still not pasted — patterns are described, then reimplemented.
- Public domain / permissive mix (ATAK-CIV): US federal work is public domain where eligible; contributed parts follow LICENSE.md. Check the file's own header before reusing anything.
- Proprietary (Locus, Avenza, onX, OruxMaps, Gaia, etc.): ideas-only. Describe the pattern, never lift code, and say so in the finding.

## What was NOT verified

- OsmAnd's current Play Store version number: the repo tags/releases endpoints return the OsmAnd-api 2.0.0 release, not the app's release train. Repo activity (push 2026-12-07) is verified; the app version is not pinned here.
- ATAK-CIV: the DoD source repo's last push is 2024-10-18 (a stale snapshot); the TAK-Product-Center mirror is current (updated 2026-12-05) but its provenance as an official mirror was not independently confirmed beyond its name and update cadence. Any second-pass ATAK read should start from the mirror and confirm it tracks the DoD repo.
- No proprietary app in the list was installed or run; all proprietary entries rest on Play listings and public descriptions, not on-device inspection.
