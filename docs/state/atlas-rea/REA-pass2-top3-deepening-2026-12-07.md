# Sovereign Atlas Engine — REA Pass 2 (decomp-REA): Top-3 Deepening

- **Date:** 7 Dec 2026 (evening, CST)
- **Repo:** GhostMan612/Sovereign-Atlas-Engine, main `a937bd2`
- **Lens:** adversarial audit 4 Dec 2026 (3 blockers, 29 majors, 67 findings) + `~/workspace/atlas-reconciliation/PROGRESS.md`
- **Method:** read-only research. No builds, commits, pushes, PRs, merges. Nothing copied into any repo — all findings ideas-only, described as behavioral specs with file:line citations. No candidate source code pasted.
- **Pass-1 base:** `~/workspace/atlas-rea/REA-top10-and-top3-first-pass-2026-12-07.md` + `notes/{osmand,organicmaps,meshtastic}-first-pass-2026-12-07.md`. This pass deepens only the §7/§6 gaps pass 1 left open; it does not redo pass 1.
- **Re-dispatch note:** first pass-2 attempt died in a daemon restart with no surviving work; this is a fresh start from the pass-1 HEADs.
- **No HTTP 429 encountered** anywhere in this pass; no check was abandoned for rate limiting.

## HEADs checked, and drift during the pass

