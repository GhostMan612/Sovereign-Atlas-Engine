# Work order — P7: Ship real glyphs/sprites or remove the references

- **Repo:** GhostMan612/Sovereign-Atlas-Engine, head `ec1b005` (main)
- **Audit:** `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`
- **Plan:** P7 — `fix(map): ship real glyphs/sprites or remove the references`
- **Status:** SPEC ONLY. Do not build until decision G3 lands. Read-only spec; no repo changes made by this spec.

## 1. Finding

| ID | Severity | Title |
|----|----------|-------|
| B6 / C2 | **Major** (merged duplicate) | Glyphs and sprite are referenced but not shipped |

### Re-verified evidence (head `ec1b005`, local clone — all lines confirmed 6 Dec 2026)

- `apps/atlas-android/app/src/main/assets/offline_style.json:4`:
  `"glyphs": "asset://glyphs/{fontstack}/{range}.pbf"`
- `apps/atlas-android/app/src/main/assets/offline_style.json:5`:
  `"sprite": "asset://sprites/sprite"`
- `git ls-files apps/atlas-android/app/src/main/assets/` returns exactly three entries:
  `glyphs/.keep`, `sprites/.keep`, `offline_style.json` — **both directories are empty**
  (re-confirmed 6 Dec 2026; the `.keep` files are placeholders, not glyphs).
- No build-time generation found (audit grep-verified; re-confirmed: no glyph/sprite generation
  task in `apps/atlas-android/app/build.gradle` or `apps/atlas-android/build.gradle`, and no
  `glyphs`/`sprites` references in any Gradle file).
- `offline_style.json:21–22,28–29` hardcode `source-layer: water` / `roads` (finding B5/C10, plan
  P6) — a neighbouring defect, not this plan's, but the same file: coordinate with P6 so the two
  plans do not conflict on `offline_style.json`.
- `BLANK_STYLE` / `BLANK_STYLE_TERRAIN` (`apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/map/MapStyleSync.kt:63–78`)
  declare **no `glyphs` key at all**, so labels are missing in the online-base path too.

### Closeout overlap — Geo D14 (recorded 6 Dec 2026, Masterbook buildout closeout)

The repo's closeout decisions (`docs/decisions/masterbook-closeout-2026-12-06.md`, draft PR #28)
record Geo D14 for this repo: **pin the glyph builder to an exact version; build ranges 0–255
through 768–1023 for one Noto Sans Regular/Bold fontstack; extend the Pack 9 §4 CI check to fail
on `.keep`-only glyphs** — and note that `glyphs/` and `sprites/` are **still `.keep`-only at main**,
and the C15 heading-up throttle is still live in code.

The D14 closeout splits into two halves, and they have **different** decision states:

- **Gate half — recorded as GM-D1 (adopted):** the Pack 9 §4 CI check that fails on `.keep`-only
  glyphs. Whatever G3 decides, the gate half is already decided: CI must fail while the glyph
  directories contain only `.keep` files. Build the gate as part of this plan regardless of the
  G3 outcome (if G3 chooses "delete the keys", the gate's target changes — see Section 5, step 6).
- **CLI-job half — undecided:** the Atlas-side adoption of the glyph-builder CLI job itself
  (pin exact version in `package.json`, never bare `npx`) is **NOT ADOPTED** for this repo
  (no label surface in the Atlas job). Do not assume the CLI job is approved; G3 is the decision
  that settles sourcing, and the CLI question rides with it.

### Drift / corrections vs the audit

- **None on the finding itself.** All cited lines match `ec1b005` exactly.
- Addition (not a correction): the Geo D14 closeout above post-dates the audit and changes the
  acceptance surface — the gate half (GM-D1) is now a decided requirement, not an optional extra.

## 2. Acceptance criteria (copied verbatim from the audit plan table, P7)

> `assets/offline_style.json`, `assets/glyphs/`, `assets/sprites/`, build task if generated; gate
> check that all `asset://` paths exist. Acceptance: waypoint labels + MGRS labels render in
> Airplane Mode with an MBTiles map; or the keys are removed and the loss is documented.
> Needs decision G3.

Plus the D14 closeout requirement (decided, not optional): the Pack 9 §4 CI gate fails on
`.keep`-only glyphs (GM-D1), and — if generation is chosen — the glyph builder is pinned to an
exact version with ranges 0–255 through 768–1023 for one Noto Sans Regular/Bold fontstack.

## 3. Decision needed — G3 (glyph/sprite sourcing)

**Question for Glenn:** generate SDF glyphs + sprite sheet at build time, vendor prebuilt files,
or delete the `glyphs`/`sprite` keys and document labels as unsupported?

**What is blocked on G3:** the entire fix. All three options touch different files (build task vs.
vendored binaries vs. style-JSON deletion + docs). Do not start generating, vendoring, or deleting
before the decision.

**What can be done before G3 lands:**

- The **gate half (GM-D1) can be built now**: a CI/gate check that every `asset://` path in
  `offline_style.json` resolves to a real shipped file, failing while `glyphs/` and `sprites/`
  contain only `.keep` files. This is decided already and is decision-independent — it fails
  today (correctly) and passes when any G3 option lands (or is re-targeted if G3 deletes the keys).
- Inventory the exact label/icon surface that is currently broken (waypoint `{label}` text, MGRS
  grid labels, sprite-backed icons — per the audit) so the chosen option's verification checklist
  is ready.
- Research the three options (build-time SDF generation tooling + exact version pin; prebuilt
  glyph/sprite sources + licensing; deletion + doc wording) and present the trade-offs in the PR
  body. Do not commit to any of them.
- Do **not** generate, vendor, or delete anything before the decision.

## 4. Constraints

- **No Java/Android SDK on this VM** — do not attempt any Gradle build here. The build-task half
  (if G3 chooses generation) is built and gated on Glenn's laptop.
- **No workflow edits from this VM.** The gate half (GM-D1) is a CI check: if it lives in
  `.github/workflows/atlas-ci-safe.yml` it is **Glenn-applies** (token 404s on
  `.github/workflows/*`); if it can live as a Gradle task + unit test invoked by the existing
  workflow (preferred — see Section 5, step 6), the implementer can build it. Do not assume the
  workflow route; check where the existing Pack 9 §4 gate lives first.
- **Font licensing:** whatever font is chosen (D14 names Noto Sans Regular/Bold), verify its
  license permits redistribution inside the app before vendoring or generating from it. Record the
  license in the PR body.
- **Release hold:** main is frozen by ruleset 27326190. Open a **draft PR**; Glenn is sole merge
  authority.
- **Meshtastic licensing (#16)** remains the distribution blocker and is out of scope.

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

1. [ ] Confirm G3 is recorded (Glenn's decision: generate / vendor / delete). If it is not
      recorded, stop after step 2 — build only the gate half.
2. [ ] **Gate half (GM-D1, buildable now):** add a check that every `asset://` path referenced in
      `offline_style.json` (`glyphs`, `sprite`) resolves to a real shipped file, and that the
      `glyphs/` and `sprites/` directories contain more than `.keep` files. Prefer implementing it
      as a Gradle task and/or a unit test that the existing CI workflow already runs (so no
      workflow edit is needed). If — and only if — it must be a workflow step, hand Glenn the exact
      step text as a Glenn-applies patch; do not attempt the workflow edit from this VM.
      Confirm the gate **fails** on `ec1b005` (red) before the fix lands.
3. [ ] **If G3 = generate at build time:**
      - Pin the glyph builder to an **exact version** (D14: pin in `package.json`, never bare `npx`).
      - Generate SDF PBF glyphs for **one Noto Sans Regular/Bold fontstack**, ranges **0–255
        through 768–1023** (D14).
      - Generate the sprite sheet (`sprite.png` + `sprite.json`, or the MapLibre-expected pair) at
        the same build step.
      - Wire the generation into the app build so a clean build produces the assets; verify a
        clean checkout builds them (no checked-in binaries required if generation is reliable).
      - Record the builder version + font license in the PR body.
4. [ ] **If G3 = vendor prebuilt:**
      - Commit real SDF PBF glyphs (same ranges/fontstack as step 3) under `assets/glyphs/` and a
        real sprite pair under `assets/sprites/`; delete the `.keep` files.
      - Record the source of the prebuilt files, their version, and the font license in the PR body.
      - Verify the vendored files are the ones `offline_style.json` references
        (`{fontstack}/{range}.pbf` naming must match).
5. [ ] **If G3 = delete the keys:**
      - Remove the `glyphs` and `sprite` keys from `offline_style.json`.
      - Document the loss: labels and sprite-backed icons are unsupported — in the style file's
        neighbouring docs and/or `docs/atlas-production/` (whichever the repo uses for map docs).
      - Re-target the GM-D1 gate from step 2: it must now assert the keys are absent (or assert
        the remaining `asset://` paths exist), not fail on the missing glyphs.
6. [ ] Verify on device (or emulator) in **Airplane Mode** with an MBTiles map active: waypoint
      labels and MGRS grid labels render (generate/vendor options), or are absent exactly as
      documented (delete option). If no device/emulator is available, say so in the PR body — do
      not claim the Airplane Mode check was run.
7. [ ] Run the full laptop host gate (Section 4). All suites green, including the new gate check.
8. [ ] Open a **draft PR** titled `fix(map): ship real glyphs/sprites or remove the references`
      referencing findings B6/C2, decision G3, and closeout Geo D14 / GM-D1.

## 6. What "done" looks like

- **Generate/vendor:** waypoint labels + MGRS labels render in Airplane Mode with an MBTiles map
  (device/emulator verified, or the gap honestly recorded); sprite-backed icons render.
- **Delete:** the `glyphs`/`sprite` keys are gone and the loss is documented where a reader of the
  map docs will find it.
- **Either way:** the GM-D1 gate check exists and passes (failing on `.keep`-only glyphs when keys
  are present; re-targeted when they are deleted), and the full laptop host gate + CI are green.
- Glyph builder pinned to an exact version (generate option) with the D14 ranges/fontstack; font
  license recorded.
- Draft PR open, unmerged (merge is Glenn's call; main is frozen).
