# Work order — P1: Unify the MBTiles pack directory

- **Repo:** GhostMan612/Sovereign-Atlas-Engine, head `ec1b005` (main)
- **Audit:** `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`
- **Plan:** P1 — `fix(offline): unify the MBTiles pack directory`
- **Status:** SPEC ONLY. Do not build until decision G2 lands. Read-only spec; no repo changes made by this spec.

## 1. Finding

| ID | Severity | Title |
|----|----------|-------|
| B2 | **Blocker** | Tile cache and map repository look in two different directories; the HTTP vector path can never find the active map |

### Re-verified evidence (head `ec1b005`, local clone — all lines confirmed 6 Dec 2026)

- `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/AppServices.kt:91`:
  `server.mbtilesStore = MbtilesCache(File(appContext.filesDir, PACK_JOURNAL_DIR))`
  — the loopback tile server (`PackTileServer`) reads from **internal** `filesDir/offline_packs`.
- `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/offline/OfflinePacks.kt:16`:
  `const val PACK_JOURNAL_DIR = "offline_packs"`.
- `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/AndroidOfflineMapRepository.kt:40`:
  `val dir = context.getExternalFilesDir("mbtiles") ?: return@withContext emptyList()`
  — `scanForMaps()` lists **external** `getExternalFilesDir("mbtiles")`.
- `AppServices.kt:94–97`: the layer-manager scanner (`DefaultMbtilesScanner`) also uses
  `packsDir = { File(appContext.filesDir, PACK_JOURNAL_DIR) }` — i.e. the layer-manager packs
  and the Maps-tab maps are disjoint sets that can never see each other's files.
- `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/map/AtlasMap.kt:545–552`:
  the active vector pack is served via `services.tiles.tileUrl(...)` → `MbtilesCache` looks in
  internal `offline_packs/` → `getTile` returns null → 404 for every tile.
- `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/map/mbtiles/MbtilesCache.kt:31–38`:
  `getTile` returns null on any miss (no file, no DB handle) — confirmed.
- No code anywhere copies a `.mbtiles` between the two directories (audit grep-verified;
  re-confirmed by inspection of `AppServices.kt` and the repository: there is no migration/copy call).

### Drift / corrections vs the audit

- **None on the finding itself.** All cited lines match `ec1b005` exactly.
- Path note: the audit cites short filenames (`AppServices.kt`, `MbtilesCache.kt`); the full
  paths above are the verified locations. `MbtilesCache.kt` lives under
  `.../map/mbtiles/`, not `.../offline/`.

## 2. Acceptance criteria (copied verbatim from the audit plan table, P1)

> `AppServices`, `AndroidOfflineMapRepository`, migration/copy of existing files; test asserting
> `scanForMaps()` output is servable by the wired cache. Acceptance: a `.mbtiles` selected in the
> Maps tab serves 200s via `tileUrl()`; layer-manager and Maps-tab lists agree. Needs decision G2.

## 3. Decision needed — G2 (canonical MBTiles directory)

**Question for Glenn:** which directory wins — internal `filesDir/offline_packs` or external
`getExternalFilesDir("mbtiles")` — and what happens to files users already have in the losing
directory (migrate/copy them, or leave them)?

**What is blocked on G2:** everything. The fix *is* the choice of canonical directory; there is no
correct implementation until Glenn picks one. Do not guess, do not pick the "obvious" one, do not
implement both and defer the choice to runtime config.

**What can be done before G2 lands:**

- Write the failing test first (it is decision-independent in shape): a test that wires the real
  `AppServices` cache directory and `AndroidOfflineMapRepository.scanForMaps()` together and asserts
  every scanned map is servable by the wired `MbtilesCache` (tile request returns non-null / 200).
  The test will fail on both candidate directories until the fix lands; it pins the invariant.
- Inventory every reader/writer of either directory (grep `PACK_JOURNAL_DIR`,
  `getExternalFilesDir("mbtiles")`, `offline_packs`, `mbtiles` across `apps/`) and list them in the
  PR description so the migration surface is known.
- Draft the migration design for both options (internal-wins: copy external → internal on first
  launch after upgrade, then delete or leave originals; external-wins: point the cache/scanner at
  external, copy internal → external) so Glenn's decision can be executed immediately.
- Do **not** write the migration code or change any directory constant before the decision.

## 4. Constraints

- **Read-only VM work only for this spec.** The implementation itself runs on Glenn's laptop
  (or a local model with the Android toolchain). This VM has **no Java and no Android SDK** — do
  not attempt any Gradle build here.
- **No workflow edits from this VM.** P1 touches no workflow file, so this constraint is
  informational only for this plan.
- **Release hold:** main is frozen by ruleset 27326190 ("Release hold - freeze main"). Open a
  **draft PR**; Glenn is sole merge authority. Do not merge, do not mark ready for review
  without Glenn's call.