| App | Pass-1 HEAD | Live HEAD at pass-2 check (gh api) | Drift |
|---|---|---|---|
| OsmAnd (osmandapp/OsmAnd, master) | `54846c9` (7 Dec 13:48Z) | `f16205b` (7 Dec 19:16:26Z, "Merge PR #27452 remove low-value tests"); `pushed_at` 2026-12-07T19:16:29Z | ~5.5 h of commits after the pass-1 snapshot. Pass read at `54846c9`; not remapped. |
| Organic Maps (organicmaps/organicmaps, master) | `389c466` (5 Dec 01:56 +0300) | `389c466` still HEAD; `pushed_at` 2026-12-07T13:00:21Z | None. |
| Meshtastic app (meshtastic/Meshtastic-Android, main) | `57b484b` (7 Dec 14:04Z) | `3801d9c` (7 Dec 19:21:51Z, #8445 "label the firmware notice's button Update"); `pushed_at` 2026-12-07T19:40:21Z | ~5 h of commits after the pass-1 snapshot. Pass read at `57b484b`; not remapped. |

Local clones verified at the pass-1 HEADs before reading (`~/workspace/atlas-rea/src/{osmand,organicmaps,meshtastic-android}`).

## License verdicts (re-verified live 7 Dec 2026, file text read — not the API SPDX field)

| App | Verdict | Evidence |
|---|---|---|
| OsmAnd | **GPLv3 (code); CC-BY-NC-ND 4.0 (artwork); some artwork proprietary** — unchanged from pass 1 | `LICENSE` read live via `gh api repos/osmandapp/OsmAnd/contents/LICENSE`: "The code in this repository is covered by *GPLv3* … artwork … CC-BY-NC-ND 4.0 … some artwork uses a proprietary license." © 2010–2026 OsmAnd BV. API `license.spdx_id` still `NOASSERTION` (size 18882) — the file text is decisive. No OsmAnd code may be pasted into Atlas; patterns only, clean-room. |
| Organic Maps | **Apache 2.0** — unchanged | `LICENSE` read live: "Apache License / Version 2.0, January 2004". API SPDX still `NOASSERTION` (size 10280). Most permissive in the set; attribution/notice kept if any OM-derived structure is adapted; code still not pasted. |
| Meshtastic app | **GPL-3.0-or-later** — unchanged | `LICENSE` read live: verbatim GPL-3.0 text (size 35148); API `spdx_id` `GPL-3.0`. Upstream `meshtastic/protobufs` re-verified live: API `spdx_id` `GPL-3.0`, HEAD `baf8ce9` (7 Dec 19:23Z). App pins `org.meshtastic:protobufs:2.8.3` (`gradle/libs.versions.toml:121`, reconfirmed in the current tree). |

Atlas has NO repo-level LICENSE file (verified, per task brief) — default all rights reserved. That is the standing context for every pattern below: ideas may be reimplemented, GPL code must never be pasted, and any OM-derived structure keeps its notice.

## Atlas decision status used for mapping (from `~/workspace/atlas-reconciliation/PROGRESS.md`)

G1 KML style model (A2/P12) OPEN — specced, blocked on G1. G2 DECIDED 6 Dec 2026: canonical MBTiles dir is EXTERNAL `getExternalFilesDir("mbtiles")`. G3 glyph/sprite sourcing (B6/P7) OPEN — specced, blocked on G3. G5 `addLayerBelow` device verdict (C5/P20) OPEN — specced, blocked on G5. Issue #16 Meshtastic licensing is LEGAL: note only, never touch. P24 (D2/D3) Gradle half DONE, PR #47 CI green.

---

## 1. OsmAnd — pass-1 §7 gaps

### 1.1 Tile-expiry rule in TilesCache — CLOSED (verified)

- **Rule is per-source, opt-in, mtime-based; default is never-expire.** `ITileSource.getExpirationTimeMillis()` (`OsmAnd-java/.../map/ITileSource.java:30`); default `expirationTimeMillis = -1` (`TileSourceManager.java:112`); set from the tile-source XML in minutes (`:298-305`, negative minutes → -1).
- `TilesCache.isExpired` (`OsmAnd/.../resources/TilesCache.java:213-225`): expired iff `expirationTimeMillis != -1` AND a URL exists AND `now - tileLastModified > expirationTimeMillis`. The `timestamp` threaded through `getTileForMap(..., timestamp)` is an access-time stamp for LRU ordering, not a TTL.
- **In-memory eviction is LRU-ish, not expiry:** `maxCacheSize = 30` (`TilesCache.java:32`; `BitmapTilesCache.java:27` overrides to 28); when over size, `clearTiles()` (`:247-255`) sorts by `accessTime` and drops the oldest half.
- **On-disk expiry for SQLite tile stores:** `SQLiteTileSource.clearOld()` (`SQLiteTileSource.java:745-758`): `DELETE FROM tiles WHERE time < (now - expiration)` + `VACUUM`; a failed cleanup is logged and never crashes the app. No-op when expiration ≤ 0 or DB read-only.
- **Atlas mapping (B7/B9):** OsmAnd has no session quota and no global TTL — expiry is a per-source configuration. Atlas's B9 (quota never resets) still has no OsmAnd counterpart; the portable pattern is "expiry as a declared property of the tile source, enforced at read + swept on disk, failure logged not fatal." Generic pattern.

### 1.2 Whether indexes.xml is server-signed — CLOSED: no such file, no signature (verified)

- **There is no `indexes.xml` anywhere in the repo.** Repo-wide grep for `indexes.xml` across Java/Kotlin/C++ sources: zero hits.
- The server index is fetched as **gzip XML over HTTPS**: `https://download.osmand.net/get_indexes?gzip&<version params>` (`OsmAndAppCustomization.java:192-195`, `INDEX_DOWNLOAD_DOMAIN = "download.osmand.net"` in `IndexConstants.java:77`). `DownloadOsmandIndexesHelper.downloadIndexesListFromInternet` (`:280-330`) parses it with `XmlPullParser` over `GZIPInputStream` — no signature field is read or consumed; entries carry only `contentSize`/`dateModified` (pass 1).
- **Signature/hash grep across the download + resources dirs** (`signature|verify|pgp|gpg|sha256|sha-256|checksum|md5`): zero hits except an MD5 dedupe of two migration files (`MergeAssetFilesVersionAlgorithm.java:74-76`). No verification step exists in the download path.
- **Verdict:** trust is TLS transport + server `contentSize`/`dateModified` only. **Atlas mapping (B7):** OsmAnd provides no precedent for a signed index; Atlas's P8 manifest-hash design remains an addition, not a precedent. Generic observation, not a defect to copy.

### 1.3 GPX cap in native/track-render paths — CLOSED for JVM layers; native residual untestable

- **No vertex/point cap exists in any Java/Kotlin/shared path searched.** `ImportGpx.kt`, `GPXUtilities.java` (pass 1), `GPXLayer.java` (only constant is `MAX_SUPPORTED_TRACK_WIDTH_DP = 48`, `:116` — a rendering width cap), `CachedTrack.java` — no count cap, no truncation, no dropped-point accounting anywhere.
- **What the render path does instead: zoom-dependent simplification, cached per zoom+palette.** `CachedTrack.getSimplifiedTrackSegments(zoom, …)` (`CachedTrack.java:143-167`) builds segments from `RouteColorize.getSimplifiedResult(zoom)` and caches them under a `zoom_scaleType_palette` key; `GPXLayer.getCachedSegments(..., simplify)` (`GPXLayer.java:1502-1508`) selects simplified vs full segments. Simplification is colorization-driven decimation for drawing, not a data cap — the full point list is still held in the `GpxFile`.
- The only count-bounded reads found are pagination, not caps: AIDL `getGpxPoints(file, offset, limit)` (`OsmandAidlApi.java:2024-2036`) and Android Auto content limits (`TracksScreen.kt:132`, `FavoritesScreen.java:112`).
- **Residual (untestable):** the native `OsmAndCore` renderer is not in this clone — no `OsmAndCore` directory, no `.gitmodules` entry in the shallow clone — so a cap hiding in native track rendering cannot be excluded from here. **Atlas mapping (A5):** OsmAnd offers no cap model and no truncation-signalling model; Atlas's P15 truncation accounting stays ahead. The zoom-keyed simplification cache is a generic pattern for render-time decimation.

### 1.4 Glyph/sprite handling in the native renderer — CLOSED as "no MapLibre analogue in the Java/Kotlin layer" (verified)

- **Zero hits for `glyph|sprite` across `OsmAnd/src`, `OsmAnd-java/src`, `OsmAnd-shared/src`.** There is no glyph/sprite code in any JVM/Kotlin layer to read.
- Fonts and icons are **external resources**, collected at build time from `../../resources` via the `collectExternalResources` Gradle task (repo `AGENTS.md` §6; `OsmAnd/build.gradle` task wiring). They are not in this repo.
- The only Java-side text rendering is the legacy canvas path: `TextRenderer.java:55-67` uses Android `Typeface.create(DROID_SERIF, …)` variants. Vector label/icon rendering lives in native `OsmAndCore` (C++ via JNI, per repo `AGENTS.md` §1) — absent from this clone, internals unverifiable here.
- **Atlas mapping (B6/C2, G3):** still no precedent. G3 stays a Glenn decision with the Geo book + P7 spec as the only sources. The portable observation is negative and still useful: OsmAnd's answer to glyphs/sprites is "ship them as versioned build-time assets from outside the code repo," the same shape OM uses (§2.4 of pass 1).

### OsmAnd — gaps closed vs remaining

- Closed: tile-expiry rule; indexes.xml signing (answered: no file, no signature); GPX cap in JVM/track-render paths; glyph/sprite MapLibre analogue (answered: none exists in the JVM layer).
- Remaining unverifiable: native `OsmAndCore` internals (glyph/sprite rasterization, any native track cap, live/delta `.obf` format) — the native core is not in the shallow clone and was out of scope; a full clone with submodules + C++ read would be needed, and it would still have no MapLibre analogue for Atlas.

---

## 2. Organic Maps — pass-1 gaps

### 2.1 16 KB alignment as deliberate policy — CLOSED as "not a deliberate policy" (verified)

- **Zero hits** for `max-page-size|zipalign|16 KB|16KB|page-size|pageSize` across `android/`, `tools/`, `.github/` (Gradle, properties, YAML, CMake, shell, docs).
- What exists: **NDK 29.0.14206865 pinned** (`android/gradle.properties:4`, applied via `android/groovy/common-config.gradle:6`). NDK r28+ defaults native code to 16 KB page alignment — that is general toolchain behavior (assumed, not verified in-repo); OM never states it, flags it, or checks it.
- Release CI (`.github/workflows/android-release.yaml`, 264 lines) builds Google/Huawei AABs + a web APK and publishes a SHA-256 (`:223-227`); it contains **no `zipalign -c -P 16` step and no `.so` alignment check**.
- **Atlas mapping (D3):** OM cannot be cited as evidence for a deliberate 16 KB policy. The NDK-29 pin is the only mechanism, and it is inherited, not asserted. P24's CI `zipalign -c -P 16` + `.so` check remains Atlas's own addition. Generic pattern at most: "pin a modern NDK and let the toolchain align" — weak evidence, label it as such.

### 2.2 The full onLowMemory path — CLOSED (verified end to end)

- **There is no `onLowMemory` override on the map activity.** `MwmActivity` overrides **`onTrimMemory`** (`android/app/src/main/java/app/organicmaps/MwmActivity.java:2271-2277`): logs, and if `level >= TRIM_MEMORY_RUNNING_LOW && level != TRIM_MEMORY_UI_HIDDEN`, calls `Framework.nativeMemoryWarning()`.
- `MapController` (`android/sdk/.../MapController.java`, `DefaultLifecycleObserver`) forwards **only** `onStart/onResume/onPause/onStop/onDestroy` to the native `Map` — it has no memory callback at all.
- The only other `onLowMemory` in the Android tree is a no-op log: `NavigationService.onLowMemory()` (`android/libs/routing/.../NavigationService.java:202`).
- Native end: `Framework::MemoryWarning()` (`libs/map/framework.cpp:1502-1506`) logs and calls `ClearAllCaches()` + `SharedBufferManager::Instance().ClearReserved()`. `ClearAllCaches()` (`:1468-1474`) clears the features fetcher, info-getter, search API, and terrain-provider caches. **Notably, no drape/GPU texture or glyph cache is evicted on this path.**
- Corroboration from repo `AGENTS.md` (Error handling policy): downloads are hash-verified when a hash is available and otherwise trusted; on-disk corruption is out of scope *except* `RegisterAllMaps()` must survive broken files.
- **Atlas mapping (C12):** the portable shape is "activity trim → one native memory-warning entry point → clear data caches (not GPU resources)." Atlas still needs its own `mapView.onLowMemory()` forward — OM has no equivalent call to copy, and its path deliberately does not touch the renderer. Generic pattern.

### 2.3 Glyph-missing-from-every-font rendering — CLOSED (verified, test-pinned)

- **Behavior: an explicit `.notdef` box, never a silent drop.** `GlyphManager::ShapeText` (`libs/drape/glyph_manager.cpp:940-980`): a codepoint with no font stays in the pending/current run and HarfBuzz emits glyph id 0 (`.notdef`) in that run's font; if *no* codepoint in the segment has a font, the whole segment is shaped with deterministic font 0 so unsupported visible characters still emit `.notdef`. Each missing codepoint is logged once (`m_loggedMissingChars`, `LOG(LWARNING, ("No font for codepoint", …))`).
- **Fallback chain:** per-script CJK resolution with a face-0 fallback (`glyph_manager.cpp:303-314`, `CJKResolver::FallbackChain`, "CJK no chain match … fallback to face 0"). `FT_Load_Glyph` failure returns null so the caller emits zero-bearing fallback metrics (`:544` region, pass 1).
- **Tests pin the behavior:** `libs/drape/drape_tests/glyph_mng_tests.cpp:432-433` ("HB then emits glyph id 0 (.notdef), so the label shows an explicit missing-glyph box instead of silently dropping the original character"), `:456-479` — leading/trailing/inner/only unmapped codepoints each emit exactly one extra `.notdef`. Labels additionally wait for glyphs via `AreGlyphsReady` (`text_handle.cpp:54`).
- **Atlas mapping (B6/G3):** the `.notdef-box-never-drop` rule plus once-per-codepoint logging is a portable behavioral spec for Atlas's glyph fallback — the single most transferable G3-adjacent finding in this pass. Generic pattern; OM's HarfBuzz/FreeType machinery is implementation detail.

### 2.4 version.sh single-source versioning mechanics — CLOSED, fully confirmed (verified)

- **Mechanics** (`tools/unix/version.sh`, read in full): `init()` derives `DATE` + `COUNT` from git — committer dates, `TZ=UTC0 git log --max-count=128 --pretty=format:%cd --date=iso-local | cut -d' ' -f 1 | sort | uniq -c | tail -1` (committer date, not author date, so rebased old PRs don't change the day's count). Archive/non-git fallback: `COUNT=0`, date=today, `GIT_HASH=00000000`. `android_name` = `<date>-<count>`; `android_code` = `YYMMDDCC` (Play `versionCode` ceiling `21_00_00_00_00` documented in comments); `ios_version`/`ios_build`, `qt_version`/`qt_int_version`, `windows_version` all derive from the same `DATE`/`COUNT`/`GIT_HASH`.
- **Consumption, verified both platforms:** Android — `android/build.gradle:31-39`, `getVersion()` runs `version.sh android_code` / `android_name` at configuration time into `rootProject.ext` `versionCode`/`versionName`. iOS — `xcode/fastlane/Fastfile:105-106` calls `version.sh ios_version` / `ios_build`.
- **Atlas mapping (D4):** the one-script-single-source shape is confirmed as the precedent for P25's single-version-source half. Atlas needs a SemVer/tag-derived scheme rather than OM's date+count encoding, but the *shape* (one script, every platform consumes it, no literals elsewhere) holds. Generic pattern.

### Organic Maps — gaps closed vs remaining

- Closed: all four — 16 KB policy (answered: none, toolchain-inherited only); full `onLowMemory` path; glyph-missing behavior; `version.sh` mechanics.
- Remaining unverifiable: device behavior (deadband feel, foldable config-changes path, real APK size); whether the NDK-29-inherited 16 KB alignment actually holds for OM's shipped `.so` files (no CI check exists to confirm it — would need `zipalign -c -P 16` + `readelf` on a release APK).

---

## 3. Meshtastic app — pass-1 §6 gaps

### 3.1 MapLibre-flavor OfflineManager pack internals — CLOSED to the repo boundary (verified)

- **The app never touches native `OfflineManager` directly.** All pack operations go through `maplibre-compose` 0.21.0's `OfflineStorage`, obtained as `DefaultMapRuntime.instance.offlineStorage` (`feature/map-maplibre/.../component/OfflineMapsSection.nonWeb.kt:93-95`). The only `OfflineManager` mentions in the repo are comments (`OfflineTerrainRegion.kt:29`, `OfflineTerrainSection.kt:77`).
- **Traced call sites (all in `OfflineMapsSection.nonWeb.kt` unless noted):**
  - State: `manager.state.collectAsStateWithLifecycle()` → `OfflineStorageState` (`Loading` / `Ready(packs)` / `Failed(cause)`) (`:95-96`); failure surfaces the upstream message verbatim (`:134-143`).
  - Create: `manager.downloadVisibleArea(target, pixelRatio)` (`:114`) → `OfflineStorage.create(OfflinePackDefinition.TilePyramid(styleUrl, bounds, pixelRatio, minZoom, maxZoom))` (`:269-287`). A created pack is **paused** and stays paused until the user presses play — `resume` is deliberately not called at creation (`:267-268`).
  - Resume/delete: `manager.resume(pack)` / `manager.delete(pack)` from the pack row (`:165-166`); resume is dispatched off the frame path onto the IO dispatcher.
  - Progress: per-pack `pack.downloadProgress` flow (`:203`); cache usage summed in `CacheUsage.kt` (`rememberCacheUsage(packs: Set<OfflinePack>)`).
  - Zoom range: current level plus a couple deeper (`:355+`); the download gate is `canDownloadOfflinePack` (`OfflineDownloadGate.kt:24`, pass 1).
- **Desktop caveat, verified in-repo:** the native `OfflinePack` API compiles on every target but **silently downloads nothing on Desktop** — it will create and list a pack and never fetch a tile (`feature/map-maplibre/README.md:55-56`; `OfflineTerrainSection.kt:77`). Hence `offlineMapsSupported = false` by default (`MapLibreMapViewProvider.kt:106-111`).
- **Beyond the repo boundary (untestable):** the native `OfflineManager` itself, the pack storage directory, and the tile-fetch implementation live inside the `org.maplibre.compose:maplibre-compose:0.21.0` Maven artifact (`org.maplibre.compose.offline.*`) — Maven artifacts only, no source in-repo. **Atlas mapping (B2/B7/B9):** the app-side pattern (state-flow packs, create-paused + explicit resume, pre-count estimate, failure surfaced verbatim) is fully traceable and generic; storage internals are not. Atlas uses classic MapLibre SDK 13.3.1, not maplibre-compose, so the API names do not transfer — only the state machine shape does.

### 3.2 PR #6606 mechanics — CLOSED via GitHub API, with a correction to pass 1

- **PR #6606, "fix(fdroid): ship 16 KB-compatible GeoPackage SQLite", merged 11 Aug 2026** (merge commit `9f76631`), 2 files, +6/−0, label `bugfix`, head branch `agent/fix-fdroid-16k-page-size`.
- **Diff (via API):** `gradle/libs.versions.toml` adds `geopackage-android = "6.7.5"`; `androidApp/build.gradle.kts` adds `fdroidImplementation(libs.geopackage.android)` with the ORMLite exclusion and `because("6.7.5 depends on 16 KB page-size compatible SQLite Android Bindings")`.
- **Mechanism (PR body, verified):** `osmdroid-geopackage:6.1.20` resolved `sqlite-android:3440200`, whose arm64-v8a/x86_64 `libsqliteX.so` used 4 KB ELF `LOAD` alignment, so Android reported the F-Droid APK as not 16 KB compatible even with correct ZIP alignment. GeoPackage 6.7.5 moves the SQLite Android Bindings dependency to `3500400`, which uses 16 KB ELF alignment on both 64-bit ABIs. PR testing: `zipalign -c -P 16 -v 4` passes; `llvm-readelf -lW` confirms `0x4000` `LOAD` alignment on every arm64 native lib including `libsqliteX.so` (was `0x1000`); Pixel 7a A/B install on Android 16: prior APK `pageSizeCompat=4` + compatibility warning, fixed APK `pageSizeCompat=0`, no warning.
- **Correction to pass 1:** the fix **no longer exists in-tree**. `osmdroid` is gone — `docs/en/developer.md:55` (Aug 2026): "New module `feature/map-maplibre`: the F-Droid flavor and Desktop now render every map surface … through `maplibre-compose` …, and `osmdroid` is gone." Repo-wide grep finds `osmdroid`/`geopackage` only in `.coderabbit.yaml` and `docs/en/developer.md`; no `osmdroid`/`geopackage` entry in any `.toml`/`.kts` (checked the live `main` `libs.versions.toml` via API too). The patched dependency was removed with the renderer migration. `androidx.sqlite:sqlite-bundled:2.8.0-alpha04` is still pinned (`libs.versions.toml:12,178-182`) — that is the Room driver, not the #6606 artifact.
- **Atlas mapping (D3):** do NOT cite the app as current 16 KB evidence. The portable lesson is the *method* (pin a 16 KB-aligned native dependency; verify with `zipalign -c -P 16` + `llvm-readelf` + a device `pageSizeCompat` check) — which is exactly the shape P24's CI check should take. The pass-1 inference ("bundled SQLite is the usual vehicle") is superseded: the vehicle was the GeoPackage override, and it is gone.

### 3.3 PR #6620 mechanics — CLOSED via GitHub API

- **PR #6620, "fix(node): stop compass updates while backgrounded", merged 12 Aug 2026** (merge commit `9613ba9`), 6 files, +276/−42, label `bugfix`, head branch `fix/compass-visible-lifecycle`.
- **Root cause (PR body, verified):** opening the node compass called `CompassViewModel.start()` immediately; its only cleanup hooks were bottom-sheet dismissal and composition disposal — but pressing Home leaves the composition alive, so the ViewModel kept its 1-second GPS/network location flow and motion-sensor listener registered while backgrounded.
- **Fix (diff, verified):** a shared `ActiveWhileStarted` lifecycle primitive moved to `:core:ui` (`ActiveWhileStarted.kt`: `LifecycleStartEffect`, cleanup invoked synchronously on `ON_STOP` via `onStopOrDispose`, `restartKeys` support); `CompassViewModel.stop()` cancels `updatesJob` immediately, with provider listeners unregistered by their `awaitClose` handlers as cancellation propagates; `NodeDetailScreens.kt` wires compass start/stop through `ActiveWhileStarted(targetNode, displayUnits, viewModel)` so backgrounding stops updates and returning restarts them for the same selection; the Google-flavor `MapView` location tracking was moved onto the same primitive. Tests: new `NodeDetailCompassLifecycleTest` (209 lines) + expanded `ActiveWhileStartedTest`.
- **Atlas mapping (C15/C8):** the "Home leaves the composition alive" trap is directly relevant to Atlas's Compose map — sensor work must be lifecycle-gated (STARTED), not disposal-gated. Generic pattern; the `ActiveWhileStarted` shape (effect + synchronous ON_STOP cleanup) is the liftable idea.

### 3.4 AboutLibraries JSON actually listing the protobufs entry — CLOSED as "structurally guaranteed, runtime content untested"

- **Generation config verified** (`build-logic/convention/.../AboutLibrariesConventionPlugin.kt`, read in full): the AboutLibraries Gradle plugin is applied; `offlineMode=true` unless `aboutLibraries.release=true` (release builds fetch remote licenses with a per-step `GITHUB_TOKEN`); curated license texts live in `config/aboutlibraries/` (incl. `GPL-3.0.json`; `libraries/` holds only a `noto-emoji.json` override — no protobufs override); `exportLibraryDefinitions` generates `src/main/resources/aboutlibraries.json`, wired as a dependency of every `process*Resources` task; the file is **gitignored and generated fresh each build**.
- **Why the entry is structurally guaranteed:** the plugin collects the resolved dependency graph, and `org.meshtastic:protobufs:2.8.3` is a resolved runtime dependency (pin reconfirmed in the current tree, `libs.versions.toml:121,392-393`). Its GPL-3.0 license text is therefore produced automatically, with the curated `GPL-3.0.json` as the offline body.
- **Why it stays untested:** no generated JSON exists anywhere in the repo (gitignored, build-time only) and no build was run in this read-only pass. A release build's exported JSON would confirm the listing. **Atlas mapping (#16):** the compliance shape (headers + About links + generated Acknowledgements) is unchanged from pass 1; the protobufs-listing leg moves from "inferred" to "structurally guaranteed, runtime content untested." Nothing here changes the #16 conclusion: go-GPL (then solve the 13 proprietary Play AARs, e.g. a de-Googled flavor like the app's F-Droid flavor) or stop depending on the GPL artifact — plus the structural option of depending on the pre-generated Maven artifact instead of Wire-generating in-tree.

