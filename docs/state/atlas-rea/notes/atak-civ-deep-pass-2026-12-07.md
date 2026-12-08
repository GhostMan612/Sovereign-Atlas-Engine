# ATAK-CIV reverse-engineering analysis — deep pass (pass 2)

**Date read:** 2026-12-07
**Repo:** `TAK-Product-Center/atak-civ` (GitHub), default branch `main`
**HEAD read:** `9f6893dd657feacc35ec5de03dad721c2e44170e` — "Merge branch 'upstream/5.5.1.10'", committed 2025-12-01T16:33:03-05:00
**Local copy:** `~/workspace/atlas-rea/src/atak-civ` (`git clone --filter=blob:none --depth 1`, ~956 MB, 14,915 files; status clean)
**Comparison clone:** `~/workspace/atlas-rea/src/atak-civ-dod` (`deptofdefense/AndroidTacticalAssaultKit-CIV`, HEAD `889eee292c43d3d2eafdd1f2fbf378ad5cd89ecc`, 2024-10-18, "## 4.6.0.5", 14,297 files)
**Scope:** read-only source reading. No code copied into Atlas, nothing built, Atlas repo untouched. Atlas comparison points are the findings in `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md` (A/B/C/D tracks) and `~/workspace/atlas-reconciliation/PROGRESS.md` (P1–P30 merged on Atlas main `a937bd2`; several audit findings below are already fixed there — the REA pattern is then a confirmation/hardening reference, not a new gap).
**License verdict — GPL-3.0 (see §0).** Atlas is not GPL: **no ATAK code may be pasted into Atlas**. Every pattern below is labelled **generic** (safe to reimplement from the idea) or **GPL detail** (idea only; any Atlas implementation must be a clean-room rewrite, not a port).

---

## 0. License (verified live in the clone) + provenance

### License — GPLv3, with a public-domain carve-out in the README (not in LICENSE.md)

