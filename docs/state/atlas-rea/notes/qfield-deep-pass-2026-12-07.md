# QField reverse-engineering analysis — deep pass (pass 2)

**Date read:** 2026-12-07
**Repo:** `opengisch/QField` (GitHub), release `v4.4.0` "Euphrates"
**HEAD read:** `0b0f6fdd94772620d48610b06d91203c22f202d7` — "Release QField 4.4 - Euphrates", committed 2026-12-06T19:24:30+07:00; tag `v4.4.0` points at HEAD
**Local copy:** `~/workspace/atlas-rea/src/qfield` (`git clone --depth 1 --branch v4.4.0`, 1,583 files)
**Scope:** read-only source reading. No code copied into Atlas, nothing built, Atlas repo untouched. Atlas comparison points are the findings in `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md` (A-track GIS surface, B3/B4 metadata validation) and `~/workspace/atlas-reconciliation/PROGRESS.md` (P1–P30 merged on Atlas main `a937bd2`; several audit findings below are already fixed there — the REA pattern is then a confirmation/hardening reference, not a new gap).
**License verdict — GPL-2.0-or-later (see §0).** Atlas is not GPL: **no QField code may be pasted into Atlas**. Every pattern below is labelled **generic** (safe to reimplement from the idea) or **GPL detail** (idea only; any Atlas implementation must be a clean-room rewrite, not a port).
**Structural caveat (read first):** QField is a Qt/C++ shell around **QGIS core**. GeoPackage reading/writing, CRS handling, geometry validation, and attribute-constraint enforcement all live in QGIS/GDAL, which is **not** in this repo. What this repo contains — and what this pass verifies — is QField's own layer on top: the WAL flusher, the delta-file offline-edit journal, the cloud project sync client, the feature/attribute-form model, and project import. Anything attributed below to "QGIS core" is explicitly marked and was not verified in this clone.

---

## 0. License (verified live in the clone)

- `LICENSE` is the GPLv2 license text ("GNU GENERAL PUBLIC LICENSE / Version 2, June 1991"); `LICENSE.txt` is byte-identical to `LICENSE` (verified by `diff -q`).
- Source headers state the "or later" clause, e.g. `src/core/qfcore.cpp:9-12` and `src/core/qgsgpkgflusher.cpp:10-14`: "either version 2 of the License, or (at your option) any later version."
- **Verdict: GPL-2.0-or-later.** Same posture as the other GPL apps in this REA: patterns only, clean-room rewrite if adopted. **Verified.**

---

## 1. GeoPackage handling — delegated to QGIS core; QField owns only the WAL flush

### 1a. No GeoPackage parser in this repo

- A repo-wide grep for `geopackage|gpkg` across `src/` returns hits only in: project opening (`src/app/qgismobileapp.cpp:636-650`), the flusher (`src/core/qgsgpkgflusher.cpp`), the cloud delta wrapper, the layer observer, project utils (which *creates* `notes.gpkg`/`tracks.gpkg` for new projects, `src/core/utils/qfprojectutils.cpp:215,486`), and one editor widget. There is no GPKG reader/writer, no `gpkg_contents`/`gpkg_geometry_columns` handling, no metadata validation in QField code. All of that is QGIS core (OGR GeoPackage provider) + GDAL/SQLite. **Verified** (by grep + file listing).
- **Atlas mapping (B3/B4):** QField gives Atlas *no* GPKG-validation precedent of its own — the validation Atlas's P5 does (metadata `format`/`bounds`/zoom, `tiles`-table probe) has no QField-side analogue to confirm or contradict. Do not cite QField for GPKG validation. The one QField-side GPKG behavior is §1b.

### 1b. The WAL flusher: debounced checkpoint on a background thread

