# Mergin Maps (mobile) reverse-engineering analysis — deep pass (pass 2)

**Date read:** 2026-12-07
**Repo:** `merginmaps/mobile` (GitHub), release `2026.4.2`
**HEAD read:** `e7000722e8402c92a26b6f598b46faaa6c084c3f` — "Release new translations", committed 2026-11-12T18:32:23+01:00; tag `2026.4.2` points at HEAD (release dated 16 Nov 2026 per pass 1; tag commit is 12 Nov 2026)
**Local copy:** `~/workspace/atlas-rea/src/mergin-mobile` (`git clone --depth 1 --branch 2026.4.2`, 1,063 files)
**Scope:** read-only source reading. No code copied into Atlas, nothing built, Atlas repo untouched. Atlas comparison points are the findings in `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md` (B-track packs/tiles, B7 integrity) and `~/workspace/atlas-reconciliation/PROGRESS.md` (P1–P30 merged on Atlas main `a937bd2`). Atlas has **no sync** — the whole point of this pass is the shape to study, not copy.
**License verdict — GPL-2.0-or-later (see §0).** Atlas is not GPL: **no Mergin code may be pasted into Atlas**. Every pattern below is labelled **generic** (safe to reimplement from the idea) or **GPL detail** (idea only; any Atlas implementation must be a clean-room rewrite, not a port).
**Structural caveat:** the sync engine is `core/merginapi.cpp` (~4,600 lines) + `core/geodiffutils.cpp` (thin wrapper over the **geodiff** C library, which is a separate dependency — its rebase/merge semantics are *invoked* here, not implemented here). Geodiff internals were not verified; only the call sites and their handling are.

---

## 0. License (verified live in the clone)

- `LICENSE` is the GPLv2 license text ("GNU GENERAL PUBLIC LICENSE / Version 2, June 1991").
- Source headers state the "or later" clause, e.g. `core/merginapi.h:5-6`: "either version 2 of the License, or (at your option) any later version."
- **Verdict: GPL-2.0-or-later.** Same posture as QField: patterns only, clean-room rewrite if adopted. **Verified.**

---

## 1. The sync model in one paragraph

A Mergin project is a **directory** synced as a set of files against integer **project versions** on the server. The client keeps three states: the *old server version* (metadata cached locally), the *new server version* (freshly fetched metadata), and the *local files* (hashed on the fly). A three-way file comparison produces a `ProjectDiff`; pull applies remote changes (with geodiff rebase for `.gpkg` files); push is a **transaction** (server-issued UUID, chunked upload) that **pulls first** if the server has moved. Conflicts are resolved by file-level rules (§3), never by asking the user mid-sync. All of this is in `core/merginapi.{h,cpp}` and `core/geodiffutils.{h,cpp}`. **Verified.**

---

## 2. Local vs server state — three-way comparison, SHA-1 + mtime cache

### 2a. The three inputs

- `merginapi.h:488-519` documents the comparison inputs in comments: "old" server version = project metadata stored in the local directory; "new" server version = freshly fetched from the server; local file version = computed on the fly from local directory content. The diff then classifies each file as locally added/updated/deleted, remotely added/updated/deleted, or one of four conflict classes (§3). **Verified.**
- Local change detection uses a **checksum cache**: `ProjectChecksumCache` (`core/projectchecksumcache.h:25-54`) "calculates the checksums of local files and store[s] the results in the local binary file"; `checksum()` returns a cached **SHA-1** keyed by file, recalculating only when the entry is absent or the file's **mtime** changed. **Verified.** (SHA-1 here is a change-detection hash, not a security claim.)
- Version bookkeeping: `LocalProject` carries `localVersion` (int, -1 = never synced); the server project metadata carries `version` (int). Push refuses to upload when `localVersion < serverVersion` and pulls first instead (`merginapi.cpp:2909-2918`, "Need pull first: local version %1 | server version %2"). A project already on the latest version short-circuits (`:2550`, `localVersion == serverVersion` → `projectAlreadyOnLatestVersion`). **Verified.**
- **Atlas mapping (B7/B9):** Atlas's P8 records SHA-256 per tile in `manifest.json` and verifies on resume. Mergin's cache is the same idea at project scale — *hash + mtime, cached, recompute on change* — and the three-way comparison is the generalization Atlas would need if it ever synced packs: compare **cached-server-state vs live-server-state vs local**, not just local vs server. **Generic pattern.**

### 2b. Only `.gpkg` is diffable

