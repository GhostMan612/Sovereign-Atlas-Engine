# Work order — P20: Retire addLayerBelow for base/pack/hillshade/blend layers

- **Repo:** GhostMan612/Sovereign-Atlas-Engine, head `ec1b005` (main)
- **Audit:** `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`
- **Plan:** P20 — `fix(map): retire addLayerBelow for base/pack/hillshade/blend layers`
- **Status:** SPEC ONLY. Do not build until decision G5 (device verdict) lands. Read-only spec; no repo changes made by this spec.

## 1. Finding

| ID | Severity | Title |
|----|----------|-------|
| C5 (+ A15, merged) | **Major** | `addLayerBelow` is still the insertion call for base, pack, hillshade, and blend layers, despite the repo's own record that it produces non-painting layers |

### Re-verified evidence (head `ec1b005`, local clone — all lines confirmed 6 Dec 2026)

**The contradiction (the reason G5 exists):**

- `AGENTS.md:135–137` (standing fact): "`style.addLayerBelow(layer, anchor)` has produced a
  layer that exists in `style.layers` and never paints. Plain `addLayer` works. Compare those two
  first when features reach their source but nothing draws."
- `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/map/AtlasLayerInstaller.kt:233–234`:
  "addLayer is used deliberately: plain addLayer is the form verified to paint on device, and
  addLayerBelow has produced layers present in style.layers that never render."
- `AtlasLayerInstaller.kt:289–291`: "with addLayerBelow the CoT marker layer sat in the style but
  never painted on device while its source held the data, and addLayer rendered immediately."
- **But** `AtlasLayerInstaller.kt:261–263`: "These three were previously added below
  WAYPOINTS_LAYER. **Both forms render on device**, so this is defence in depth rather than a bug
  fix: it removes three more uses of addLayerBelow, leaving only the two ops-graphics layers,
  which must stay below MESH_TRACK_LAYER by design, and PLI."

The repo's own comments disagree with each other. One device check settles it (G5).

**Remaining `addLayerBelow` call sites (all confirmed by grep 6 Dec 2026):**

`MapStyleSync.kt` (5 sites):
- `:164` — blend layer
- `:311` — base template
- `:381` — vector base
- `:428` — MBTiles pack
- `:499` — hillshade

`AtlasLayerInstaller.kt` (5 sites):
- `:319` — `OPS_ZONE_LAYER` (below `MESH_TRACK_LAYER`)
- `:330` — `OPS_LINE_LAYER` (below `MESH_TRACK_LAYER`)
- `:343` — `PLI_LAYER` (below `WAYPOINTS_LAYER`, guarded by `getLayer(WAYPOINTS_LAYER) != null`)
- `:389` — `VIEWSHED_FILL_LAYER` (below `WAYPOINTS_LAYER`)
- `:400` — `VIEWSHED_LINE_LAYER` (below `WAYPOINTS_LAYER`)

Note the audit text says "AtlasLayerInstaller.kt (OPS_ZONE, OPS_LINE, PLI, VIEWSHED fill/line)" —
confirmed exactly: those five sites are the five listed above.

**Why it matters:** the basemap-adjacent layers — the ones whose invisibility looks like "no map" —
go through the suspect call. No test pins that they paint.

### Drift / corrections vs the audit

- **None on the finding itself.** All cited lines match `ec1b005` exactly.
- Addition: the exact installer line numbers above (319/330/343/389/400) — the audit did not list
  them, so they are recorded here for the implementer.

## 2. Acceptance criteria (copied verbatim from the audit plan table, P20)

> `MapStyleSync.kt`, `AtlasLayerInstaller.kt`. Acceptance: all layer insertions use ordered plain
> `addLayer`; device smoke asserts each installed layer exists and is visible. Needs device verdict G5.

## 3. Decision needed — G5 (addLayerBelow device verdict)

**Question for Glenn:** one device check — does `addLayerBelow` paint or not on the target device
(Moto G 2025, the repo's primary target; MapLibre `13.3.1`)? The repo's comments disagree, and the
answer decides whether P20 is a bug fix or a defence-in-depth cleanup.

**What is blocked on G5:** the migration itself. If the verdict is "addLayerBelow never paints",
migrate everything (and treat the layers as currently broken). If the verdict is "both forms
render", the migration is still worth doing (ordered plain `addLayer` is the verified form, and
it removes the contradiction), but it is lower urgency and the PR body must say so honestly —
do not present a defence-in-depth cleanup as a bug fix.

**What can be done before G5 lands:**

- Write the device smoke test harness (see Section 5, step 2) — the test shape is the same
  either way: install each layer, assert it exists in `style.layers` **and** is visible.
  What "visible" means must be defined by the verdict run (see below).
- Map the install order: list every layer installed by `MapStyleSync` + `AtlasLayerInstaller` in
  current Z-order, so the ordered-`addLayer` replacement preserves it exactly. This is pure
  reading; do it now.
- Do **not** migrate call sites before the verdict — the verdict determines the PR's framing and
  whether any currently-"working" layer is actually broken (which changes what the smoke test
  must catch).

**The device verdict procedure (for Glenn or a device-holder):**