- `QgsGpkgFlusher` (`src/core/qgsgpkgflusher.cpp:80-220`) hooks `QgsProject::layersAdded`; for every vector layer whose provider URI decodes to a `.gpkg` or `.sqlite` file it connects `editingStopped` → `requestFlush(filePath)`. The flush itself runs on a dedicated `QThread`: `scheduleFlush` debounces with a 500 ms single-shot timer (re-scheduling resets the timer), and `flush` opens the file with raw `sqlite3` (`SQLITE_OPEN_READWRITE`) and runs `PRAGMA wal_checkpoint`. Failures are logged to the QGIS message log, and a failed checkpoint re-schedules after 500 ms. `stop()` forces an immediate flush then suppresses further scheduling; `start()` re-enables. **Verified.**
- **Atlas mapping (B7/B14):** Atlas's tile store is read-only SQLite with swallowed failures (B14: no busy-timeout, `runCatching{}.getOrNull()` → 404). QField's shape is the contrast: *a WAL checkpoint is a scheduled, retried, logged operation on its own thread, not inline in the edit path* — and the file is only checkpointed when editing stops, not per edit. The 500 ms debounce + retry-on-failure + explicit stop/start lifecycle is a **generic pattern** Atlas could adopt for any future writable-store flush (e.g. if Atlas ever makes its pack journal writable from the map path). The raw-`sqlite3` call itself is a GPL detail (and QGIS-idiom, not Atlas-idiom).

### 1c. A GeoPackage can itself be a project

- Opening a `.gpkg` file loads the project *stored inside it*: `qgismobileapp.cpp:636-650` resolves the `geopackage` project storage, lists embedded projects, and reads the first via `QgsGeoPackageProjectStorage`. **Verified.** (QGIS core behavior, surfaced by QField — the storage implementation is not in this repo.)
- **Atlas mapping:** none directly (Atlas projects are not a concept); noted because it shows the GPKG-as-container shape — one file carrying both project definition and data — which is the same shape Mergin Maps syncs (§Mergin).

---

## 2. Offline editing model — direct commit to the local file; the delta file is only for cloud

QField has **two** offline-editing modes, and they must not be conflated:

### 2a. Local (non-cloud) editing: commit straight to the file, no journal

- Edits go through `QgsVectorLayer::commitChanges` in the feature model (`src/core/qffeaturemodel.cpp:1147,1177,1325,1410,1518`) — i.e. the edit buffer commits directly into the underlying provider (the local `.gpkg`/Shapefile/etc.). There is no QField-side edit journal for local projects. Durability after commit is the flusher's job (§1b). **Verified.**
- **Atlas mapping:** Atlas has no editing at all, so this is a future-shape note only. The relevant contrast is with Mergin (§Mergin): QField's local model trusts the file + WAL checkpoint; its cloud model (§2b) journals everything.

### 2b. Cloud editing: every committed change becomes a delta op in a versioned JSON journal

- `QfLayerObserver` (`src/core/qfieldcloud/qflayerobserver.cpp:126-252`) subscribes to the layer's *committed* signals only — `committedFeaturesAdded`, `committedFeaturesRemoved`, `committedAttributeValuesChanges`, `committedGeometriesChanges` — and translates each into a delta operation on `QfDeltaFileWrapper`: `addCreate` / `addDelete` / `addPatch`. Each op carries the old + new feature snapshots and both the *local* and the *source* primary-key attributes (local vs server PKs are tracked separately, with an explicit `fid`/`fid_1` equality check, `:171-250`). A per-feature "already patched" set (`mPatchedFids`) prevents double-recording when an attribute change and a geometry change arrive for the same feature. Recording is suppressed while a delta is being applied (`isDeltaBeingApplied` guard, `:126-130`). **Verified.**
- The journal itself is a JSON file with format version `"1.0"` (`qfdeltafilewrapper.h:28`), fields `id` / `project` / `deltas` / `version`, validated on load with typed errors (`JsonParseError`, `JsonFormatIdError`, `JsonFormatProjectIdError`, `JsonFormatDeltasError`, `JsonFormatVersionError`, `JsonIncompatibleVersionError` — `qfdeltafilewrapper.cpp:78-115`), and guarded by a process-wide file lock (`sFileLocks`, `:58-60`, `LockError` if already held). **Verified.**
- **Atlas mapping:** Atlas has no sync and no edit journal; the transferable shape is *journal the committed change, not the keystroke* (observe post-commit signals, record old+new snapshots, version the journal format, validate it strictly on load, lock the file). That is a **generic pattern** and the closest thing in this pass to a design for any future Atlas field-edit log. Note the deliberate gap: the journal records *what* changed, not *why* — conflict resolution is the server's job (§2c).

### 2c. Conflict handling: server decides; the client discards local deltas and re-downloads