- `MerginApi::isFileDiffable` (`core/merginapi.h:422-425`) returns true for exactly one suffix: `.gpkg`. Every other file syncs whole. **Verified.**
- Diffable files get a **basefile**: a pristine copy of the last-synced server version kept under `projectDir/.mergin/` (`core/merginapi.cpp:2122-2135`, `sMetadataFolder = ".mergin"`, `merginapi.cpp:39`). Diffs are computed against that basefile (`GeodiffUtils::createChangeset`, `:58-60` in `geodiffutils.h`), and pull re-assembly is basefile + server diffs → server file, then rebase (§3). **Verified.**
- **Atlas mapping:** Atlas's packs are `.mbtiles` (SQLite) — the *same container shape* as `.gpkg` (SQLite). The basefile idea (keep the last-synced pristine copy alongside the working copy, in a dot-directory) is directly transferable to any future Atlas pack-sync design: it is what makes row-level diffing possible without re-downloading the whole pack. **Generic pattern.**

### 2c. Push is a transaction: UUID, chunks, diff-or-full per file

- Push flow (`merginapi.cpp:2909+`): check server version → pull first if behind → compute the three-way diff → for each locally-updated diffable file, try to create a geodiff changeset and upload the *diff*; if diff creation fails, fall back to uploading the whole file (`:2955-2960` area: `createChangeset`, diff path under `.mergin/`). Files are split into chunks (`generateChunkIdsForSize`, `:2945` area) and uploaded under a server-issued transaction UUID (`merginapi.h:154`: "only for push. Initially dummy non-empty string, after server confirms a valid UUID"). **Verified** (flow + chunk/UUID mechanics; the wire protocol details were not traced).
- Selective sync: if `mergin-config.json` is present and allowed (`configAllowed`, `merginapi.h:191-192,223`), the sync alters behavior from it (excluded extensions, selective-sync directory); the config used at last sync (`lastSyncConfig`) is remembered to find files that still need downloading. **Verified** (existence + wiring; individual config keys not enumerated).
- **Atlas mapping (B7):** the *diff-with-whole-file-fallback* rule is the right precedent for Atlas's pack downloads (P8 currently verifies per-tile hashes but re-downloads whole packs on failure): try the cheap delta, fall back to the full file, never fail the sync for one file's diff failure. **Generic pattern.**

---

## 3. Conflict handling — four file-level classes, rebase for `.gpkg`, conflict copies for the rest

### 3a. The four conflict classes (the whole taxonomy)

`ProjectDiff` (`core/merginapi.h:48-103`) classifies every conflicted file into exactly one of:

| Class | Rule (from the struct comments + pull finalization) |
|---|---|
| `conflictRemoteUpdatedLocalUpdated` (RU-LU) | Both sides changed the file → **make a copy**; for `.gpkg`, rebase local diffs onto server state (§3b); for other files, keep the server version and rename the local file to a conflicted copy |
| `conflictRemoteAddedLocalAdded` (RA-LA) | Added on both sides → **make a copy** (same treatment as RU-LU) |
| `conflictRemoteDeletedLocalUpdated` (RD-LU) | Server deleted, locally updated → **keep the updated version** (local file survives) |
| `conflictRemoteUpdatedLocalDeleted` (RU-LD) | Server updated, locally deleted → **keep the updated version** (server file survives) |

The struct comments state the policy in plain words: "to resolve conflict: we make a copy of the file" (RU-LU, RA-LA) and "to resolve conflict: we keep the updated version" (RD-LU, RU-LD). **Verified.**

### 3b. GeoPackage rebase: three-way merge with a conflict file, and a copy fallback

`finalizeProjectPullApplyDiff` (`core/merginapi.cpp:2138-2240`) is the core routine, in order:

1. **Assemble the server file:** copy the `.mergin/` basefile to a temp file, apply the downloaded server diffs (`GeodiffUtils::applyDiffs`, `:150-157` in `geodiffutils.cpp`). A failure here is logged with a TODO noting it is critical and the pull should abort — but the code continues (the TODOs at `:2173-2179` are honest about the gap). **Verified.**
2. **Rebase:** `GeodiffUtils::rebase(basefile, serverFile, localFile, conflictFile)` (`merginapi.cpp:2193-2196`; wrapper at `geodiffutils.cpp:166-175` over `GEODIFF_rebase`) — a three-way merge of the SQLite/GeoPackage rows: base + their-changes + my-changes, writing any unmergeable rows to a **conflict file** (a separate file placed in the project dir "so they can be synced", `:2154-2155`, named via `generateEditConflictFileName(dest, username, localVersion)`). **Verified.**
3. **On rebase failure:** the local file is renamed to a conflicted copy (`generateConflictedCopyFileName`, `:2206-2217`) and the server version takes its place. Local work is never silently discarded — it survives as a renamed file. **Verified.**
4. **Update the basefile** to the new server content (`:2225-2238`) so the next sync diffs against the new baseline. **Verified.**