- `LICENSE.md` is the verbatim GPLv3 license text ("GNU GENERAL PUBLIC LICENSE / Version 3, 29 June 2007", full preamble through the "How to Apply These Terms" appendix). Zero hits for "public domain" inside `LICENSE.md`.
- `README.md` adds the carve-out: "Works created by U.S. Federal employees as part of their jobs typically are not eligible for copyright in the United States. In places where the contributions of U.S. Federal employees are not eligible for copyright, this work is in the public domain. In places where it is eligible for copyright, such as some foreign jurisdictions, this work is licensed as described in LICENSE.md." It also points at `THIRDPARTY.md` for dependency licenses.
- `VERSION.md`: "Initial commit of ATAK-CIV (GPLv3)" (4.0.0.6) and "Set the GPL license as the EULA on application start" (4.0.0.7).
- **Correction to pass 1:** pass 1 called this "Public domain (US federal work) / permissive mix per LICENSE.md". The live `LICENSE.md` is GPLv3, not a permissive mix; the public-domain note lives only in `README.md` and covers only US-federal-employee contributions where ineligible for copyright. The safe reading for Atlas is **GPL-3.0 for the tree as a whole**. **Verified.**
- Consequence for Atlas: same posture as OsmAnd/Meshtastic — describe patterns, never paste code; any ATAK-derived structure needs a clean-room rewrite. The CoT XML schema (XSD, §1) is a data format, not code, but its `Marker - 2525.xsd` etc. are still part of the GPL tree — treat schema-derived structures the same way (reimplement from the format description, don't copy schema files).

### Provenance of the mirror — ASSUMED, not confirmed

- For: identical `README.md` blob hash in both HEADs (`f94f0b0cdc8a377e2f97cd6afaf3f28ac5aa1c8c`); file counts 14,297 (DoD HEAD) vs 14,915 (mirror HEAD, +618 — consistent with ~14 months of continued development); the mirror has branches `upstream/5.5.1.1` … `upstream/5.5.1.11` and `main` merges them in order (HEAD merges `upstream/5.5.1.10`, next branch `upstream/5.5.1.11` exists); org name `TAK-Product-Center` matches the TAK Product Center named in the plugin signing whitelist (§4).
- Against / gaps: the DoD HEAD commit object (`889eee29…`) is **not present** in the mirror history within the fetched depth (`git fetch --depth 300 origin main` yielded only 19 commits back to an "Initial commit" `36a3919` — the mirror's `main` history looks like a fresh version-drop series, "Commit for 5.5.1.1" … "Commit for 5.5.1.10", not a continuation of DoD history); probing the mirror remote for the DoD ref was refused ("not our ref"); no "mirror of deptofdefense/…" statement exists in `README.md` or `CONTRIBUTING.md`.
- **Verdict: provenance assumed.** The mirror is current (last merge 2025-12-01) and content-consistent with the DoD snapshot, but git ancestry linking the two was not established. All findings below are read from the mirror at `9f6893d`; nothing depends on the mirror being the official mirror. **Assumed.**

---

## 1. CoT messaging — the tactical-awareness reference

CoT is **XML**, not protobuf. `CotEvent` is a `Parcelable` event object (`takkernel/shared/src/main/java/com/atakmap/coremap/cot/event/CotEvent.java:27`); wire schemas live as XSD in `takcot/xsd/` (`Marker - 2525.xsd`, `Marker - Icon Set.xsd`, `Marker - Spot.xsd`, `Geo Fence.xsd`, `Drawing Shapes - Circle/Rectangle/Free Form/Telestration.xsd`, `Chat.xsd`, `Range & Bearing - Bullseye.xsd`). `takproto/` is a separate directory (TAK protocol buffers, not the CoT event model itself — not traced further). **Verified.**

### 1a. Intake pipeline: one dispatcher, a type-prefix filter, then a pluggable importer registry

- `CotMapComponent.onCotEvent(event, extra)` → `processCotEvent` → `CotMapAdapter.adaptCotEvent` (`atak/ATAK/app/src/main/java/com/atakmap/android/cot/CotMapComponent.java:636-637,645-700`; `CotMapAdapter.java:236-283`).
- `adaptCotEvent` first rejects by CoT **type prefix** — rad-sensor measurements (`a-f-G-E-S-rad`), `effects_event`, all `y-*`, all `t-*` tasking **except** an allowlist (`t-k-d`, `t-x-a-m-Geofence`, the CoT-delete task type, `t-s-v-e`), and file-transfer types (`b-t-f`, `FileTransfer.COT_TYPE`). Everything else defers to `ImporterManager.importData(event, bundle)` — a registry of per-type importers. The comment is explicit: "Plugins should NEVER add anything to this if statement. If you want to block a CoT event … just register a no-op importer via CotImporterManager.registerImporter which always returns ImportResult.FAILURE." **Verified.**
- **Atlas mapping (tactical pins/waypoints):** the shape is *filter-by-type-prefix at the edge, then dispatch to a registry* — the allowlist/denylist lives in one function, not scattered across receivers. Atlas has no CoT intake yet; if one is ever built, this is the shape (generic pattern). The specific rejected prefixes are ATAK-domain (GPL detail in the sense of being ATAK's policy, not code to copy — Atlas would define its own type policy).

### 1b. Dedup by UID, stale-sweep on a 2 s timer, self-SA as a generated event

- Dedup: an already-processed event is logged and skipped by UID (`CotMapComponent.java:668`, "CotEvent was already processed: " + UID). **Verified.**
- Staleness: a `Timer("CheckStaleTimerThread")` fires every `STALE_CHECK_RATE = 2000` ms (`CotMapComponent.java:223,511-512,751-757`) and calls `CotMarkerRefresher.checkStaleTeams(...)` — stale markers are swept on a fixed 2 s cadence, not on receipt. **Verified.**
- Self position is itself a CoT event: `getSelfEvent(offset)` builds the baseline self-SA event (identity, location, TAK version/platform details) and `sendSelfSA` dispatches it through the same dispatcher, gated on the share-location preference (`CotMapComponent.java:786-819`). **Verified.** The self marker is therefore not a special case in the renderer — it flows through the same pipeline as remote tracks. **Generic pattern** (self-as-an-event); Atlas's self/GPS puck is currently a separate render path, and this is the alternative shape.
- Lifecycle: `CotCacheManager` listens for `ITEM_IMPORTED` map events (`CotMapComponent.java:505-508`); item-added events are also observed so user-created items join the CoT marker maintainer. **Verified.**

### 1c. CoT delete

- Deletion is itself a CoT type handled by `CotDeleteEventMarshal` (`cot/cotdelete/`; referenced in `CotMapAdapter.java:257-259` as the delete-task allowlist entry). Deletes flow through the same event pipeline rather than a side channel. **Verified** (existence + wiring; delete semantics not traced into the marshal).

---

## 2. Markers / pins and tactical overlays — the Z-order answer

### 2a. One z-order property on every map item, lower = above, hit-test follows draw order

- `MapItem` is the abstract base of everything drawn on the map (`atak/ATAK/app/src/main/java/com/atakmap/android/maps/MapItem.java:72`). Its header documents the contract: "`zOrder` affects draw order (lower appears above higher)"; "Lower `zOrder` values will be hit-tested first possibly causing propagation to skip higher `zOrder` items"; "A lower `zOrder` will be drawn over a higher `zOrder`". Default `ZORDER_DEFAULT = 1d` (`:138`); changes fire `OnZOrderChangedListener` (`:181-182,227,272-275`). **Verified.**
- **Atlas mapping (G5 / C5 / A19 / C11):** this is the direct architectural answer to the audit's `addLayerBelow` problem. ATAK does not have scattered insert-below calls — every item carries one numeric z-order, the renderer sorts by it, and hit-testing uses the same order. It is the same shape as Organic Maps' `DepthLayer` enum (pass 1) with finer granularity (a double, not an enum). **Generic pattern.** Atlas's P20 spec (retire `addLayerBelow`) should converge on this: one z-order property per overlay item + one sort, not per-call-site anchors.

### 2b. Fixed affiliation Z-bands — emergency and SPI always on top

- `CotMapAdapter.java:44-50` fixes the bands as constants: `ZORDER_SPI = -1002`, `ZORDER_EMERGENCY = -1001`, `ZORDER_FRIENDLY = -999`, `ZORDER_HOSTILE = -998`, `ZORDER_NEUTRAL = -997`, `ZORDER_UNKNOWN = -996`. Since lower draws above, SPI and emergency sit above every affiliation group, and friendly above hostile above neutral above unknown. **Verified.**
- **Atlas mapping (C11 / A19):** fixed negative bands for the must-never-be-covered classes (emergency, self/SPI) is a one-line-shaped rule Atlas can adopt for its own overlay stack (waypoints/markers/labels above rasters) — the *idea* of reserved bands is generic; ATAK's exact numbers and affiliation semantics are ATAK-domain.

### 2c. Category MapGroups + overlay-manager registration

- `CotMapAdapter`'s constructor builds the group tree: a root "Cursor on Target" group (`permaGroup`, excluded from the object list) with Hostile/Friendly/Neutral/Unknown/Waypoint sub-groups, plus separate root-level groups for Route, DIPs (+ alternate DIPs), Emergency, Drawing Objects, Other, Quick Pic, Spot Map, Airspace, CASEVAC, Vehicles (`CotMapAdapter.java:76-190`). Groups carry metadata: `permaGroup`, `iconUri` (`asset://icons/…png`), `ignoreOffscreen`, `omNameOverride` ("DPs" for SPIs in civilian builds). Each group is registered with the overlay manager as a markers/shapes/other overlay (`addMarkersOverlay` / `addShapesOverlay` / `addOtherOverlay`) with a reject filter (`FilterMapOverlay.getRejectFilter`). **Verified.**
- **Atlas mapping (tactical pins/waypoints, B5/C10):** grouping is by *category*, not by import batch — Atlas's per-dataset fill/line/circle append (A19) is the weaker shape; ATAK groups by what the thing *is*, so a later import can never paint its fill above an earlier import's markers. The overlay-manager registration (markers vs shapes vs other) is also the layering seam: imagery is a `Layer2` dataset (§3), markers are `MapItem`s, and the two kinds never share an insertion call. **Generic pattern.**

---

## 3. Offline map / tile-pack handling — MBTiles is a first-class import type

### 3a. MBTiles classification reads the file, not the filename

- `MBTilesInfo.get(...)` (`takkernel/engine/src/main/java/com/atakmap/map/layer/raster/mbtiles/MBTilesInfo.java:104-230`) opens the SQLite file **read-only**, requires a `tiles` table with exactly one of two accepted column sets (else returns null), then reads `SELECT name, value FROM metadata` and classifies: `format=pbf` → vector; TerrainRGB MIME type → terrain; a `json` metadata entry → vector; otherwise imagery. The import sorters route on that classification: terrain MBTiles go to the terrain path, non-terrain to imagery (`ImportLayersSort.java:58-62`; `ImportGRGSort.java:150-154`, which also treats `.ovr.sqlite` / `.ovr.mbtiles` overviews specially). **Verified.**
- **Atlas mapping (B3/B8):** this is the precedent Atlas's P5/P9 already converge on — classify by *content* (metadata `format`), not by extension or by which tab imported the file, and route vector vs raster vs terrain on that classification. ATAK's version is stricter than Atlas's (exact `tiles`-table schema check; Atlas P5 validates `format`/`bounds`/zoom presence).

### 3b. Zoom range is measured from the tiles table, never trusted from metadata

- The code comment is explicit: "don't use min/maxZoomLevel since it isn't always reliable, calculate it below" (`MBTilesInfo.java:140`). Min/max zoom come from `SELECT zoom_level FROM tiles ORDER BY zoom_level ASC/DESC LIMIT 1`; if either is missing (no tiles) the whole file is rejected (returns null). Bounds are derived from the actual tile-grid extents at min zoom, with an optional max-zoom scan or bit-shift extrapolation (`:205-227`). Tile size is fixed 256×256. **Verified.**
- **Atlas mapping (B4):** stronger than Atlas's P5 (which reads `minzoom`/`maxzoom` from metadata with a 0–28 fallback). ATAK's "measure, don't trust" rule is the hardening reference for P5's fallback: a pack whose metadata lies still gets its real range. **Generic pattern.**

### 3c. Imagery scanning: one root, provider-probed support, recursion limits, ingest notifications

- `ImageryScanner` (`atak/ATAK/app/src/main/java/com/atakmap/android/layers/ImageryScanner.java:65-67,91-140`) scans the per-root `imagery/` directory; a file is accepted only if `DatasetDescriptorFactory2.isSupported(f)`, which delegates to a registered-provider (SPI) probe (`takkernel/engine/src/main/java/com/atakmap/map/layer/raster/DatasetDescriptorFactory2.java:60-63`) — there is **no hardcoded extension list**; format support is provider-registered (GDAL-backed). Zips are opened as virtual files and walked; KMZ is special-cased; recursion is bounded (depth 3); already-ingested files are skipped (`database.contains(f)`); each ingest fires start/complete notifications (`LayersNotificationManager`). **Verified.**
- **Atlas mapping (B2/B13):** the single-root scan + provider probe + already-ingested skip is the same invariant as OsmAnd's single index (pass 1) and Atlas's P1 (single canonical dir). ATAK's "no extension list, probe the content" is the stronger form of Atlas's P5/B13 validation (Atlas still keys partly on extension/format metadata). **Generic pattern.**

### 3d. Tile download: service-driven, progress per level, retry is UI-only as far as traced

- `LayerDownloader` (`layers/LayerDownloader.java:42,106-146,217-246`) starts a `DownloadAndCacheService` for a tile set defined by a shape + max resolution, and reports progress as tiles-downloaded-per-level / total / queued counts. It validates the request up front (null shape/title/URI, empty shape → log + refuse).
- In `DownloadAndCacheService` (`layers/wms/DownloadAndCacheService.java`) the only "retry" hit is a comment about giving the user the option to cancel or retry (`:495`). **No `Range`/resume header, temp-file, or atomic-rename handling was found in that file** (grep for `Range|partial|temp|.tmp|rename` returned nothing). **Unverified** — do not cite ATAK as precedent for download resume/integrity (contrast OsmAnd's `Range` + `.download` + rename, pass 1, and Atlas P8's manifest-hash design, which remains an addition on top of both).
- MVT: Mapbox Vector Tiles support shipped in 4.4.0.0 (`VERSION.md`); served from a SQLite spatial store via `MvtSpatialDb` / `MvtContentResolver` (`com/atakmap/spatial/file/`). The MVT internals were not traced. **Assumed** (existence only).

---

## 4. Plugin architecture — separate signed APKs, cert whitelist, extension points

- Plugins are **separate Android packages**, not in-process modules. `AtakPluginRegistry` (`atak/ATAK/app/src/main/java/com/atak/plugins/impl/AtakPluginRegistry.java:54`) is the singleton: it scans installed apps for a valid `plugin.xml` descriptor, tracks `pluginDescriptorSet` / `loadedPluginsSet` / `incompatiblePluginsSet` (version-gated on the `plugin-api` declared in the plugin manifest), keeps per-plugin service controllers (`IServiceController`) and per-plugin extension registrations, and exposes `getPluginInstantiations()`.
- Trust is by **signature whitelist**: `ACCEPTABLE_KEY_LIST` embeds the TAK Product Center trusted/untrusted bundle-release certificates, a US Army (Chiron/NetWarrior) certificate, an Android-debug certificate, and a RaptorX certificate. Loading is also user-gated per plugin (`SHOULD_LOAD` preferences; `AppMgmtActivity` "loadPlugins" UI; `ApkUpdateReceiver` reloads plugins on update). **Verified** (registry structure + whitelist contents; the runtime load path through `loadPlugin(pkg)` was not traced end-to-end).
- `plugin-examples/` ships ~25 templates (`plugintemplate`, `plugintemplate-compose`, `cotinjector`, `customtiles`, `helloworld`, `hello3d`, `sensortester`, `videooverlay`, …), i.e. the plugin surface is a documented extension API, not an internal hook. **Verified.**
- **Atlas mapping:** Atlas has no plugin system, and none is specced. The transferable shape — *separate signed package + manifest descriptor + cert whitelist + API-version incompatibility set + per-plugin service controller* — is the reference if Atlas ever adds one. It is also the contrast case for Atlas issue #16: ATAK solves third-party-code trust with signing + whitelist, not with license headers. **Generic pattern** (architecture); the whitelist certificates themselves are ATAK-specific.

---

## 5. How data layers over basemaps (synthesis)

- Three distinct layer kinds, three distinct insertion paths: **imagery/basemap** = `Layer2` datasets registered in `LayersManager` from the scanned `imagery/` root (§3c); **markers/pins** = `MapItem`s in category `MapGroup`s (§2c); **overlays** = `MapOverlay` registrations (markers/shapes/other) in the `MapOverlayManager`. Within the marker world, one numeric `zOrder` (§2a) with fixed affiliation bands (§2b) decides draw and hit-test order; a `LayerZOrderControl` extension (`layers/LayerZOrderControl.java:6`, an interface on `Layer2.Extension`) lets a layer expose reordering to the UI.
- The basemap-vs-overlay confusion that Atlas's B2/C4/C10/C11 describe cannot arise in this shape, because a basemap pack and a marker never pass through the same insertion call. **Verified** (structure); the final GL draw-order guarantee inside the native `takengine` renderer was **not traced** (native code, out of scope for this pass) — **untested**.
- What ATAK does **not** answer: G3 (glyph/sprite sourcing — no MapLibre analogue; the native renderer owns text/icons), and the `addLayerBelow` question is answered only by analogy (ATAK has no such call; its answer is "one z-order property").

---

## 6. What remains unverifiable / untested

- Native `takengine` GL renderer internals: exact draw-order enforcement, label deconfliction ("Automatic label deconfliction/declutter" is a VERSION.md 4.3.0.0 feature line, not traced to code), glyph/sprite handling. **Untested.**
- Tile-download resume/integrity/atomicity in `DownloadAndCacheService` (see §3d). **Unverified.**
- MVT serving internals (`MvtSpatialDb` query path, gzip handling for `pbf`). **Untested.**
- Plugin runtime load path end-to-end (`loadPlugin` → extension instantiation → `MapComponent` lifecycle). **Untested.**
- CoT delete semantics inside `CotDeleteEventMarshal`; chat/GeoChat CoT handling; TAK Server sync (mission packages / `missionpackage/`). **Untested.**
- On-device behavior of any of the above. **Untested.**
- Mirror provenance (see §0). **Assumed, not confirmed.**

---

## 7. Verified / assumed / untested list

**Verified** (read in source at the cited file:line, HEAD `9f6893d` unless noted):
- LICENSE.md is verbatim GPLv3; README.md public-domain carve-out for US federal works; VERSION.md GPLv3/EULA lines (§0).
- Mirror HEAD/date/subject; DoD HEAD `889eee29`, 2024-10-18, "## 4.6.0.5"; identical README blob; file counts 14,297 vs 14,915; `upstream/5.5.1.x` branches; no "mirror" statement in README/CONTRIBUTING.
- CoT is XML (`CotEvent` Parcelable; XSD schemas in `takcot/xsd/`); intake pipeline `onCotEvent` → `adaptCotEvent` → `ImporterManager`; type-prefix denylist + allowlist; UID dedup; 2 s stale timer; self-SA as a generated CoT event; delete as a CoT type.
- `MapItem.zOrder` contract (lower = above; hit-test follows; default 1.0; change listener); affiliation Z-bands SPI −1002 / Emergency −1001 / Friendly −999 / Hostile −998 / Neutral −997 / Unknown −996; category MapGroups + overlay-manager registration.
- `MBTilesInfo` classification (metadata `format` → imagery/vector/terrain; `tiles`-table schema check; zoom measured from tiles table, metadata distrusted; bounds from grid extents; 256 px tiles); `ImageryScanner` single-root + SPI probe + bounded recursion + ingest notifications; `LayerDownloader` service-driven download with per-level progress.
- Plugin registry structure, cert whitelist, per-plugin controllers, version incompatibility set, ~25 example plugins.

**Assumed** (supported by circumstantial evidence, not proven):
- The TAK-Product-Center mirror tracks the DoD repo (§0).
- MVT served from a SQLite spatial store (file existence only, internals untraced).
- The three-kind layer separation (§5) fully determines on-screen order (renderer internals untraced).

**Untested** (named in §6): native GL renderer draw order/labels/glyphs; tile-download resume/integrity; MVT internals; plugin load path end-to-end; CoT delete/chat/server-sync semantics; any on-device behavior.