- Push uploads the delta file, then polls per-delta status. Statuses parsed from the server reply (`src/core/utils/qfcloudutils.cpp:540-580`): `STATUS_APPLIED`, `STATUS_CONFLICT`, `STATUS_NOT_APPLIED`, `STATUS_PENDING`, `STATUS_BUSY`, `STATUS_ERROR`, `STATUS_IGNORED`, `STATUS_UNPERMITTED` (unknown status → parse error). Pending/busy → infinite retry with a delay ("infinite retry, there should be one day, when we can get the status!", `qfcloudproject.cpp:1786-1790`).
- On `DeltaConflictStatus`, `DeltaNotAppliedStatus`, or `DeltaAppliedStatus` the client does the same thing: **reset the local delta file** (`reset()`, `resetId()`, `toFile()`), mark the project remote-modified, and **re-download the server package** (`packageAndDownload()`) or refresh data (`qfcloudproject.cpp:1801-1832`). There is **no client-side merge and no per-feature conflict UI in this path** — a conflicting local change is dropped and the server state wins by re-download. On `DeltaErrorStatus` the push is cancelled and the delta file id is reset for a later retry. **Verified.**
- **Atlas mapping:** the contrast with Mergin (§Mergin) is the point — QField resolves conflicts by *discarding local state and re-fetching*; Mergin resolves them by *rebasing local diffs and keeping conflict copies*. Atlas has no sync, so neither is a prescription; the finding is that two shipping field apps made opposite choices, and the choice is a product decision (Glenn's call if Atlas ever syncs), not a technical inevitability. **Generic pattern** (the status taxonomy + poll-until-terminal + reset-and-refetch shape).

---

## 3. QGIS project sync — the project file is the unit; the server packages it

- A cloud project is downloaded as a **server-side package** (`QfCloudProject::packageAndDownload`, `qfcloudproject.cpp:672-684`, with download progress signals and job-status polling via `getJobStatus`), i.e. the client does not assemble the project from parts — it asks the server to package the current project version and downloads the bundle. **Verified** (function + wiring; the exact packaging endpoint and archive format were not traced — **untested**).
- Locally, a project is opened by `QgsProject::read` with `DontLoadProjectStyles | DontLoad3DViews` (`qgismobileapp.cpp:629-633`); project fonts in `.fonts/`/`fonts/` are registered first (`:606-625`); `prepareLocalizedDataPaths` rewrites data paths to the local copy; the recent-projects list is updated; non-project files (zip/7z/rar) are listed via GDAL's virtual filesystem (`/vsi…/`, `:700-720`) and their vector/raster sublayers opened through `QgsProviderRegistry::querySublayers` with `loadDefaultStyle = true` (`:725-760`). KMZ is worked around via `/vsizip/…/doc.kml` (GDAL's KML driver doesn't support KMZ); PDFs get a hardcoded 300 DPI. **Verified.**
- **Atlas mapping (A-track / B3):** the import posture worth copying is *open through the provider registry with sublayer resolution, never by extension sniffing alone* — QField asks GDAL what sublayers a file contains and opens each, skipping invalid layers silently (`if (!layer || !layer->isValid()) continue`). Atlas's importers (KML/GeoJSON/GPKG) currently key on format detection + per-format parsers; the registry shape is the generalization. **Generic pattern.** The silent skip of invalid sublayers is the same weakness as Atlas A4/A12 (silent empty import) — QField shares it; Atlas's P14 (explicit NetworkLink/empty error) is ahead here.

---

## 4. Field data model + validation — QGIS constraints, QField form, geometry sanitized at save

### 4a. Attribute validation: hard/soft constraints from the QGIS field definition

- The attribute form validates through QGIS core: `qfattributeformmodelbase.cpp:1084,1100` calls `QgsVectorLayerUtils::validateAttribute(layer, feature, fieldIndex, errors, ConstraintStrengthHard)` and the same with `ConstraintStrengthSoft`. Hard vs soft is a QGIS field-constraint concept (constraint expression + strength + not-null + unique), defined in the QGIS project, not in QField code. QField's own code only *invokes* validation and surfaces the errors. **Verified** (call sites; the constraint engine itself is QGIS core — **untested** in this clone).
- **Atlas mapping (A3/B3/B4):** Atlas validates GIS metadata in its own parsers (P5/P13/P15/P16). The transferable idea is the *two-strength* validation (hard = cannot save, soft = warn-and-continue) — a finer shape than Atlas's current accept/reject. **Generic pattern.**

### 4b. Geometry: sanitized at save, with an explicit M-value caveat

- On save, polygon geometries that fail `isGeosValid()` are repaired: per-part `buffer(0.0, 5)` for collections, `buffer(0.0, 5)` for curve polygons, then `makeValid()` (`qffeaturemodel.cpp:1014-1041`). The code carries an explicit warning comment: "PSA: calling makeValid() wipes out M values." Invalid intersections are also removed (`:1014`). Deduplication + topological search radius (`QgsVectorLayerEditUtils::getTopologicalSearchRadius`, `:1379,1429`) and avoid-intersections modes (current layer / listed layers / allow) are applied per the project settings (`:1042+`). **Verified.**
- **Atlas mapping (A1/A8):** Atlas's A1 fix carries altitude as `elevation_m` and A8 (ring validity/winding) was fixed in P17. QField's save-time sanitize is the complementary shape — *repair at commit, not at parse* — and the M-value warning is a caution Atlas should keep in mind if it ever repairs geometries (Atlas's altitude is a Z/M-adjacent value; a `makeValid`-style repair must not silently drop it). **Generic pattern** (repair-at-save + warn about value loss).

### 4c. Defaults and relations are project-driven

- Field default-value definitions (`applyOnUpdate`), linked parent features, and relation ordering are all read from the QGIS project/field definitions in the feature model (`qffeaturemodel.cpp:343-396,584,780-893`). QField does not invent field semantics — the project file is the schema. **Verified.**
- **Atlas mapping:** Atlas's `GisDataset`/`GisStyle` model is hand-built (A2/G1 still open). QField's stance — *the project file is the schema, the app is the form* — is the argument for resolving G1 by adopting an existing style/field model rather than inventing one. **Generic pattern.**

---

## 5. What remains unverifiable / untested

- Everything in QGIS core / GDAL: GeoPackage read/write/validation, CRS transforms, geometry engine, constraint evaluation, `QgsGeoPackageProjectStorage`, sublayer resolution internals. **Untested** (out of tree).
- The QFieldCloud server side: delta application, conflict detection rules, project packaging format/endpoint. **Untested.**
- Whether the "infinite retry" on pending deltas has any backoff cap or user-visible cancel in the UI (code says infinite retry; UI surfacing not traced). **Untested.**
- On-device behavior (GPS, camera, attachments, offline maps rendering). **Untested.**
- iOS paths. **Untested.**

---

## 6. Verified / assumed / untested list

**Verified** (read in source at the cited file:line, tag `v4.4.0`, HEAD `0b0f6fd`):
- LICENSE is GPLv2 text; LICENSE.txt identical; source headers add "or later" → GPL-2.0-or-later.
- No GPKG parser/validator in this repo (grep); GPKG handled by QGIS core; project-from-GPKG opening; `notes.gpkg`/`tracks.gpkg` creation for new projects.
- WAL flusher: 500 ms debounce, background thread, `PRAGMA wal_checkpoint`, retry-on-failure, stop/start lifecycle.
- Local editing commits directly via `commitChanges`; cloud editing journals committed changes as create/patch/delete deltas with old+new snapshots and local+source PKs; delta file JSON format version "1.0" with typed load errors and a file lock.
- Push status taxonomy (8 statuses) and conflict posture: reset local deltas + re-download server package; pending/busy → retry.
- Project open path (fonts, localized paths, provider-registry sublayer resolution, KMZ/PDF workarounds); server-side packaging download.
- Attribute validation via QGIS hard/soft constraints; geometry save-time sanitize (`buffer(0)` + `makeValid`, M-value warning); project-driven defaults/relations.

**Assumed** (supported, not proven):
- QGIS core behavior as described (GPKG validation, constraint engine, project storage) — attributed to QGIS, not verified in this clone.
- The delta-file conflict posture generalizes to all cloud projects (traced in the one push path).

**Untested** (named in §5): QGIS core internals; QFieldCloud server side; packaging endpoint/format; pending-delta retry UI surfacing; on-device behavior; iOS paths.
