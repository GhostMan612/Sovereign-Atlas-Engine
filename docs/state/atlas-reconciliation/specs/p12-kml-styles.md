# Work order — P12: Parse KML per-placemark styles into data-driven paint

- **Repo:** GhostMan612/Sovereign-Atlas-Engine, head `ec1b005` (main)
- **Audit:** `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`
- **Plan:** P12 — `fix(gis): parse KML per-placemark styles into data-driven paint`
- **Status:** SPEC ONLY. Do not build until decision G1 lands. Read-only spec; no repo changes made by this spec.

## 1. Finding

| ID | Severity | Title |
|----|----------|-------|
| A2 | **Major** | KML `<Style>` / `<styleUrl>` / `<LineStyle>` / `<PolyStyle>` / `<IconStyle>` silently dropped; every feature renders the dataset default |

### Re-verified evidence (head `ec1b005`, local clone — all lines confirmed 6 Dec 2026)

- `apps/atlas-android/atlas-sdk/src/main/java/com/sovereignatlas/atlas/geo/gis/KmlStreamingParser.kt`:
  grep for `Style|styleUrl|LineStyle|PolyStyle|IconStyle` returns **zero hits** — no style is
  read anywhere in the file (re-confirmed 6 Dec 2026).
- `KmlStreamingParser.kt:469–528` (`parsePlacemarkBlock`): reads only `name`, `description`, and
  `<Data>` elements into properties (verified lines 469–480: `name`, `description`,
  `properties["name"]` / `properties["description"]`, then the `<Data>` loop). No style handling.
- `apps/atlas-android/atlas-sdk/src/main/java/com/sovereignatlas/atlas/geo/gis/GisModels.kt:34–41`
  (`GisStyle`): the single dataset default — `strokeColorHex = "#39C5F3"`,
  `strokeWidthDp = 2.0f`, `fillColorHex = "#2039C5F3"`, `pointColorHex = "#39C5F3"`,
  `pointRadiusDp = 6.0f`.
- `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/map/MapStyleSync.kt:549–606`
  (`syncUserGisLayers`): paints every feature with that single `GisStyle` default (verified
  lines 549–560: per-dataset source/layer creation, `fill`/`line`/`circle` ids; the paint block
  that follows uses the dataset style only).
- Impact as audited: a red containment polygon, thick route line, or custom icon from Google Earth
  all render identically in cyan, with no warning.

### Related findings (context, not this plan's scope)

- **A1** (altitude → `elevation_m` property, plan P11): if P11 lands first, reuse its
  per-feature-property plumbing; if P12 lands first, design the style properties so P11's
  `elevation_m` fits the same pattern. Coordinate — do not invent two different property schemes.
- **A19** (plan P23): GIS fills/lines/circles must group by layer type across datasets, and
  `fillOpacity` must be set explicitly (today opacity rides inside the 8-digit hex alpha of
  `fillColorHex`, e.g. `"#2039C5F3"`). P12's per-feature paint must set opacity explicitly, not
  smuggle it in hex alpha, or P23 will have to redo it.
- **A3** (plan P13, SchemaData): the property map P12 extends is the same one P13 writes to.
  Keep the property keys namespaced/collision-free (e.g. style keys must not collide with
  ExtendedData attribute names).

### Drift / corrections vs the audit

- **Path correction:** the audit cites short filenames (`KmlStreamingParser.kt`, `GisModels.kt`).
  The verified paths are under the `atlas-sdk` module:
  `apps/atlas-android/atlas-sdk/src/main/java/com/sovereignatlas/atlas/geo/gis/`. The audit's
  line numbers (469–528, 34–41, 549–606) are exact at `ec1b005`.
- No drift in the finding itself.

## 2. Acceptance criteria (copied verbatim from the audit plan table, P12)

> `KmlStreamingParser.kt`, `GisModels.kt`, `MapStyleSync.kt`, tests. Acceptance: LineStyle
> color/width, PolyStyle fill, IconStyle href survive import and render distinctly per feature.
> **Design decision G1 needed first.**

## 3. Decision needed — G1 (KML style model)

**Question for Glenn:** per-feature style properties + `match` expressions, or per-feature layers?

- **Option A — properties + `match` expressions** (Handbook Pack 3 §3.2): the parser stores style
  as per-feature properties (e.g. `style_line_color`, `style_line_width`, `style_fill_color`,
  `style_icon_href`); `MapStyleSync` paints the shared `USER_GIS_*` layers with data-driven
  `match`/`get` expressions that read those properties, falling back to the `GisStyle` default
  when absent. One layer per geometry type per dataset, as today.
- **Option B — per-feature layers:** the parser stores style the same way, but `MapStyleSync`
  creates one layer per (feature, geometry type) with literal paint values. Simpler paint logic,
  but layer count grows with feature count and the A19 Z-order grouping (P23) becomes harder.

**What is blocked on G1:** the parser-to-paint contract — what the parser emits and what
`MapStyleSync` consumes. The parser work and the paint work cannot be written against each other
until the model is chosen.

**What can be done before G1 lands:**