### 3c. Non-diffable conflicts: rename local aside, take server

`finalizeProjectPull` (`core/merginapi.cpp:2242-2290`): the `CopyConflict` pull task renames the local file to a unique conflicted copy (`generateConflictedCopyFileName(origPath, username, localVersion)`) and then copies the server file into place, logging "Local file renamed due to conflict with server". Deletions are plain removes. **Verified.**

### 3d. The contrast with QField (the finding that matters for Atlas)

- Mergin: **never lose local work** — rebase it, or failing that, keep it as a conflicted copy that itself syncs. The user reconciles later, in QGIS, with both versions present.
- QField (§QField note §2c): **server wins** — conflicting local deltas are discarded and the server package is re-downloaded.
- Both are shipping, both are defensible, they are opposite. The choice is a product decision about whose work is more expensive to lose (field-collected data vs server-curated project), not a technical inevitability. If Atlas ever syncs, Glenn's call should be framed exactly this way: rebase-and-keep-copies (Mergin) vs discard-and-refetch (QField). **Generic pattern** (the taxonomy + the decision framing); Mergin's exact rules are GPL detail if reimplemented.

---

## 4. QGIS project sync — the whole directory is the project

- Sync is **per-file over the whole project directory**: the QGIS project file (`.qgs`/`.qgz`), its `.gpkg` data files, media/attachments, and `mergin-config.json` all sync as files; there is no separate "project sync" protocol distinct from file sync. The project metadata (`MerginProjectMetadata`, server version + per-file checksums/sizes) is the unit of versioning. **Verified** (structure of `merginapi.h` + `compareProjectFiles` call sites at `merginapi.cpp:1831,2605,2927`; the `.qgs` extension itself appears once in the file — the project file is treated as an ordinary synced file, not special-cased).
- **Atlas mapping:** Atlas has no project concept and no sync; the transferable idea is *the project is a directory, versioned as a file manifest* — if Atlas ever adds shareable map bundles (basemap pack + overlays + pins), the manifest shape (per-file checksums + one integer version + a dot-directory for sync metadata) is the precedent. **Generic pattern.**

---

## 5. What remains unverifiable / untested

- Geodiff library internals: the actual row-level merge rules, what lands in the conflict file, and when `GEODIFF_rebase` fails vs succeeds. **Untested** (separate dependency; only call sites + handling verified here).
- Mergin server side: version assignment, transaction lifecycle, chunk reassembly, conflict detection on the server. **Untested.**
- The wire protocol (chunk upload endpoints, retry/backoff, auth refresh mid-sync). **Untested.**
- The `finalizeProjectPullApplyDiff` failure TODOs (server-file assembly failure does not abort the pull — logged only). Noted as a code-level gap, not verified as a user-visible defect. **Untested.**
- On-device behavior (background sync, Android/iOS specifics, offline-first UX). **Untested.**

---

## 6. Verified / assumed / untested list

**Verified** (read in source at the cited file:line, tag `2026.4.2`, HEAD `e700072`):
- LICENSE is GPLv2 text; source headers add "or later" → GPL-2.0-or-later.
- Three-way comparison (old server metadata / new server metadata / local files); SHA-1 + mtime checksum cache; integer project versions; pull-before-push when `localVersion < serverVersion`; already-latest short-circuit.
- Only `.gpkg` is diffable; basefile kept under `projectDir/.mergin/`; diff-with-whole-file-fallback on push; chunked upload under a transaction UUID; selective sync via `mergin-config.json` + remembered `lastSyncConfig`.
- Four-class conflict taxonomy with stated rules; `.gpkg` rebase (assemble server file → `GEODIFF_rebase` with conflict file → rename-local-aside on failure → update basefile); non-diffable `CopyConflict` rename-aside; deletions as plain removes.
- Whole-directory project sync; project = file manifest + integer version.

**Assumed** (supported, not proven):
- Geodiff rebase semantics as described by the call sites (merge base/theirs/mine into a conflict file) — the library itself was not read.
- The conflict taxonomy covers all cases (the struct has a TODO noting non-conflicting combinations are unhandled: "TODO: non-conflicting changes? R-A/L-A, R-U/L-U, R-D/L-D" — read as written in `merginapi.h:68`).

**Untested** (named in §5): geodiff internals; server side; wire protocol/retry; the assembly-failure TODO path; on-device behavior.