### 3.5 Per-flavor terrain-store wiring — CLOSED (verified, two separate stores)

- **MapLibre flavor (F-Droid/desktop):** `OfflineTerrainRepository.default` → `filesDir/terrain/` (`OfflineTerrainStorage.android.kt:25-27`, `TERRAIN_DIR = "terrain"`). Single region, manifest-last, Ktor/Okio download — works on Desktop too, which is why `OfflineTerrainSection` is deliberately *not* gated by `offlineMapsSupported` (`OfflineTerrainSection.kt:77-82`).
- **Google flavor:** per-region terrain — `OfflineRegionStore.terrainDir(id)` = `filesDir/offline_regions/<id>/terrain` (`OfflineRegionStore.kt:44`), consumed as a `TerrainTileStore` (`MapViewModel.kt:641`), deleted with its region (`OfflineRegionStore.kt:55`).
- The two stores never intersect (flavor source sets: `androidApp/src/google/` vs `feature/map-maplibre/`). **Atlas mapping (C3):** Meshtastic keeps exactly one terrain owner per flavor; Atlas's double-DEM install (JSON string-surgery + `ensureDemSource`) is the anti-pattern this contrasts with. Generic pattern.

### Meshtastic — gaps closed vs remaining

- Closed: OfflineManager pack internals (to the repo boundary); #6606 mechanics (+ correction: fix no longer in-tree); #6620 mechanics; AboutLibraries protobufs listing (structurally guaranteed); per-flavor terrain wiring.
- Remaining unverifiable: native `OfflineManager`/maplibre-compose internals and pack storage dir (Maven artifact only); SDK internals (`sdk-core`/`sdk-transport-ble` 0.7.0, Maven artifacts only); the actual runtime AboutLibraries JSON content (needs a release build); any on-device behavior (rotation, compass throttling, 16 KB install check).

