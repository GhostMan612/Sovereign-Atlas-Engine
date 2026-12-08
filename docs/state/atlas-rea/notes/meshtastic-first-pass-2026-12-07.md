# Meshtastic-Android — REA First Pass (for Sovereign Atlas Engine)

- **Source repo:** https://github.com/meshtastic/Meshtastic-Android (public, GPL-3.0-or-later)
- **Clone:** `~/workspace/atlas-rea/src/meshtastic-android` (shallow `--depth 1`)
- **HEAD read:** `57b484bcbdbb9cb9f32d8815983c1f66d981c13d`
- **HEAD date:** 2026-12-07 14:04:22 +0000
- **HEAD subject:** `fix(ui): derive SNR floor from active spreading factor (#8398)`
- **Version in tree:** `VERSION_NAME_BASE=2.8.6` (`config.properties`); latest release v2.8.5 (27 Nov 2026) per task brief
- **Read date:** 2026-12-07. READ-ONLY. No code copied into Atlas, nothing built, nothing modified.
- **Atlas comparison baseline:** audit `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md` and `docs/atlas-production/evidence/MESHTASTIC_LICENSING_AUDIT.md` (issue #16, baseline `ea9f03d`, 14 Nov 2026).

> License rule applied throughout: each pattern is labeled **generic pattern** (safe to reimplement from the idea) or **GPL implementation detail** (reimplement only from the idea, clean-room; do not copy code). Quoted snippets are a few lines at most, as evidence only.

## 0. Architecture at a glance (orientation)

The app is now Kotlin Multiplatform (KMP) + Compose Multiplatform, modularised (`core/*`, `feature/*`, `androidApp/`, `desktopApp/`, `webApp/`). Two Android map flavors exist side by side:

- **F-Droid flavor + desktop:** MapLibre via `org.maplibre.compose:maplibre-compose:0.21.0` (Compose wrapper over maplibre-native FFI — *not* the classic MapLibre Android SDK 13.x that Atlas uses). Entry: `androidApp/src/fdroid/kotlin/org/meshtastic/app/map/GetMapViewProvider.kt:22-38` → `MapLibreMapViewProvider`.
- **Google flavor:** Google Maps + its own offline PMTiles→MBTiles extractor (`androidApp/src/google/kotlin/org/meshtastic/app/map/offline/pmtiles/`).

Mesh radio is **not** hand-rolled BLE in the app: it consumes Meshtastic's own published SDK artifacts (`org.meshtastic:sdk-core`, `sdk-transport-ble`, etc., pinned `meshtastic-sdk = "0.7.0"`, `gradle/libs.versions.toml:120`) plus the protobuf artifact (`org.meshtastic:protobufs:2.8.3`, `gradle/libs.versions.toml:121,392-393`). The app's own code is the service/orchestration, packet dispatch, node DB, and UI around those artifacts.

---

## 1. LICENSING POSTURE (highest priority — maps to Atlas issue #16)

### 1.1 The headline: the app is GPL-3.0-or-later, so the protobuf artifact costs it nothing extra

- Root `LICENSE` is the verbatim GPL-3.0 text (`LICENSE:1-6` — "GNU GENERAL PUBLIC LICENSE / Version 3, 29 June 2007").
- `README.md:195`: "Copyright 2025-2026, Meshtastic LLC. GPL-3.0 license".
- Every source file carries the same GPL-3.0-or-later header, enforced by tooling, not convention:
  - Template: `config/spotless/copyright.kt` — "Copyright (c) $YEAR Meshtastic LLC … GNU General Public License … either version 3 of the License, or (at your option) any later version."
  - Detekt enforces the same pattern: `config/detekt/license.template` (regex `Copyright \(c\) 20\d{2} Meshtastic LLC`).
- **No `NOTICE` file exists** in the repo (verified: no `NOTICE*` at depth ≤ 2 outside `docs/`). Attribution is done in-app instead (see 1.4).

### 1.2 The protobufs are NOT vendored and NOT generated in-tree — they are a Maven dependency

- `gradle/libs.versions.toml:392-393`:
  ```
  # Meshtastic Protobufs SDK (Wire-generated KMP models from meshtastic/protobufs)
  meshtastic-protobufs = { module = "org.meshtastic:protobufs", version.ref = "meshtastic-protobufs" }
  ```
  with `meshtastic-protobufs = "2.8.3"` (line 121).
- `AGENTS.md` ("Never Touch Protos or Secrets"): "Protobuf models come from the upstream `org.meshtastic:protobufs` Maven dependency (pinned in `gradle/libs.versions.toml`) — bump the version upstream, never hand-edit generated proto."
- **Zero `.proto` files in the repo** (verified by `find`, excluding `docs/`). No generated protobuf code is checked in, so there are no generated-code license headers to inspect in-tree.
- The app imports the generated types directly, e.g. `core/repository/.../MeshDataHandler.kt:18` (`import org.meshtastic.proto.MeshPacket`) and `MeshDataHandlerImpl.kt:271-276` (`Position.ADAPTER.decodeOrNull(...)` — Wire runtime API).

### 1.3 The protobuf artifact itself is GPL-3.0 — verified independently of the app

- Upstream repo `meshtastic/protobufs`: GitHub API reports `"license": {"key": "gpl-3.0", "name": "GNU General Public License v3.0", "spdx_id": "GPL-3.0"}`.
- Maven Central `org.meshtastic:protobufs:2.8.3` (the exact version the app pins) lists "GNU General Public License, Version 3.0".
- JSR `@meshtastic/protobufs@2.8.3` lists license **GPL-3.0-only**.
- This is the same fact Atlas's issue #16 audit already records (573 Wire-generated classes in the Atlas SDK JAR derived from GPL-3.0 `.proto` inputs). The Meshtastic app sidesteps the entire question by being GPL-3.0-or-later itself: consuming a GPL-3.0-only artifact inside a GPL-3.0-or-later app is license-compatible, and the app's own distribution then just follows GPL-3.0-or-later rules (Corresponding Source, notices).

### 1.4 How the app attributes everything (the bar Atlas would have to clear)

- **About screen** (`feature/settings/src/commonMain/kotlin/org/meshtastic/feature/settings/AboutScreen.kt`):
  - `:80` `GITHUB_REPO_URL = "https://github.com/meshtastic/Meshtastic-Android"` — source link in-app.
  - `:83` `LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"` — license link in-app.
  - `:143` `onOpenLicense = { uriHandler.openUri(LICENSE_URL) }`; `:145` `CopyrightFooter()`.
  - `:225-232` `CopyrightFooter` renders `Res.string.copyright_notice`.
  - String: `core/resources/.../values/strings.xml:408` — `<string name="copyright_notice">Meshtastic® Copyright Meshtastic LLC</string>`.
  - String: `strings.xml:1118` — `<string name="license_notice">Free software under the GNU General Public License v3, with no warranty. You may redistribute it under the same license.</string>`.
- **Acknowledgements screen** (`feature/settings/src/commonMain/kotlin/org/meshtastic/feature/settings/AcknowledgementsScreen.kt:33-35,77`): renders the full third-party license list with mikepenz AboutLibraries KMP (`LibrariesContainer`, `produceLibraries`, per-library badges including license, built-in license dialog). The dependency list JSON is generated at build time by the AboutLibraries Gradle plugin (`build-logic/convention/.../AboutLibrariesConventionPlugin.kt:85` — tasks depend on `exportLibraryDefinitions`; release builds pass `aboutLibraries.release=true`). `config/aboutlibraries/licenses/` ships curated license texts including `GPL-3.0.json`. **Inference (not directly verified — the JSON is build-time generated):** the `org.meshtastic:protobufs` entry with its GPL-3.0 license would appear in this list automatically because it is a resolved runtime dependency.
- **Fork/rebrand rules, stated in the repo's own words** (`CONTRIBUTING.md:133-165` and `AGENTS.md` "forks_and_rebrands"): fork/rename/ship is allowed under GPL-3.0-or-later **provided** you keep `LICENSE` intact, publish Corresponding Source for every distributed binary (GPL §6d), keep every `Copyright (c) <year> Meshtastic LLC` header, say prominently that you modified the work and when (§5a), keep the About screen's copyright notice + source link with Meshtastic LLC named (§5d), keep the Acknowledgements screen, do **not** use the Meshtastic name/logo in your branding (GPL grants no trademark rights; "Works with Meshtastic® nodes" is allowed with ® on first mention, a non-affiliation statement, and a URL notice to trademark@meshtastic.org within 7 days), and use your own application ID, signing key, Firebase/Datadog projects.

### 1.5 What this means for Atlas issue #16 — what Atlas would have to do to clear the same bar

Atlas's audit already established the core facts; this pass confirms the upstream side and the compliance shape. Concretely, to match the posture of the shipping Meshtastic app, Atlas would need (this is a reading of the evidence, not legal advice):

1. **Pick the license outcome first.** The app's posture only works because the whole app is GPL-3.0-or-later. Atlas's audit (§1.3) already concluded: standalone `:atlas-sdk` as GPL-3.0 is technically feasible; the combined `:app` APKs are a **direct distribution blocker under GPL-3.0 §§5(c)/6** because they statically bundle 13 proprietary Google/Play AARs (Firebase Auth/Firestore transitives) that do not permit GPL sublicensing/Corresponding Source. Nothing in the Meshtastic app changes that — the Meshtastic app has an F-Droid flavor precisely to ship without proprietary Google bits (its MapLibre flavor is the F-Droid/desktop one; the Google flavor is a separate build). The Atlas parallel would be a de-Googled flavor (the audit's options B/C) or a GPL-compatible decoupling of the proprietary AARs.
2. **Stop treating the protobufs as a vendored detail.** The app never vendors/generates them; it pins a Maven coordinate. Atlas already consumes them via Wire the same way — the audit's gap is not the mechanism but the *license metadata*: Atlas's SDK JAR embeds 573 Wire classes with 0 `LICENSE`/`NOTICE` files and its published POM omits `<licenses>` and `<scm>`. The Meshtastic app's equivalent is covered by (a) its own GPL license + headers everywhere, (b) the About screen's source/license links, (c) the generated Acknowledgements list. Atlas would need the same three, plus POM `<licenses>`/`<scm>` if it publishes the SDK.
3. **Mind the generated-code KDoc.** Atlas's audit (§1.1) notes 105/107 Wire-generated files carry KDoc prose copied from upstream GPL-3.0 `.proto` comments. The Meshtastic app avoids this entirely by consuming the pre-generated Maven artifact instead of generating in-tree — a structural choice Atlas could mirror (depend on `org.meshtastic:protobufs` instead of Wire-generating from `.proto` files) if it wants the generated-source question to disappear. That is a **generic pattern** (dependency vs. vendored generation), not code.
4. **Trademarks are separate from copyright.** Even if Atlas clears GPL, the Meshtastic name/logo are trademarks of Meshtastic LLC; Atlas must not brand with them and must use the "Works with Meshtastic® nodes" form with the non-affiliation statement if it claims compatibility.

**License note for §1:** all of the above is factual reporting from files and public registry metadata. The compliance conclusions are the repo's own stated rules (`CONTRIBUTING.md`, `AGENTS.md`) and Atlas's own audit; they are not legal advice.

---

## 2. Mesh radio architecture (maps to: Atlas has no mesh code beyond the protobuf dep)

### 2.1 Transport: Kable BLE via Meshtastic's own SDK artifacts — generic pattern

- BLE constants: `core/ble/.../MeshtasticBleConstants.kt:21-38` — service UUID `6ba1b218-15a8-461f-9fa8-5dcae273eafd`, device-name pattern `^.*_([0-9a-fA-F]{4})$`, OTA service/characteristics. (These UUIDs are protocol facts, not copyrightable expression; **generic pattern**.)
- BLE implementation: `core/ble/.../KableBleConnection.kt:56-90` — wraps the Kable library (`peripheral.observe/read/write` on `characteristicOf(serviceUuid, characteristic.uuid)`; write type chosen from characteristic properties, `writeWithoutResponse` when supported). The actual GATT transport lives in `org.meshtastic:sdk-transport-ble` (Maven), not in this repo.
- BLE scan quota is a known platform constraint the app codes around: `feature/connections/.../ScannerViewModel.kt:901` ("Scan starts share one process-wide Android quota…"), and `feature/firmware/.../FirmwareUpdateTimings.kt:104`.

### 2.2 Service anchor: foreground service + orchestrator — generic pattern

- `core/service/src/androidMain/kotlin/org/meshtastic/core/service/MeshService.kt:56,125-152` — `MeshService : Service()` is a thin shell: `onCreate` starts `MeshServiceOrchestrator` (`:125-139`), `onStartCommand` enters foreground **first** (Android ~5 s watchdog, `:175-188`), then waits up to 5 s for the persisted device address from DataStore before deciding to stay or stop (`DEVICE_ADDRESS_SETTLE = 5.seconds`, `:149`, `scheduleDeviceAddressResolution()` `:215-244`). `START_STICKY`; partial wake lock with 30-min timeout (`WAKE_LOCK_TIMEOUT_MS`, `:139`); `onBind` returns null (started service, not bound, `:289`). **Generic pattern** — standard Android foreground-service hygiene, worth mirroring for Atlas's field-radio service.
- Packet admission/ownership hardening is recent: `CHANGELOG.md` cites `fix(lifecycle): harden packet admission and transport ownership (#6716)` and `fix(service): unwedge the inbound pipeline behind stale-Connected zombies (#6587)`.

### 2.3 Packet flow: SDK session stream → dispatch by PortNum → NodeManager / repositories — generic pattern

- Entry interface: `core/repository/.../RadioInterfaceService.kt:96-179` — `connect()`, `disconnect()`, `sendPaced(session, packet)`, `requestNodeDbRefresh(session)`, session-scoped `RadioClient`/`AdminApi` accessors, `RadioSessionAuthority` with per-session scopes. **Generic pattern** (session-scoped radio client).
- Dispatch: `core/data/.../manager/MeshDataHandlerImpl.kt:123-168` — `handleReceivedData(packet: MeshPacket, …)` → `dataMapper.toDataPacket(packet)` → `when (decoded.portnum)`:
  - `TEXT_MESSAGE_APP` → `handleTextMessage`, `NODE_STATUS_APP` → `handleNodeStatus`, `ALERT_APP` → persist, `WAYPOINT_APP` → `handleWaypoint`, `POSITION_APP` → `handlePosition`, `TELEMETRY_APP` → telemetry handler, `TRACEROUTE_APP` / `STORE_FORWARD_APP` / `NEIGHBORINFO_APP` / `MESH_BEACON_APP` etc. in `handleSpecializedDataPacket` (`:169-224`).
- Positions: `MeshDataHandlerImpl.kt:271-276` — `handlePosition` decodes `Position.ADAPTER.decodeOrNull(payload, Logger)` and hands it to `geofenceMonitor.onPositionReceived(...)`. The node-record update itself is in `NodeManagerImpl.handleReceivedPosition` (`core/data/.../manager/NodeManagerImpl.kt:582-622`): zero-position (0,0) is merged with the stored lat/lon rather than overwriting (so a position-less packet cannot teleport a node); timestamps are clamped to now; coarsened positions from precision-limited channels never clobber a more precise stored fix (`preservingKnownPrecision`, `:616`, and `:739-747` in `applySessionNodeFields` — "a stale SDK copy cannot overwrite a fixed position the app just wrote", issue #6360). Node identity/user comes from `installNodeInfo` / `applyNodeInfo` (`:792-797`). **Generic patterns:** port-based dispatch; never let a (0,0) or coarsened fix overwrite a better stored fix; clamp packet timestamps. **GPL implementation detail:** the exact merge code — reimplement from the idea.
- Waypoints: `MeshDataHandlerImpl.kt:278-303` — `handleWaypoint` decodes `Waypoint.ADAPTER`, validates icon code points at the trust boundary, enforces locked-waypoint ownership (`storedWaypointModifiableBy`, `:309-322` — rejects non-owner unlock/takeover replays), persists via `persistDataPacket`. **Generic pattern** (ownership check at ingest); the code is GPL detail.
- Offline caching of node data: nodes live in a Room database (`core/database/.../MeshtasticDatabase.kt` — `PRAGMA foreign_key_check`, `:270`; `DatabaseBackup.kt:57` — integrity-check on open, truncated-file detection). Node state is held in-memory in `NodeManagerImpl` (`nodeState`) and persisted on a schedule (`updateNodeAndSchedulePersistence`). MeshLog has bounded retention with a cleanup worker (`MeshLogCleanupWorker`, `MeshService` refs; `CHANGELOG.md` cites `fix(data): stop "1 hour" log retention from wiping the MeshLog table (#6635)`). **Generic pattern:** Room + in-memory projection + scheduled persistence; bounded log retention.

---

## 3. Offline map stack (maps to Atlas B2 / B7 / B9)

Two different offline implementations exist — one per flavor. This is the most directly useful section for Atlas.

### 3.1 Which map library (differs from Atlas — generic pattern, not a drop-in)

- F-Droid/desktop: **MapLibre via `maplibre-compose` 0.21.0** (`gradle/libs.versions.toml:80,229-236`): `org.maplibre.compose:maplibre-compose` + `maplibre-compose-material3` + native runtimes (`runtime-opengl-android`, Metal/Vulkan desktop runtimes). Comment at `:231-232`: "0.15.0 moved Android onto the same maplibre-native FFI stack as desktop, so the MapLibre Android SDK is no longer a transitive dependency". **Atlas uses classic MapLibre Android SDK 13.3.1** — the APIs differ (Compose `MapState`/`rememberMapState` vs. `MapView`/`MapboxMap`), so patterns transfer but code does not.
- Google flavor: Google Maps + custom offline PMTiles extractor (below).
- Basemap offline packs on the MapLibre flavor use the **native MapLibre `OfflineManager`** (per the comment in `feature/map-maplibre/.../terrain/OfflineTerrainRegion.kt:29`: "native `OfflineManager` already carries that bookkeeping"). The F-Droid `GetMapViewProvider.kt:35` notes "MapLibre's offline packs actually download here; on desktop they never do, so the default is off" — offline is opt-in per host (`offlineMapsSupported = false` default, `MapLibreMapViewProvider.kt:121-126`).

### 3.2 Google flavor: PMTiles → local `.mbtiles` regions — the B2/B7/B9 reference implementation (generic patterns)

Files: `androidApp/src/google/kotlin/org/meshtastic/app/map/offline/pmtiles/OfflineRegionStore.kt`, `OfflineRegionExtractor.kt`, `OfflineRegion.kt`, `OfflineRegionTileSet.kt`.

- **B2 (single canonical directory — the anti-pattern to Atlas's split):** `OfflineRegionStore.kt:27-32` — "Where downloaded offline regions live: one `.mbtiles` archive per region plus a JSON manifest of their metadata, all under `filesDir/offline_regions/`." One `baseDir`, one manifest, archives co-located. `DIRECTORY = "offline_regions"` (`:86-89`). Every mutating call takes one `Mutex` (`:35`). **Generic pattern:** one store, one dir, manifest + archives together.
- **B7 (atomic writes + orphan cleanup — directly applicable to Atlas):**
  - Manifest is **write-then-rename**: `OfflineRegionStore.kt:75-84` — write `manifest.json.tmp`, then `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)`; comment: "a process death mid-write leaves the untouched original (or a stray .tmp file), never a half-written manifest.json".
  - Corrupt manifest is treated as empty, not fatal (`readManifest`, `:63-73`).
  - Manifest is written **only after** a successful extraction, and the store-add is inside the same guarded block so an archive can never exist without a manifest entry (`OfflineRegionExtractor.kt:110-138`: "store.add stays inside the guard: the manifest write can throw too, and an archive with no manifest entry is an orphan nothing would ever delete").
  - Partial archive deleted on **both** failure paths: `IOException` → `archiveFile.delete()` + `Failed(IO_ERROR)`; `CancellationException` → delete + rethrow (`:130-146`).
  - Downloads serialized by one `downloadMutex` so two concurrent starts cannot both pass the quota precheck (`:76-79`).
  - **Generic patterns** (all safe to reimplement from the idea): manifest-last, atomic rename, delete-partial-on-failure/cancel, single download mutex.
- **B9 (quotas — directly applicable to Atlas):** `OfflineRegionExtractor.kt:194-204`:
  - `MAX_TILES_PER_REGION = 2_000`, `MAX_REGIONS = 10`, `MAX_TOTAL_BYTES = 300 MB`.
  - Pre-checks **before** any fetch, under the mutex: tile-count → `TILE_LIMIT_EXCEEDED`; region count → `REGION_LIMIT_EXCEEDED`; total bytes → `STORAGE_LIMIT_EXCEEDED` (`:80-100`).
  - Tile count is computed from bounds/zoom range *before* materializing the tile list (`OfflineRegionTileSet.tiles(bounds, zoomRange)`); one HTTP round trip per tile via PMTiles range requests (`Reader(RangeCheckedHttpChannel(url))`, `:168-190`); gzip tiles decompressed with a bound (`gunzipBounded(raw, MAX_DECOMPRESSED_TILE_BYTES)` — 16 MB cap, `:205`).
  - The cap rationale is documented in the class comment: one round trip per tile is why 2,000 is "far below iOS's 600,000"; coalescing requests is the named next step. Attribution is baked into the archive (`ATTRIBUTION = "© OpenStreetMap contributors, © Protomaps"`, `:208`).
  - **Generic patterns:** pre-count before fetch; three-axis quota (tiles/region, region count, total bytes); bounded decompression.
- Tile estimate shown to the user *before* download: `feature/map-maplibre/.../TileEstimate.kt:28-35` — `BoundingBox.tileCount(minZoom, maxZoom)` via standard slippy-map arithmetic ("a region that looks modest on screen can be thousands of tiles once a few zoom levels are included"). Download gate: `OfflineDownloadGate.kt:21-25` — `canDownloadOfflinePack(isReady, styleUrl, estimate)` requires storage `Ready` + non-null style + estimate > 0. **Generic patterns.**

### 3.3 Terrain offline store: single region, manifest-last, orphan purge (generic patterns)

- `feature/map-maplibre/.../terrain/OfflineTerrainRepository.kt` — owns **one** downloaded terrain region (deliberate: "Single region, not a list", `:48-60`; a new download deletes the old tiles+manifest *before* fetching, because staging side-by-side would double disk usage — a failed/cancelled download leaves nothing, by design).
- Manifest-last + orphan cleanup: `download()` (`:119-145`) writes the manifest only on `TerrainDownloadState.Complete`; `cleanUpOrphanedTiles()` (`:215-219`) deletes tiles with no manifest on next load ("can only be the result of a process death mid-download"); corrupt manifest → delete manifest + tiles (`readManifest`, `:227-244`).
- Download owns its own `CoroutineScope` (not the caller's/UI scope) so rotation/sheet-close cannot cancel it (`:80-88` — "A UI-scoped download … is cancelled the instant that UI goes away — closing the sheet, rotating the device — and TerrainRegionExtractor deletes every partial tile when cancelled"). `startDownload` is a no-op while a download runs (closes the double-tap window, `:147-165`).
- Tile quota: `feature/map-terrain/.../terrain/TerrainRegionExtractor.kt:82-83,202` — count tiles from corners *before* materializing; `MAX_TILES = 3_000`; over → `TILE_LIMIT_EXCEEDED` with nothing written. Tiles served to the renderer as `file://…/{z}/{x}/{y}.webp` from `<baseDir>/tiles/<source>/` (`OfflineTerrainRepository.kt:177-193`); storage dir is `filesDir/terrain/` on Android (`OfflineTerrainStorage.android.kt` — `TERRAIN_DIR = "terrain"`).
- **Caveat (not fully traced):** the Google flavor's `OfflineRegionStore.terrainDir(id)` is `filesDir/offline_regions/<id>/terrain` — a *per-region* terrain dir — while `OfflineTerrainRepository.default` uses `filesDir/terrain`. How the two are wired per flavor was not traced; do not assume they are the same store.

### 3.4 Positions → map markers / waypoints (generic pattern)

- `feature/map-maplibre/.../geojson/NodeFeatures.kt:43-56` — `nodesToFeatureCollection(nodes, myNodeNum)` projects `Node`s into a GeoJSON `FeatureCollection<Point>` for a clustered MapLibre source. Nodes without a usable fix are **dropped, never emitted at (0,0)** ("that is what produced the 'flying through the ocean' jump on the OSMdroid map", `:45-48`). Properties carry node num, names, favorite/online/self flags, colors as `#rrggbb`, `lastHeard`, precision radius (omitted when unknown — "0 is a real radius"), chip identity; co-located nodes stack (`stacksToFeatureCollection`, `:53-56`).
- Wiring: `feature/map-maplibre/.../MeshMap.kt:120-200` — `rememberMeshMapState` collects `viewModel.nodesWithPosition`, `waypoints`, `myNodeInfo` via `collectAsStateWithLifecycle()`, filters through `MapNodePolicy.visibleNodes`, draws `MeshMapNodeLayers` + `WaypointLayers` (gated on `filterState.showWaypoints`). Map frames the mesh once positions arrive (`frameOnNodes`, `:150-154`; `FrameOnce`, `:343`).
- **Generic patterns:** project DB rows → GeoJSON FeatureCollection for a clustered source; drop fix-less nodes; precision-radius-as-omitted-not-zero. The mapping code itself is GPL detail.

---

## 4. Lifecycle / rotation and heading (maps to Atlas C8 / C15)

### 4.1 C8 — rotation: camera survives via DataStore + ViewModel, not via the composable (generic pattern)

- `feature/map-maplibre/.../CameraPersistence.kt`:
  - `rememberRestoredCamera()` (`:41-56`) reads the stored camera from `SharedMapViewModel.awaitCameraPosition()` and hands it to `rememberMapState` as the **initial** camera — "a map created at the remembered position opens there instead of opening on a default and then moving" (maplibre-compose 0.16.0 made this possible).
  - `SaveCameraPosition()` (`:63-80`) persists via `snapshotFlow { mapState.cameraPosition.takeUnless { mapState.isCameraMoving } }.distinctUntilChanged()` — only when the camera is **settled**, "saving mid-gesture would store every frame of a pan".
  - The map screen blocks on both async loads before composing the map at all: `MapLibreMapViewProvider.kt:145-152` — "Both are null for the one frame before their stored value has been read from disk … The map must not open on a default and then jump".
- State ownership split (worth copying as a design rule): durable state (camera, nodes, waypoints, filters) lives in `SharedMapViewModel` / DataStore and survives rotation; **transient** screen state (`MapScreenState` — open dialogs, cluster list, planner open — `MapLibreMapViewProvider.kt:298-307`) is plain `remember { }` and is **lost** on rotation. The app accepts that tradeoff for dialogs; Atlas's C8 is about the map itself, and the app's answer for the map is: ViewModel + persisted camera, never composable-local state.
- Downloads survive rotation because they live in a repository-owned scope, not a UI scope (see §3.3, `OfflineTerrainRepository.kt:80-88`).
- **Generic patterns:** restore-as-initial-camera (no post-open jump); save-only-when-settled; repository-owned download scope.

### 4.2 C15 — heading/compass: throttled, lifecycle-gated, two-tier (generic pattern)

- Map heading: `MapLibreMapViewProvider.kt:463-540` — `rememberLocationControls()`: location/heading start **off** until the user presses follow (`rememberLocationState(enabled = following, provider = rememberDefaultLocationProvider(), headingProvider = rememberDefaultHeadingProvider())`); `BearingUpdate.TrackHeading` only while heading-lock is on, else `Ignore` (`:472-473`); compass button toggles heading-lock while following, otherwise straightens the map to north (`:420-429`). The heading provider is the GMS-free default — "fused location lives behind the separate `location-runtime-gms` artifact and must never enter an F-Droid build" (`:484-493`).
- HUD pose (AR/overlay) throttling: `feature/map/src/androidMain/kotlin/org/meshtastic/feature/map/hud/AndroidCameraPoseProvider.kt`:
  - `:49-55` — "Running hot, at most one pose per this long, the SENSOR_DELAY_UI period. The fused orientation provider ignores a slower requested period (measured on a Pixel 6a: 55 Hz when asked for 15), so the pose is thinned here." `REDUCED_INTERVAL_NS = 66_667_000L` (~15 Hz cap when hot).
  - `:165` — sensor delay drops from `SENSOR_DELAY_GAME` to `SENSOR_DELAY_UI` under thermal pressure (`reduced`); thermal watcher via `powerManager.watchThermal` (`:139-143`).
  - Rotation-vector sensor preferred, geomagnetic fallback (`:84-87`); `OneEuroQuaternionFilter` smoothing; heading accuracy from the rotation vector's 5th value, with uncalibrated-compass handling (`:217-239`); a gap longer than the filter threshold restarts the filter instead of sweeping ("the app was backgrounded", `OneEuroQuaternionFilter.kt:27`).
  - Sensor work runs on a dedicated `HandlerThread("mesh-view-pose")`, not main (`:70-80`); `awaitClose` stops/unregisters cleanly.
- Background gating: `CHANGELOG.md` cites `fix(node): stop compass updates while backgrounded (#6620)`. The exact mechanism of #6620 was **not** fully traced in this pass (see §6); the lifecycle-gated pieces above (follow-gated heading, `collectAsStateWithLifecycle`, dedicated-thread session with clean `awaitClose`) are the verified parts.
- **Generic patterns:** throttle sensor output to ~15 Hz when hot; thermal-based sensor-rate reduction; prefer rotation-vector, fall back to geomagnetic; smooth with a one-euro filter; run sensors off-main with clean teardown.

### 4.3 Location tracking scoped to visible lifecycle (C8-adjacent)

- `CHANGELOG.md`: `fix(map): scope location tracking to the visible lifecycle (#6602)` and `fix(map): reuse cluster items across camera recompositions (#6605)`. The map's location state is driven by `collectAsStateWithLifecycle()` throughout (`MeshMap.kt:157-160`, `MapLibreMapViewProvider.kt:250-253`). **Generic pattern.**

---

## 5. Release (maps to Atlas D-track)

- **targetSdk 37 / minSdk 26 / compileSdk 37 (minor 2)** — `config.properties`: `MIN_SDK=26`, `TARGET_SDK=37`, `COMPILE_SDK=37`, `COMPILE_SDK_MINOR=2`, `VERSION_NAME_BASE=2.8.6`. (Atlas D1 is targetSdk 35 — the app is already past the API 36 Play floor, so its targetSdk posture is the shape Atlas needs, just at 37.)
- **R8/minify: yes, release-only** — `build-logic/convention/.../AndroidApplicationConventionPlugin.kt:43-51`: release `isMinifyEnabled = true`, `isShrinkResources = true`, `proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), config/proguard/shared-rules.pro, "proguard-rules.pro")`; F-Droid adds `proguard-rules-fdroid.pro` (`androidApp/build.gradle.kts:142`). Debug disables PNG crunching, enables pseudo-locales. (Atlas D2: no minified release ever built — the app's shape is the template: minify+shrink in release only, shared rules file + per-flavor rules.)
- **16 KB page size (Atlas D3): partially verified.**
  - `CHANGELOG.md:577`: `fix(fdroid): ship 16 KB-compatible GeoPackage SQLite by @simulationstation (#6606)`.
  - **Not verified from this tree:** no `geopackage`/`gpkg` code or asset exists anywhere in the repo (grep-verified), so what #6606 changed mechanically could not be read here (shallow clone has only the HEAD commit; no per-PR diff). Plausible mechanism, **labeled inference**: the app pins `androidx.sqlite:sqlite-bundled:2.8.0-alpha04` (`gradle/libs.versions.toml:12,178-182`) — a bundled SQLite, which is the usual vehicle for a 16 KB-compatible SQLite on Android — but no `ndkVersion`, `-Wl,-z,max-page-size`, or `zipalign -c -P 16` check was found in Gradle files or CI config in this pass. Atlas D3's fix (pin NDK r28+, CI `zipalign -c -P 16` + `.so` alignment check) is **not** something the app demonstrates in-tree; do not cite the app as evidence for it.
- **Release process:** `RELEASE_PROCESS.md` exists at root; signing is fail-closed-ish — `androidApp/build.gradle.kts:148-152`: release is "Unsigned when keystore.properties is absent — a release must never carry the public debug key." Debug builds use a shared checked-in keystore (`CHANGELOG.md`: `fix(build): sign debug builds with a shared checked-in keystore (#6615)`).
- **Versioning:** single source in `config.properties` (`VERSION_CODE_OFFSET`, `VERSION_NAME_BASE`) — cf. Atlas D4 (four independent version literals).

---

## 6. What could NOT be verified

1. **PR #6606 mechanics (16 KB GeoPackage SQLite):** no geopackage code/assets in-tree; shallow clone has no history to diff. Only the changelog line exists. The bundled-SQLite link is inference.
2. **PR #6620 mechanics (stop compass updates while backgrounded):** changelog line only; the lifecycle-gating pieces in §4.2 are verified, the exact #6620 change site was not traced.
3. **AboutLibraries runtime content:** the generated `org.meshtastic:protobufs` GPL-3.0 entry in the Acknowledgements screen is inferred (build-time generated JSON; only `config/aboutlibraries/licenses/GPL-3.0.json` and the plugin wiring were read). A release build's exported JSON would confirm it.
4. **Basemap offline-pack internals on the MapLibre flavor:** pack create/list/delete go through native MapLibre `OfflineManager` (per code comment); the actual call sites were not traced in this pass — the Google flavor's PMTiles extractor (§3.2) is the fully-read offline implementation. The MapLibre flavor's pack listing/storage directory was not pinned down.
5. **Terrain store wiring per flavor:** `filesDir/terrain/` (shared `OfflineTerrainRepository.default`) vs. `filesDir/offline_regions/<id>/terrain` (per-region, `OfflineRegionStore`) — how the two are wired per flavor was not traced.
6. **SDK internals:** packet decode, NodeDB sync, BLE GATT session management, and reconnection live in `org.meshtastic:sdk-core` / `sdk-transport-ble` 0.7.0 (Maven artifacts, source not in this repo). Only the app's seams around them were read.
7. **No runtime behavior was observed:** no build, no install, no device run. All findings are static reads. In particular, rotation survival and compass throttling were verified from code structure, not by rotating a device.
8. **Wire migration state:** `CHANGELOG.md` references a Wire migration (`fix(debug): restore node ID hex annotations broken by the Wire migration (#6532)`); the app consumes Wire-generated models via the Maven artifact, so no generated sources exist in-tree to compare against Atlas's 107 Wire-generated files.

---

## 7. Pattern index (Atlas finding → Meshtastic pattern → license note)

| Atlas finding | Meshtastic pattern (file:line) | License note |
|---|---|---|
| #16 Meshtastic licensing (distribution blocker) | Whole app GPL-3.0-or-later; protobufs as Maven dep `org.meshtastic:protobufs:2.8.3` (`gradle/libs.versions.toml:121,392-393`); GPL headers enforced by Spotless/Detekt (`config/spotless/copyright.kt`, `config/detekt/license.template`); About screen source+license links + copyright footer (`AboutScreen.kt:80-83,225-232`); generated Acknowledgements list (`AcknowledgementsScreen.kt:33-77`); fork rules in `CONTRIBUTING.md:133-165` | The *posture* is the finding: Atlas must either go GPL (and then solve the 13 proprietary Play AARs, e.g. a de-Googled flavor like the app's F-Droid flavor) or stop depending on the GPL artifact. The app's own compliance shape (headers + About links + Acknowledgements) is a **generic pattern**; its text is GPL detail — do not copy the header text verbatim into Atlas files that are not GPL (Atlas files carry their own headers). |
| B2 tile cache vs map repository directories | One store, one dir: `filesDir/offline_regions/` + co-located `manifest.json` (`OfflineRegionStore.kt:27-32,86-89`); terrain `filesDir/terrain/` (`OfflineTerrainStorage.android.kt`) | Generic pattern |
| B7 download integrity / atomic writes | Manifest-last; atomic write-then-rename (`OfflineRegionStore.kt:75-84`); corrupt manifest → empty, never fatal (`:63-73`); partial archive deleted on failure *and* cancel (`OfflineRegionExtractor.kt:130-146`); orphan tiles purged when manifest missing (`OfflineTerrainRepository.kt:215-219`); single download mutex (`OfflineRegionExtractor.kt:76-79`) | Generic patterns |
| B9 tile quota | Pre-count before fetch; 3-axis quota 2,000 tiles/region, 10 regions, 300 MB (`OfflineRegionExtractor.kt:80-100,194-204`); terrain 3,000 tiles, counted before materializing (`TerrainRegionExtractor.kt:82-83,202`); user-facing estimate before download (`TileEstimate.kt:28-35`); gate (`OfflineDownloadGate.kt:21-25`) | Generic patterns |
| C8 rotation drops map state | Camera persisted to DataStore, restored as *initial* camera before first frame (`CameraPersistence.kt:41-80`); map waits for stored values before composing (`MapLibreMapViewProvider.kt:145-152`); durable state in ViewModel, transient dialog state in `remember` (accepted loss); downloads in repository-owned scope (`OfflineTerrainRepository.kt:80-88`) | Generic patterns |
| C15 heading throttle | ~15 Hz pose cap when hot (`AndroidCameraPoseProvider.kt:49-55`); thermal sensor-rate reduction (`:139-165`); follow-gated heading + `BearingUpdate` (`MapLibreMapViewProvider.kt:472-493`); sensors on dedicated thread with clean teardown (`AndroidCameraPoseProvider.kt:70-80`) | Generic patterns |
| D-track release / 16 KB | targetSdk 37, minSdk 26 (`config.properties`); R8 minify+shrink in release only (`AndroidApplicationConventionPlugin.kt:43-51`); 16 KB: changelog-only evidence (#6606), mechanism unverified — see §5/§6 | Generic patterns; 16 KB not demonstrated in-tree |
| (Atlas has no mesh code) | BLE via Kable + Meshtastic SDK artifacts (`KableBleConnection.kt:56-90`); foreground service + orchestrator (`MeshService.kt:56-152`); PortNum dispatch (`MeshDataHandlerImpl.kt:123-224`); position merge that never lets (0,0)/coarsened fixes clobber better fixes (`NodeManagerImpl.kt:582-622,739-747`); nodes→GeoJSON clustered source, fix-less nodes dropped (`NodeFeatures.kt:43-56`) | Generic patterns; all code is GPL detail — reimplement from the idea only |