1. On the target device, with the `ec1b005` build, confirm each of the 10 `addLayerBelow` layers
   is present in `style.layers` and check whether it paints (base template, vector base, pack,
   hillshade, blend, OPS_ZONE, OPS_LINE, PLI, VIEWSHED fill/line).
2. For any layer that does not paint, switch that one call to plain `addLayer` (temporary local
   change, not a commit) and re-check — confirming the call, not something else, is the cause.
3. Record the verdict per layer (paints / does not paint) and the device + MapLibre version, and
   hand it to the implementer. A single "both render" or "never paints" verdict is acceptable
   only if it was checked per layer.

## 4. Constraints

- **No Java/Android SDK on this VM** — do not attempt any Gradle build here. Build and gate on
  Glenn's laptop. The device verdict itself can only happen on a device (Glenn's Moto G or an
  emulator with MapLibre 13.3.1).
- **No workflow edits from this VM.** P20 touches no workflow file; informational only.
- **Z-order must be preserved exactly.** The replacement is ordered plain `addLayer` in a fixed
  install order (base → hillshade → packs → overlays), as the installer already does for the
  overlay stack. Any layer that must sit *below* another layer (OPS_ZONE/OPS_LINE below
  `MESH_TRACK_LAYER`; PLI/VIEWSHED below `WAYPOINTS_LAYER`) needs its anchor expressed as
  install order: install the lower layers first, then the anchor layer, then the layers above.
  This is the subtle part — `addLayerBelow(layer, anchor)` with a missing anchor behaves
  differently from `addLayer` at the wrong point in the sequence. In particular the PLI site
  (`:343`) is guarded by `if (style.getLayer(WAYPOINTS_LAYER) != null)` — the ordered replacement
  must preserve that guard's intent (do not install PLI below a waypoint layer that does not
  exist yet; install it after waypoints exist, or keep an explicit guard).
- **Interaction with P23 (C11/A19) and P19 (C4):** P23 also touches layer Z-order (blueprint
  rasters below overlays; GIS grouping) and P19 touches `removeBaseLayer`. Coordinate so the
  three plans do not reorder the same layers three different ways. If P19/P23 land first, re-read
  `MapStyleSync.kt` before writing P20 — the line numbers in this spec will have drifted.
- **Release hold:** main is frozen by ruleset 27326190. Open a **draft PR**; Glenn is sole merge
  authority.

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

## 5. Implementation checklist

1. [ ] Confirm G5 is recorded (per-layer device verdict, device + MapLibre version noted). If it
      is not recorded, stop after step 2.
2. [ ] Map the install order first (pre-G5 work): write down the current Z-order of every layer
      installed by `MapStyleSync` (`:164` blend, `:311` base, `:381` vector base, `:428` pack,
      `:499` hillshade) and `AtlasLayerInstaller` (OPS_ZONE, OPS_LINE, PLI, VIEWSHED fill/line,
      plus the plain-`addLayer` overlay stack) as a single ordered list. This list is the
      acceptance oracle for step 4.
3. [ ] Write the device smoke test: after a full style install, assert each installed layer
      (a) exists in `style.layers` and (b) is visible. "Visible" must be defined concretely by
      what the harness can observe — at minimum `style.getLayer(id) != null` plus the layer's
      visibility property `== VISIBLE`; if the harness can go further (a fake `Style` asserting
      insertion order, or an on-device screenshot/pixel check), do that — but do not claim a
      paint assertion the harness cannot actually make. If the only honest assertion available
      in unit tests is existence + visibility flag + insertion order, say so in the PR body and
      let the device verdict (G5) carry the paint claim.
4. [ ] Migrate all 10 call sites to ordered plain `addLayer` in the fixed install order from
      step 2 (base → hillshade → packs → overlays). Preserve every anchor's intent as install
      order; preserve the PLI `WAYPOINTS_LAYER` existence guard in equivalent form.
5. [ ] Delete or correct the contradictory comments: `AtlasLayerInstaller.kt:261–263` ("Both
      forms render on device") must be updated to the G5 verdict, and the AGENTS.md standing
      fact (`AGENTS.md:135–137`) must be updated to match. The repo must not still disagree with
      itself after this PR. (AGENTS.md is a repo file — editing it is part of this PR, not a
      side task.)
6. [ ] Re-run the smoke test (green) and the full laptop host gate (Section 4). All suites green.
7. [ ] Device re-verification: the same device check as G5, on the migrated build — every layer
      paints. Record the result in the PR body.
8. [ ] Open a **draft PR** titled `fix(map): retire addLayerBelow for base/pack/hillshade/blend layers`
      referencing findings C5/A15 and decision G5, with the per-layer verdict table in the body.

## 6. What "done" looks like

- Zero `addLayerBelow` calls remain in `MapStyleSync.kt` and `AtlasLayerInstaller.kt`
  (grep-clean across `apps/`).
- All layer insertions use ordered plain `addLayer`; the Z-order from step 2 is preserved
  (proven by the smoke test's insertion-order assertions).
- Device smoke asserts each installed layer exists and is visible; the post-migration device
  check (step 7) confirms every layer paints.
- The contradictory comments are resolved: installer comments and AGENTS.md agree with the G5
  verdict.
- Full laptop host gate + CI green on the draft PR.
- Draft PR open, unmerged (merge is Glenn's call; main is frozen).