- **Meshtastic licensing (#16) is the standing distribution blocker** and is out of scope for P1.

### Laptop host gate (exact commands — from `~/workspace/custom-skills/android_gradle_host_gate/SKILL.md`)

The skill prescribes the shape, not literal paths — Glenn's laptop paths must be confirmed on the
machine before running. Per the skill:

1. In **every new PowerShell terminal**, set `JAVA_HOME` and `ANDROID_HOME` first — the values do
   not carry to a new terminal.
2. **Check that `JAVA_HOME` points at a path that exists on the laptop before running the gate** —
   a stale Studio path fails the gate before any code runs.
3. Treat `SDK location not found` as a terminal setup failure first; re-check the per-terminal
   values before changing code.
4. Run `.\gradlew.bat` **from the project folder** (`apps/atlas-android`) in PowerShell.
5. Do not call a gate green until the unit tests have actually run — a lint failure stops Gradle
   before the tests start.

Exact gate command (mirrors CI, `.github/workflows/atlas-ci-safe.yml:41–51`, Windows form):

```powershell
cd apps/atlas-android
.\gradlew.bat :atlas-sdk:test :sdk-consumer:test :app:testPlayDebugUnitTest :app:testEnterpriseDebugUnitTest --console=plain --continue --stacktrace --rerun-tasks --no-build-cache
```

For a single module / faster iteration, the same command with only the affected module's test
task is acceptable during development, but the **full gate command above is the acceptance run**
before the PR is opened.

## 5. Implementation checklist

1. [ ] Confirm G2 is recorded (Glenn's decision: canonical dir + migration disposition). If it
      is not recorded, stop — do not proceed past step 2.
2. [ ] Write the failing test first: `scanForMaps()` output is servable by the wired `MbtilesCache`.
      Suggested shape: build a real `.mbtiles` fixture on disk (or reuse the `PackTileServerTest`
      fixture approach), place it where `scanForMaps()` looks, scan, then request a tile for each
      returned map through the `AppServices`-wired cache and assert non-null / HTTP 200.
      Run it; confirm it fails on `ec1b005` (red).
3. [ ] Introduce a single canonical pack-directory provider (one constant / one function both sides
      call). Both `AppServices` (cache + scanner) and `AndroidOfflineMapRepository.scanForMaps()`
      must resolve the directory through it — no second literal anywhere.
4. [ ] Point the losing side at the canonical directory:
      - If internal wins: `scanForMaps()` reads `File(context.filesDir, PACK_JOURNAL_DIR)`.
      - If external wins: `AppServices` constructs `MbtilesCache` (and `DefaultMbtilesScanner`)
        over `context.getExternalFilesDir("mbtiles")`.
5. [ ] Implement the migration for existing user files per G2:
      - Copy (do not move-then-delete in one step) each `.mbtiles` from the losing directory into
        the canonical directory on first launch after upgrade; verify the copy (file exists and
        non-empty, ideally SQLite header check as in `validateMbtiles`) before removing the original
        — or leave originals in place if G2 says so.
      - Migration must be idempotent (re-running it is a no-op) and must not run on every launch
        (persist a "migrated" marker, e.g. in the pack journal index).
      - Log each migrated file at debug level; never fail startup if migration fails — log and
        continue with whatever is in the canonical directory.
6. [ ] Check the other consumers of either directory found in the step-2 inventory (layer-manager
      scanner, downloader output dir, DEM handling) and move them to the canonical provider too.
      No remaining references to the losing directory literal except inside the migration code.
7. [ ] Re-run the new test (green). Add a second test for the migration: files in the losing dir
      are visible in `scanForMaps()` after migration (or are left untouched if G2 says leave).
8. [ ] Run the full laptop host gate (Section 4). All suites green.
9. [ ] Open a **draft PR** titled `fix(offline): unify the MBTiles pack directory` referencing
      finding B2 and decision G2. Include the G2 decision text in the PR body.

## 6. What "done" looks like

- A `.mbtiles` selected in the Maps tab serves 200s via `tileUrl()` (proven by the new test,
  plus a manual on-device check if a device is available).
- Layer-manager pack list and Maps-tab map list agree (same directory, same files).
- The new `scanForMaps()`-is-servable test passes; existing unit suites pass
  (`:atlas-sdk:test`, `:sdk-consumer:test`, `:app:testPlayDebugUnitTest`,
  `:app:testEnterpriseDebugUnitTest`).
- CI green on the draft PR (`verify` + `sdk-consumer-maven` jobs).
- Zero remaining references to the losing directory outside the migration code (grep-clean).
- Draft PR open, Glenn has not yet merged (merge is his call; main is frozen).