---

## Cross-app synthesis (pass-2 additions to pass-1 §2.4)

- **Expiry is per-source config, never global.** OsmAnd: `-1` default, minutes from the tile-source definition, mtime comparison at read, disk sweep with `VACUUM`. No app in the set has a session tile quota except Meshtastic's Google-flavor extractor (pre-counted, three-axis) — OsmAnd's answer to B9 is "don't impose one; circuit-break on errors instead" (pass 1, `MapTileDownloader` 50-errors/15 s window).
- **Signed indexes: nobody signs.** OsmAnd's index is TLS + size/date. OM's country index is hash-verified on download when a hash is available (OM `AGENTS.md` error policy + pass-1 `storage.cpp` Blake3 check) and otherwise trusted. Atlas's P8 hash design is still an addition on top of both.
- **Missing glyphs: show the box.** OM's `.notdef`-never-drop rule, test-pinned, is the only glyph-fallback behavior verified anywhere in the set — and it is the one finding that speaks to G3 at all.
- **Lifecycle gating beats disposal gating.** Meshtastic #6620 proves the failure mode (Home leaves a Compose composition alive; sensors keep running) and the fix (a shared STARTED-gated primitive with synchronous ON_STOP cleanup). Atlas's Compose map should treat this as a checklist item for every sensor/location flow, not just the compass.
- **16 KB: the only verified in-repo evidence in the whole set is a deleted fix.** Meshtastic #6606 is the single case where an app proved 16 KB compatibility end to end (`zipalign` + `readelf` + device `pageSizeCompat`) — and the dependency it patched is gone. OM's NDK-29 pin is inherited, never asserted. Atlas D3/P24 must therefore be proven by Atlas's own CI check; no REA app can be cited as a live precedent.
- **Versioning: one script, confirmed on two platforms.** OM's `version.sh` is consumed by Gradle *and* Fastlane from the same `DATE`/`COUNT`/`HASH` — the D4 precedent is now fully verified, not just asserted.

