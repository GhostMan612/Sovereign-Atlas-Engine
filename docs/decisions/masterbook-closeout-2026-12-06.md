# Masterbook buildout — closeout decisions (Glenn, 6 Dec 2026)

60 sets across all 13 repos. Zero book-sized Matrix gaps left. Buildout closed.

Source: `~/workspace/your_files/masterbook-closeout-decisions-2026-12-06.md` (Glenn's six closeout calls, 6 Dec 2026).

## Repo-relevant calls — read first

### Geo D14 — MOST RELEVANT to this repo

Pin the glyph builder to an exact version in `package.json` (never bare `npx`).
Build Latin + extended ranges 0-255 through 768-1023 for one compact fontstack
(Noto Sans Regular/Bold). Extend the Pack 9 §4 CI check to fail if
`assets/glyphs/` contains only `.keep` stubs.

Status in this repo (verified live at main `ec1b005`, 6 Dec 2026): **not yet
implemented.** `apps/atlas-android/app/src/main/assets/glyphs/` and
`apps/atlas-android/app/src/main/assets/sprites/` each still contain only a
0-byte `.keep` file — the exact state the extended Pack 9 §4 gate is meant to
reject. The glyph CLI adoption half (pin first, ranges, fontstack, job
location) is an Atlas decision still to be made; the gate-extension half is
recorded as GM-D1 in the Geo audit follow-up. Revisit only the Atlas half
when a text-label surface lands; the gate leg stands on its own.

Related live catch — **C15, heading-up throttle, still live in code:**
`apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/heading/AndroidHeadingSource.kt:86`
registers the rotation-vector sensor with `SensorManager.SENSOR_DELAY_UI`,
with zero filtering/throttling in the heading path, and
`apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/map/AtlasMap.kt:1043-1050`
calls `rotateMap(map, -degrees)` on every heading event while heading-up is
active. No deadband, no throttle. Fix is a Glenn-led code build, not this
docs operation.

### QA D15 — applies to this repo's QA runs

Adopt the v1.2 M15 fields verbatim. One JSON file per run:
`docs/qa/runs/<date>_<sha>.json` (avoids git merge conflicts across PR
branches). Status enum: `pass | fail | flaky | quarantined`.

Note: QA D15 overrides the audit's "single accumulating file is fine"
recommendation — Glenn chose one-file-per-run.

## The six calls in full

```
- QA D15: Adopt the v1.2 M15 fields verbatim. One JSON file per run:
  docs/qa/runs/<date>_<sha>.json (avoids git merge conflicts across PR
  branches). Status enum: pass | fail | flaky | quarantined.
- Geo D14: Pin the glyph builder to an exact version in package.json
  (never bare npx). Build Latin + extended ranges 0-255 through 768-1023
  for one compact fontstack (Noto Sans Regular/Bold). Extend the Pack 9
  §4 CI check to fail if assets/glyphs/ contains only .keep stubs.
- TS MCP D12: Pin floor = @modelcontextprotocol/server@^2.4.0 AND
  @modelcontextprotocol/node. Flag the v1.1 toNodeHandler import line
  as do-not-paste.
- Godot D11: Adopt the v1.1 in-frustum warmup wording. Require an active
  3D camera frustum; skip on pure-2D gl_compatibility loading screens.
- Federal D11: The v1.1 table row IS the spec — 5% compounded annually
  to Mar 24, 1986, then DOI general rate. Implement the two-phase
  function fresh in code, with tests pinned to both Federal Register
  notices (76 FR 43699; 78 FR 11160).
- Flutter D1/C9: C9 stays parked until the D1 product call — which
  Flutter apps, if any, to monetize.
```

The other four calls (TS MCP D12, Godot D11, Federal D11, Flutter D1/C9)
belong to other repos' surfaces; they are recorded here in full so this
repo's copy of the closeout record is complete, not because Atlas has
TypeScript MCP, Godot, federal-interest, or Flutter work.

## What happens next

Pivot queued after closeout (not yet authorized as builds): merging PRs and
fixing the live code catches. Glenn leads code builds from the side chats,
not from this operation. Nothing here merges anything; Glenn is sole merge
authority.
