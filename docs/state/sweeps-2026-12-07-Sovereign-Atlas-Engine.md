# Sovereign-Atlas-Engine — Full-Repo Sweep Audit

- **Repo:** GhostMan612/Sovereign-Atlas-Engine
- **Main SHA audited:** `a937bd2` (`a937bd2593ff3d0f736ba9f27a8591d62c772ef7`, verified against remote via `gh api repos/GhostMan612/Sovereign-Atlas-Engine/commits/main`; local clone `~/workspace/repos/Sovereign-Atlas-Engine` at `a937bd2`, clean, 0/0)
- **Date:** 2026-12-07
- **Method:** Read-only. No code changes, commits, pushes, PRs, merges, builds, fetch/pull/checkout. Git use limited to `rev-parse`, `log`, `status`. Handbook lens: tuned notes under `~/workspace/research_notes/` (read first) + the 15 placed books under `docs/handbooks/` on main. Finding style follows the vault reverse audit (G-1..G-13). No exec tripped the execution-risk flag; nothing blocked the audit.
- **Remote state at audit time:** 1 open PR (#28, draft — closeout decisions + repo state snapshot); open issues #16 (Meshtastic licensing), #10 (release job/signed APK), #9 (physical radio verification). Default branch `main`, pushed 2026-12-07T03:38:17Z.

## Domains enumerated

| Domain | Where it lives |
|---|---|
| Kotlin/Android app host | `apps/atlas-android/app/` (Compose UI, `AtlasMap.kt`, `AtlasServices.kt`, flavors `play`/`enterprise`) |
| Pure-logic SDK | `apps/atlas-android/atlas-sdk/` (geo, gis parsers, `KmlStreamingParser.kt`, `GeoJsonParser.kt`, `PolygonRingRules.kt`) |
| MapLibre offline maps | `map/` (`AtlasMap.kt`, `MapStyleSync.kt`, `AtlasLayerInstaller.kt`), MapLibre `13.3.1`, `assets/offline_style.json` |
| MBTiles basemaps | `android/offline/` (`PackDirectory.kt`, `MbtilesCache`, `PackTileServer.kt`, `AndroidOfflineMapRepository.kt`), canonical dir `getExternalFilesDir("mbtiles")` (G2 decided) |
| KML overlays | `atlas-sdk/.../geo/gis/KmlStreamingParser.kt` (lenient coords, now lines 934–949) |
| Glyph/sprite pipeline | `app/src/main/assets/glyphs/`, `sprites/` (both still only `.keep`); `offline_style.json:4,5` references them |
| Meshtastic BLE/USB | `android/mesh/` (`BleGattTransport.kt`, `AndroidBleRadioClient.kt`, `UsbSerialTransport.kt`), Wire-generated protos incl. `takmessage.proto` |
| Geo data (DEM, MGRS, LoS, routing) | `geo/` (`DemEngine.kt`, `MgrsConverter.kt`, `LineOfSightEngine.kt`), `android/navigation/` |
| CoT / ATAK interop | `geo/cot/`, `android/comms/` (`AtakPayloadParser.kt`, `CotProtobufGenerator.kt`) |
| Cloud sync | `android/sync/FirestoreSyncProvider.kt`, `android/settings/CloudPolicyCoordinator.kt` (Firebase Auth 23.2.1 / Firestore 25.1.4) |
| Secrets/keys | `AndroidKeyProvider.kt` (DataStore + Tink + Keystore), CARTO key in encrypted DataStore |
| CI | Sole workflow `.github/workflows/atlas-ci-safe.yml` (unit tests, A4 checks, distribution-hold test, isolated Maven consumer; no release job, no glyph gate, no 16 KB check) |

## Handbook map

Placed on main (15 PDFs): Geo/MapLibre v1.2, Android Sensors/GNSS/CameraX, Jetpack Compose, Android Gradle/NDK/16 KB, Android Security Hardening, Git/GitHub Actions, Play Billing & Release, Offline Mesh/CRDT v1.1, Offline Backup/Restore, OSS Licensing/SBOM v1.1, SQL/SQLite, Testing & QA v1.2, Multimedia/MediaStore/FFmpeg/Whisper, Transit/GTFS, Android Background Sensors/Thermal v1.1.
**Missing (see AT-4):** Kotlin & Android 10-pack — the base language/platform lens. Notes exist at `~/workspace/research_notes/kotlin-android-master-handbook-notes.md`, source PDF at `~/workspace/user/files/kotlin_android_complete_10_pack_masterbook_6_b7lf.pdf`; not placed in the repo.

## Findings table

| ID | Severity | Finding |
|---|---|---|
| AT-1 | MAJOR | C15 throttle half-landed: 1.0° deadband only — no time throttle, no low-pass; D11 numbers never decided |
| AT-2 | MAJOR | `docs/handbooks/README.md` stale re C15: still claims zero deadband hits in code |
| AT-3 | MAJOR | Geo D14 glyph/sprite CI gate missing; shipped style references `.keep`-only dirs; no `package.json` to pin the glyph builder in |
| AT-4 | MAJOR | Kotlin & Android 10-pack missing from `docs/handbooks/` |
| AT-5 | MAJOR | SBOM drift is live at head; `takmessage.proto` unlicensed and absent from the SBOM |
| AT-6 | MAJOR | Plaintext Waypoint/Track/TrackPointBuffer DB ships in Auto Backup + device-to-device transfer |
| AT-7 | MINOR | No `.gitattributes` — 15 handbook PDFs unprotected (Git book Pack 9) |
| AT-8 | MINOR | No `dependabot.yml` — SHA-pinned workflow deps will rot (Git book Pack 5) |
| AT-9 | MINOR | `AtlasLayerInstaller.kt` comment undercounts remaining `addLayerBelow` uses (says 3, code has 5) |
| AT-10 | MINOR | QA D15: no `docs/qa/runs/<date>_<sha>.json` ever recorded |
| AT-11 | MINOR | KML per-vertex altitude dropped for lines/polygons (documented limitation, needs a call) |

**Counts: 0 BLOCKER · 6 MAJOR · 5 MINOR · 11 total.**

---

## AT-1 — MAJOR — C15 throttle half-landed: deadband only, no time throttle, no low-pass

**Evidence.**
- `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/heading/AndroidHeadingSource.kt:30-44,106` — a 1.0° deadband (`HEADING_DEADBAND_DEG = 1.0`) now gates forwarded samples (landed in `dd4ab21`, PR #51). But there is **no time-based throttle and no low-pass smoothing anywhere in the heading path**: grep for `throttle|low-pass|lowPass|ema` across the heading package returns only the comment at line 30 and unrelated `OfflineDownloader` throttling. `SENSOR_DELAY_UI` registration is unchanged (line 106).
- `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/map/AtlasMap.kt:1270-1280` — `onHeading` still calls `rotateMap(map, -degrees)` on every forwarded sample; `MapStyleSync.kt:219-221` — `rotateMap` is `moveCamera(bearingTo(...))`, instant, no animation.
- Geo book v1.1 Pack 4 §4.4 prescribes **three** halves: low-pass smoothing **+** ≥3° deadband **+** throttle `easeCamera()` ≤5 Hz (200 ms). Code implements one half (deadband), and at a different number (1.0° vs the book's ≥3°).
- D11 (book 3°/5 Hz vs audit ~0.5–1°/~10 Hz) was never decided by Glenn: no decision doc records it (`docs/decisions/` does not exist on main; `DEC-022-heading-and-orientation.md`, 2026-09-11, predates C15 and prescribes only `SENSOR_DELAY_UI`). The code picked 1.0° — the audit's suggestion — with no recorded decision.

**Handbook violated:** Geo/MapLibre v1.1/v1.2 Pack 4 §4.4 (heading-up camera row); Pack 9 §2 (circular smoothing, `atan2(sin, cos)` before EMA — unused).

**Fix shape:** Code, VM-buildable (JVM-testable: the deadband already has a `clockMs` injectable, so a time throttle is testable the same way). Add a ≥200 ms (or ~10 Hz) minimum interval between forwarded samples plus circular low-pass, **after** Glenn decides D11 numbers (1.0°/10 Hz as-shipped vs book 3°/5 Hz). Also fix the line 30–31 comment, which still opens "heading-up rotation is unthrottled at sensor rate" — true when written, now contradicted by the deadband directly below it.

## AT-2 — MAJOR — `docs/handbooks/README.md` is stale re C15 (claims zero deadband hits)

**Evidence.**
- `docs/handbooks/README.md:27` (v1.1 section): "Atlas C15, still live in code (`AndroidHeadingSource.kt:86` still `SENSOR_DELAY_UI` with zero filtering; … zero `deadband|throttle` hits in either file)".
- `docs/handbooks/README.md:31` (v1.2 section): "C15 still live in code (`AndroidHeadingSource.kt:86` still `SENSOR_DELAY_UI` with zero filtering; `AtlasMap.kt:1042–1052` still calls `rotateMap` on every heading event)".
- Both are false at `a937bd2`: `HEADING_DEADBAND_DEG` exists, `deadband` hits exist in `AndroidHeadingSource.kt`, and the cited line numbers have shifted (parser/coords moved; heading listener is now `AtlasMap.kt:1270-1280`). The README also still says in the 10-pack section that C15 has "no deadband rule in any pack" — v1.1 added exactly that rule (Pack 4 §4.4).

**Handbook violated:** N/A — this is the in-repo record contradicting the code it documents. The README is what agents read on cold start; stale "still live" claims will cause C15 to be re-filed and the deadband to be re-implemented or "fixed" twice.

**Fix shape:** Doc edit (VM-buildable, no workflow scope): update both sections to "C15 PARTIALLY fixed — 1.0° deadband landed in #51 (`dd4ab21`); time throttle + low-pass still open (AT-1); D11 numbers undecided."

## AT-3 — MAJOR — Geo D14 glyph/sprite CI gate missing; shipped style points at `.keep` stubs; no `package.json`

**Evidence.**
- `apps/atlas-android/app/src/main/assets/offline_style.json:4-5` — shipped style declares `"glyphs": "asset://glyphs/{fontstack}/{range}.pbf"` and `"sprite": "asset://sprites/sprite"`.
- `apps/atlas-android/app/src/main/assets/glyphs/` and `sprites/` contain only `.keep` files (verified at head). Labels and icons cannot render offline; the style references assets that do not exist.
- `.github/workflows/atlas-ci-safe.yml` — no step asserts `asset://` glyph/sprite paths resolve, and no step fails on `.keep`-only dirs. Geo D14 requires exactly that gate ("CI must fail if `assets/glyphs/` contains only `.keep` stubs").
- No `package.json` exists anywhere in the repo (verified by `find`), so Geo D14's other half — "pin glyph builder in `package.json`" — has no home. The book's v1.2 command (`npx build-glyphs Font.ttf assets/glyphs/Font/`, unpinned — book correction C32) has never been run, and no fontstack/ranges decision (D12/D14) exists.

**Handbook violated:** Geo/MapLibre v1.2 Pack 8 §2 (glyph CLI + CI assertion prescription) and Pack 9 §4 (CI gate; correction 23's first extension still unwritten).

**Fix shape:** Code + CI. The gate script itself is VM-buildable (a Python/ shell check over `offline_style.json` + `assets/`); wiring it into `atlas-ci-safe.yml` is a workflow-scope edit (token-blocked — Glenn's browser/laptop). Glyph generation is a laptop/PC job (`build-glyphs` needs node-fontnik 0.7.7, pinned first per C32); fontstack/ranges/job location are Glenn decisions (D12/D14).

## AT-4 — MAJOR — Kotlin & Android 10-pack missing from `docs/handbooks/`

**Evidence.**
- `docs/handbooks/` holds 15 PDFs; none is the Kotlin & Android book (verified by listing + grep for `kotlin-android` in `docs/handbooks/README.md` — zero hits).
- The book exists and is absorbed: source `~/workspace/user/files/kotlin_android_complete_10_pack_masterbook_6_b7lf.pdf` (25 pp, "Kotlin & Android Complete 10-Pack Masterbook (All 10 Packs Combined)"), notes at `~/workspace/research_notes/kotlin-android-master-handbook-notes.md` (absorbed 2026-12-04; Kotlin 2.x, Room 2.7.0, NDK r28+, API 34–36 era).
- This is the base lens for the entire codebase — every `.kt` file, the Compose UI, coroutines/Flow, the SQLDelight persistence layer (ADR-007 chose SQLDelight over the book's Room — a deliberate deviation with no in-repo note pointing at the book's Room guidance), networking/OkHttp (Pack 4), WorkManager, Gradle/R8/ADB. Its absence means the repo's most-applicable book is the one no agent working here can read in-repo.
- Scope caveats, verified: the book's Hilt sections do not apply (zero Hilt/Dagger hits in `apps/` — DI is hand-rolled via `AppServices.kt`); its Room sections apply only as contrast to ADR-007's SQLDelight choice.

**Handbook violated:** Coverage gap — no handbook covers the repo's primary language/platform (cf. Geo book §"Cross-references", which defers Kotlin/Android topics to this set).

**Fix shape:** Spec-only placement (needs Glenn's Drive file + a PR; the 10-pack supersedes the 4-pack, so place the 10-pack only). No code.

## AT-5 — MAJOR — SBOM drift is live at head; `takmessage.proto` unlicensed and absent from the SBOM

**Evidence.**
- `docs/atlas-production/evidence/DATA_LICENSE_SECURITY_SBOM.md:70-73` still lists `app.cash.sqldelight:android-driver 2.0.2`, `com.google.crypto.tink:tink-android 1.15.0`, `androidx.datastore:datastore-preferences 1.1.1`. Resolved at head: SQLDelight plugin `2.1.0` (`apps/atlas-android/app/build.gradle:7`), `tink-android 1.23.0` and `datastore-preferences/datastore-tink 1.3.0-alpha11` (`app/build.gradle:195-197`). The SBOM doc was last touched at `ea9f03d` (the Meshtastic merge) and the drift recorded in `MESHTASTIC_LICENSING_AUDIT.md §1.4` (14 Nov 2026, baseline `ea9f03d`) was never corrected — it is still drift at `a937bd2`, not just history.
- `apps/atlas-android/app/src/main/proto/takmessage.proto` — still has **no copyright or license header** (starts with a `// File:` comment, then `syntax = "proto3"`), and zero hits for `takmessage`/`atak` in the SBOM doc. Wire compiles it into the app (used at runtime by `AtakPayloadParser.kt` / `CotProtobufGenerator.kt` per the licensing audit).
- No SBOM generation exists in CI (no CycloneDX/SPDX step in `atlas-ci-safe.yml`; grep for `cyclonedx|spdx` hits only the licensing audit doc and the handbooks README).

**Handbook violated:** OSS Licensing & SBOM v1.1 Pack 7 (SBOM standards — CycloneDX 1.7, SPDX 3.0) and Pack 9 (CI license & SBOM gates); Pack 6 (polyglot auditing — a proto file with no license header is exactly the audit's catch).

**Fix shape:** Doc + CI. Correct the three pinned versions and add `takmessage.proto` (with a license determination — Glenn/legal decision, not an agent guess) in the SBOM doc; add SBOM generation to CI (workflow-scope edit for the workflow half). Note: this does not touch issue #16's disposition — the Meshtastic GPL-3.0 question stays Glenn's call.

## AT-6 — MAJOR — Plaintext Waypoint/Track DB ships in Auto Backup + device-to-device transfer

**Evidence.**
- `apps/atlas-android/app/src/main/sqldelight/com/sovereignatlas/atlas/db/Atlas.sq:5,25,43` — `Waypoint`, `Track`, `TrackPointBuffer` tables (location history: coordinates + timestamps). Zero `SQLCipher` hits anywhere in `apps/` — the database is plaintext SQLite.
- `apps/atlas-android/app/src/main/AndroidManifest.xml:40-41` — `fullBackupContent` and `dataExtractionRules` are set, but **no `allowBackup` attribute** (default `true` — Auto Backup is ON).
- `apps/atlas-android/app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml` — each excludes exactly one file: `atlas_chat_outbox.xml` (sharedpref). Nothing excludes the SQLDelight DB, the `filesDir/offline_packs` download journal (`OfflineStore` index.json), or any other internal file. The canonical MBTiles dir is external (G2) and therefore outside Auto Backup — but the journal, the DB, and the DataStore file are internal and transfer.
- Consequence: a user's waypoint/track history is backed up to their Google account by default and moves device-to-device on API 31+ (where `allowBackup="false"` alone would not stop transfer — the `data_extraction_rules` are the control, and they exclude only the outbox). The Tink keyset lives in Keystore and does not transfer, so the encrypted DataStore file is unreadable on a new device — but the plaintext location DB transfers fine, which is the worse direction.
- Prior art (not a duplicate filing): the Drive matrix-gaps doc records this as gap N3 ("D2D transfer hole … Atlas has Auto Backup ON by default with a one-file exclusion") and lists "Atlas Auto Backup posture decided deliberately" as an open decision. No Atlas-side finding or decision ever closed it.

**Handbook violated:** Android Security Hardening book (backup rules / data-at-rest); Offline Backup/Restore book (Pack on backup posture — the book's N3/D3 decision: choose the posture deliberately, don't leave it accidental). Also touches the Geo book's G2 evidence (backup quota vs packs).

**Fix shape:** Glenn decision + code (VM-buildable). Decide the posture (exclude the DB + journal from both rules, or encrypt the DB, or both — note the Keystore-key-doesn't-transfer trap if the DB were encrypted with a Keystore key: it would be unreadable after restore, so a deliberate key strategy is part of the decision). The `data_extraction_rules.xml` edit itself is small; the decision is the work.

## AT-7 — MINOR — No `.gitattributes`; 15 handbook PDFs unprotected

**Evidence.** No `.gitattributes` at repo root (verified). `docs/handbooks/` holds 15 binary PDFs. Git book Pack 9 prescribes the `*.pdf binary` line; the handbooks README itself notes "this repo is one of the 7 without one".

**Fix shape:** Code/doc, VM-buildable: add `.gitattributes` with `*.pdf binary` (and `*.mbtiles binary`, `*.pbf binary` for future assets). No workflow scope.

## AT-8 — MINOR — No `dependabot.yml`; SHA-pinned workflow deps will rot

**Evidence.** `.github/` contains only `workflows/`. `atlas-ci-safe.yml` pins actions by full 40-char SHA (checkout `fbc6f399…`, setup-java `b6effb05…`, setup-android `be39fa83…`, upload-artifact `ea165f8d…`) — Atlas is the only SHA-pinned repo, per the Git book — but with no Dependabot, bumps are manual, and bumps are workflow-file edits the VM token cannot push.

**Handbook violated:** Git/GitHub Actions Pack 5 (supply-chain & 40-char SHA pinning — pinning without a bump mechanism is half the rule).

**Fix shape:** Workflow-scope (Glenn's browser/laptop): add `.github/dependabot.yml` for GitHub Actions updates. Spec-only from here.

## AT-9 — MINOR — `AtlasLayerInstaller.kt` comment undercounts remaining `addLayerBelow` uses

**Evidence.** `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/map/AtlasLayerInstaller.kt:284-286` says the migration "leav[es] only the two ops-graphics layers, which must stay below MESH_TRACK_LAYER by design, and PLI" — i.e. 3 remaining uses. Actual `addLayerBelowIfAbsent` call sites: OPS_ZONE (line ~342), OPS_LINE (~353), PLI (~366), VIEWSHED_FILL (~412), VIEWSHED_LINE (~423) — **5**. The two viewshed layers are unmentioned. (The `MapStyleSync.kt:258-260,405-407` raster paths are a different, safe pattern — `addLayerBelow` with fallback to plain `addLayer` — and are not counted here.)

**Fix shape:** Code comment, VM-buildable (one-line correction). G5 (the `addLayerBelow` device verdict) itself stays open for Glenn — this finding is only the stale count.

## AT-10 — MINOR — QA D15: no `docs/qa/runs/<date>_<sha>.json` ever recorded

**Evidence.** No `docs/qa/` directory exists on main; no `*qa*.json` anywhere outside `build/` (verified by `find`). CI uploads test reports as artifacts with 7-day retention (`atlas-ci-safe.yml`, `upload-artifact`, `retention-days: 7`) but never emits the durable per-run JSON QA D15 requires (`docs/qa/runs/<date>_<sha>.json`, status `pass|fail|flaky|quarantined`, decided 6 Dec 2026). The Testing & QA v1.2 book is placed; its D15 rule has no repo-side implementation.

**Fix shape:** Code/process, VM-buildable for the script half (a small step that writes the JSON from test-result XML); committing it per run is process, and wiring it into CI is workflow-scope.

## AT-11 — MINOR — KML per-vertex altitude dropped for lines/polygons

**Evidence.** `KmlStreamingParser.kt:733-736` (documented in code): a geometry "has one altitude per vertex, which no single property can represent, so those keep `elevationM` null and the per-vertex altitudes are dropped." Only a point's representative coordinate survives, as the `elevation_m` property (`KmlStreamingParser.kt:22-28,155-156`). This is the residual half of audit finding A1 (altitude destroyed on import) — the point half is fixed, the line/polygon half is a documented drop.
**Handbook violated:** Geo Pack 1 §1.4 (KML template carries altitude as the third value; GeoJSON template carries `elevation_m`) — the parser honors the template for points only.
**Fix shape:** Glenn decision (does per-vertex elevation matter — e.g. track profiles — or is DEM the elevation source of record? `DemEngine.kt`/`MapboxDemDecoder.kt` already decode Terrain-RGB) + code if yes. No silent change.

---

## Verified fixed / conforming (not findings)

- **G2 canonical pack directory — DONE.** `PackDirectory.kt:17-41` (`canonicalPackDirectory()` → `getExternalFilesDir("mbtiles")`, fallback internal same-name dir that nothing writes to), `PackDirectoryMigration.kt:31-32` (legacy `filesDir/offline_packs` → canonical), decision recorded in code. The download journal deliberately stays internal — by design, not drift.
- **DataStore + Tink + Keystore — DONE.** `AndroidKeyProvider.kt` (encrypted DataStore, `TinkConfig`, Keystore master key). Zero `EncryptedSharedPreferences` hits repo-wide (deprecated per durable correction). CARTO key stored encrypted, no hardcoded secrets (grep for key patterns returns only the `cartoKey` DataStore plumbing).
- **KML lenient coords + A18 — DONE.** `KmlStreamingParser.kt:934-949` (whitespace-around-commas collapsed first, then split; comment cites A18). The handbook's strict "no spaces after commas" rule stays correctly overridden — do not regress.
- **Polygon ring validity — DONE.** `PolygonRingRules.kt:20-42` (winding normalization, `distinct().size < 3` → null), used by both `KmlStreamingParser.kt` and `GeoJsonParser.kt`. Audit A8 closed.
- **NDK r28c pinned; minified release configured.** `app/build.gradle:41` (`ndkVersion = "28.2.13676358"`), release `minifyEnabled true` + `shrinkResources true` (P24/D2). AGP 8.13.2.
- **Loopback-only cleartext, correctly scoped.** `network_security_config.xml` permits cleartext only for `127.0.0.1`/`localhost` (the `PackTileServer` loopback server); zero non-loopback `http://` URLs in app code; `AndroidHttpDownloader` uses `HttpURLConnection` (platform stack — the config governs it; no custom OkHttp client exists to escape it).
- **No LLM/GGUF surface.** Zero `11434`/`11450`/`.Sovereign_GGUFs` hits — Atlas has no model path, so the GGUF/Ollama corrections do not apply here.
- **No `cores/2` P-core bug.** Zero `availableProcessors` hits; LA-M1 does not apply.

## Already covered / in-flight (not re-filed)

- **Geo/MapLibre adversarial audit (4 Dec 2026) — NOT RECONCILED: 3 blockers, 29 majors, 35 minors.** Still open in code where spot-checked: PackTileServer gzip/`Content-Encoding` (B1/C7), BLANK_STYLE_TERRAIN declares terrain with no source (C1), stacked 1.0 + 0.8 hillshades vs Pack 6's 0.45–0.6 range (C3), `AtlasMap.kt:551-552` hardcodes `minZoom 0 / maxZoom 16` and `PackTileServer.kt:624` hardcodes `0..28` instead of pack metadata (B4), `validateMbtiles` rejects legitimate raster `format=png/jpg` (B3/B13). Glyph half of B6/C2 is AT-3 above only insofar as the CI gate is concerned; the underlying B6/C2 stays with the geo audit.
- **Issue #16 — Meshtastic protobuf licensing (distribution blocker).** `docs/atlas-production/evidence/MESHTASTIC_LICENSING_AUDIT.md` (14 Nov 2026, baseline `ea9f03d`): `:atlas-sdk` JAR embeds 573 Wire-generated `org/meshtastic/proto/*.class` from GPL-3.0 `.proto` inputs, POM omits `<licenses>`/`<scm>`, 105/107 generated files carry upstream GPL-3.0 KDoc prose; combined `:app` APKs bundle 13 proprietary Google/Play AARs that block GPL-3.0 redistribution under §§5(c)/6. No book names Meshtastic licensing (Geo v1.2: 0 hits; Mesh v1.1 is the only book that names Meshtastic's GPLv3). Stays Glenn's call; AT-5 is the adjacent SBOM hygiene, not the disposition.
- **Issue #9 — physical BLE/USB radio verification.** Code landed (`ea9f03d`); acceptance needs a real radio. Not verifiable from this VM.
- **Issue #10 — release job / signed APK.** No release job in `atlas-ci-safe.yml`; no signing secrets; `versionCode=1`, `versionName=1.1.0` (`gradle.properties`); signing resolution is fail-closed (unsigned release never emitted silently). Play Billing book C11/C10.
- **Target SDK 35 vs API 36 gate — open, known.** `compileSdk = 35`, `targetSdk = 35` (`app/build.gradle:29,54`). Play has rejected new submissions below API 36 since 31 Aug 2026 (Play Billing C19/D5). Related known items: Kotlin `2.1.0` below the billing-ktx 2.2 floor (C3); no 16 KB proof (D3) — and the `app/build.gradle:36` comment's promised "workflow-half zipalign/.so checks" do not exist in `atlas-ci-safe.yml` (verified: zero `zipalign` hits outside that comment).
- **MapLibre version split — known.** Atlas pins `13.3.1` (`app/build.gradle:207`); latest stable is 13.8.0 per the handbooks README. `MapView(context)` at `AtlasMap.kt:793` sets no `textureMode`; Pack 4's `textureMode(true)` advice is proven on 11.8.0/OpenGL only — verify on 13.3.1/Vulkan before adopting (README already records this).
- **Open decisions G1 (KML style model), G3 (glyph sourcing), G4 (release-prep timing), G5 (`addLayerBelow` device verdict), G6 (build order).** No merged decision record exists on main — `docs/decisions/` does not exist; the closeout decisions + `docs/REPO_STATE.md` live only in draft PR #28 (files: `docs/REPO_STATE.md`, `docs/decisions/masterbook-closeout-2026-12-06.md`). REPO_STATE on main is absent/unconfirmed (fetch tripped a flag on an earlier update attempt).
- **Sensors-book gaps (recorded in handbooks README, still open):** no `GnssStatus` lock UI, no `elapsedRealtimeNanos` age math, no `callbackFlow` wrapper (zero hits for all three in `apps/`); Pack 1 vs Pack 2 accuracy threshold inconsistency (25f vs 20f) unpicked.
- **Geo book's own still-wrong items (v1.2 notes, unchanged):** double `onDestroy()` in Pack 4 §1, unverified `padding(0.0, 0.0, …)` in Pack 4 §3, "60 Hz compass tick" overstatement, `fontnik` name dropped in v1.2 (C33), bare `npx build-glyphs` unpinned (C32).

## Counts summary

| Severity | Count |
|---|---|
| BLOCKER | 0 |
| MAJOR | 6 (AT-1…AT-6) |
| MINOR | 5 (AT-7…AT-11) |
| **Total new findings** | **11** |

Top themes: (1) the C15 fix is half-done and its own in-repo record is now wrong (AT-1 + AT-2); (2) the offline glyph/sprite path is referenced by the shipped style but backed by nothing and gated by nothing (AT-3); (3) license/SBOM/backup hygiene has drifted or was never decided (AT-5, AT-6). No new BLOCKER: the distribution blocker remains issue #16, already known. Nothing in this audit required a build, a device, or a merge decision.