## Verified / assumed / untested

### Verified (read in source or via GitHub API this pass, file:line cited above)
- All three LICENSE files live (OsmAnd GPLv3 + CC-BY-NC-ND 4.0; OM Apache 2.0; Meshtastic GPL-3.0); protobufs repo GPL-3.0; protobufs pin 2.8.3.
- Live HEADs and drift for all three repos; OM unchanged, OsmAnd + Meshtastic moved ~5 h past the pass-1 snapshots.
- OsmAnd: per-source expiry default −1 + mtime rule + SQLite sweep; `get_indexes?gzip` over HTTPS with no signature; no GPX cap in JVM layers; zero glyph/sprite references in JVM/Kotlin layers; fonts external via `collectExternalResources`.
- OM: no 16 KB flag/check anywhere; NDK 29 pin; `onTrimMemory` → `nativeMemoryWarning` → `ClearAllCaches` + `ClearReserved()`; `.notdef` behavior + tests; `version.sh` mechanics + Gradle/Fastlane consumption.
- Meshtastic: `OfflineStorage` API surface + create-paused/resume/delete + Desktop no-download caveat; #6606 diff/body/testing + osmdroid removal; #6620 diff/body/root cause; AboutLibraries generation config + curated GPL-3.0 text; two separate terrain stores per flavor.
- Atlas decision status: G1/G3/G5 open, G2 decided, #16 legal-only, P24 Gradle half done (from PROGRESS.md).