- Write the parser-side tests for the *parsing* half in a model-neutral way: a KML fixture with
  `<Style>`/`<styleUrl>`/`<LineStyle>`/`<PolyStyle>`/`<IconStyle>` (including KML's aabbggrr color
  order — note: KML colors are **alpha-blue-green-red**, not RGB; the parser must convert) and
  assert the parsed properties carry the style values. The property *names* are the only thing
  G1 settles; the test fixture and the color conversion are decision-independent.
- Inventory the style surface: `<Style>` inline vs `<styleUrl>` referencing a shared
  `<Style id="...">` (both must be handled — a shared style referenced by URL is the common
  Google Earth form), `<StyleMap>` (normal/highlight pairs — decide: parse `normal` only, and
  record that choice), `<BalloonStyle>` (out of scope — do not parse, note it).
- Do **not** write the paint half (`MapStyleSync`) before G1.

## 4. Constraints

- **No Java/Android SDK on this VM** — do not attempt any Gradle build here. Build and gate on
  Glenn's laptop.
- **No workflow edits from this VM.** P12 touches no workflow file; informational only.
- **KML color order:** KML `<color>` is `aabbggrr` (alpha, blue, green, red). Converting it to
  `#rrggbb` / `#aarrggbb` incorrectly is the classic bug in this exact task — the spec calls it
  out because the audit does not. Test with a known color (e.g. `ff0000ff` = opaque red, not blue).
- **Do not regress the parser:** the lenient coordinate parsing (audit §"Handbook corrections" #1)
  stays as-is; the 19 PR #1 tests must keep passing. The spaced-coordinate regression test (A18,
  plan P17) is a separate plan — do not bundle it here.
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

1. [ ] Confirm G1 is recorded (Glenn's decision: properties + `match` vs. per-feature layers).
      If it is not recorded, stop after step 2.
2. [ ] Write the test fixtures first (model-neutral, see Section 3):
      - KML with an inline `<Style>` containing `<LineStyle><color>ff0000ff</color><width>4</width>`,
        `<PolyStyle><color>7f00ff00</color>`, `<IconStyle><Icon><href>…</href>`.
      - KML with a shared `<Style id="s1">` + `<styleUrl>#s1</styleUrl>`.
      - Assert parsed features carry the style values (exact property names per G1).
      - Assert the aabbggrr → RGBA conversion with a known color.
      - Assert a placemark with **no** style still renders with the `GisStyle` default
        (`#39C5F3` etc.) — the default path must not change.
3. [ ] Parser (`KmlStreamingParser.kt`):
      - Parse `<Style>` blocks (inline and by-id for `<styleUrl>` resolution) — resolve shared
        styles declared anywhere in the document, not just before the placemark.
      - Parse `LineStyle` color + width, `PolyStyle` color (+ `fill`/`outline` flags if present —
        record if ignored), `IconStyle` href (+ `scale` if cheap; record if ignored).
      - Store as per-feature properties on the `GisFeature` (names per G1; must not collide with
        ExtendedData keys — see P13/A3).
      - `<StyleMap>`: use the `normal` entry; record that `highlight` is not parsed.
      - Unknown/malformed style content: ignore that style element, keep the feature with the
        dataset default, and log at debug level. Never drop the feature over a bad style.
4. [ ] Model (`GisModels.kt`): only if G1 requires it — e.g. a `GisStyle` per-feature override
      type, or nothing at all if properties suffice. Prefer properties-only (no model change) under
      Option A.
5. [ ] Paint (`MapStyleSync.kt:549–606`, `syncUserGisLayers`):
      - **Option A:** data-driven paint — `lineColor`/`lineWidth`/`fillColor`/`iconImage` read
        the per-feature style properties with a fallback to the dataset `GisStyle` default.
        Set `fillOpacity` explicitly (do not smuggle opacity in hex alpha — A19/P23).
      - **Option B:** per-feature layers with literal paint, created in the same Z-order the
        current code uses (fill, then line, then circle per dataset — or per P23's grouping if
        P23 has landed; check before writing).
      - IconStyle href: MapLibre `iconImage` needs a loaded image. If the href is a remote URL,
        do **not** fetch it at paint time — record the href as a property and render a default
        marker, or pre-load it through the existing icon path if one exists. Document the choice
        in the PR body. Never block style sync on a network fetch.
6. [ ] Run the new tests + the existing 19 KML tests (all must pass — no parser regression).
7. [ ] Run the full laptop host gate (Section 4). All suites green.
8. [ ] Open a **draft PR** titled `fix(gis): parse KML per-placemark styles into data-driven paint`
      referencing finding A2 and decision G1. Include a before/after screenshot or device note
      if a device check was possible; if not, say so.

## 6. What "done" looks like

- A KML with a red thick route, a green fill polygon, and a custom-icon point imports and renders
  each feature distinctly (not all cyan) — proven by tests, and by a device check if one was
  available.
- A placemark with no style still renders with the `#39C5F3` dataset default.
- Shared `<styleUrl>` styles resolve; `<StyleMap>` uses `normal`; malformed styles degrade to
  default without dropping the feature.
- `fillOpacity` is set explicitly (A19-compatible); no new property-key collisions with
  ExtendedData (A3/P13).
- All 19 existing KML tests pass; full laptop host gate + CI green on the draft PR.
- Draft PR open, unmerged (merge is Glenn's call; main is frozen).