### Assumed (inference, labeled as such — do not cite as fact)
- NDK r28+ defaults to 16 KB page alignment, so OM "likely" inherits it — toolchain behavior, not verified in OM's repo or against a shipped OM APK.
- Meshtastic's AboutLibraries JSON lists the protobufs entry — structurally guaranteed by the resolved-graph collection, but the generated file was never observed.
- OsmAnd's server-side index generation (whether `download.osmand.net` signs or hashes anything server-side) — server code, not in the repo; the client consumes no signature.

### Untested (could not be verified in this read-only pass)
- Native `OsmAndCore` internals (glyph/sprite rasterization, any native track cap, delta `.obf` format) — native core absent from the shallow clone.
- OM device behavior; OM's shipped `.so` 16 KB alignment (no CI check exists to confirm it).
- maplibre-compose native `OfflineManager` internals + pack storage dir; Meshtastic SDK internals (Maven artifacts only); runtime AboutLibraries JSON content (needs a release build); all on-device behavior (rotation, compass, installs) for all three apps.

## House rules read this pass

- `~/workspace/atlas-rea/src/organicmaps/AGENTS.md` (layered `libs/`, error-handling policy: hash-verify when available, `RegisterAllMaps` survives broken files).
- `~/workspace/atlas-rea/src/osmand/AGENTS.md` (native `OsmAndCore` via JNI; external resources via `collectExternalResources`).
- `~/workspace/atlas-rea/src/meshtastic-android/AGENTS.md` ("Never Touch Protos"; fork/rebrand rules; KMP boundaries).
