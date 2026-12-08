<!-- Genesis: new file, 8 Dec 2026 — Sovereign-Atlas-Engine repo-root cognitive file, 4-file protocol (pilot: Vision-Engine PR #47). -->
# brain.md — Sovereign-Atlas-Engine

**What this file is.** Atlas's repo-root cognitive file under the
4-file Cognitive Root Protocol. A map, not an encyclopedia: directory /
module topology, entry points, commands, and typed links to external
knowledge. Pointers only — never inline full docs. Every path in the
on-main sections below was verified against main's tree
(`644bba68`, 8 Dec 2026). Paths in open PRs are marked as such and are
NOT on main yet. Distinct from the Codex Brain skill and from the
Drive "coding cheat sheets" folder. If this file disagrees with
`RULES.md`, `RULES.md` wins.

## Read order

`soul.md` → `intent.md` → `memory.md` → `brain.md`, before touching
code. Canonical law is `RULES.md` — it wins every conflict
(`AGENTS.md` carries the same instruction, then `SESSION_HANDOFF.md`,
then the blueprint section for the task).

## Topology (on main)

```
.                               # repo root
├── soul.md / intent.md / memory.md / brain.md
│                               # this protocol — repo-root cognitive files
├── AGENTS.md / RULES.md / SESSION_HANDOFF.md / ARCHITECTURE.md
│                               # AGENTS.md: how to work here; RULES.md: canonical law;
│                               # SESSION_HANDOFF.md: live state; ARCHITECTURE.md: system map
├── README.md / COLD_START.md / ATLAS_OVERLAY_README.md / OVERLAY_SHA256.json
├── .github/workflows/          # atlas-ci-safe.yml — the only workflow (verify + sdk-consumer-maven)
├── .opencode/                  # 13 agents (atlas-*) + 8 commands (citriage, diagnose, gates,
│                               # lawcheck, probe, smoke, smoketest, verify); plugin/atlas-tools.ts
├── apps/atlas-android/         # Gradle project (settings.gradle includes :app, :atlas-sdk,
│                               # :sdk-consumer); gradle.properties; README.md
│   └── app/                    # Android app module, namespace com.sovereignatlas.atlas
│       ├── build.gradle        # compileSdk/targetSdk 35, minSdk 30, NDK 28.2.13676358,
│       │                       # MapLibre 13.3.1, SQLDelight 2.1.0, Wire; proguard-rules.pro
│       ├── src/main/AndroidManifest.xml
│       ├── src/main/java/com/sovereignatlas/atlas/
│       │                       # 349 .kt files: core/, geo/, map/, ui/, offline/, mesh/,
│       │                       # track/, tactical/, field/, camera/, heading/, layers/,
│       │                       # location/, goto/, measure/, android/, sync/
│       ├── src/main/assets/    # offline_style.json; glyphs/ + sprites/ (.keep only — G3)
│       ├── src/main/proto/     # takmessage.proto
│       ├── src/main/sqldelight/com/sovereignatlas/atlas/db/
│       │                       # Atlas.sq (version 2) + migrations/1.sqm
│       ├── src/main/res/       # drawable/ (splash_background.xml, avd_splash_atlas.xml,
│       │                       # ic_atlas_emblem.xml, ic_splash_compass.xml); values/themes.xml;
│       │                       # xml/ (backup_rules.xml, data_extraction_rules.xml,
│       │                       # network_security_config.xml)
│       ├── src/test/           # 135 *Test.kt files + resources/golden/ (golden JSON/packs)
│       └── src/androidTest/    # 1 file: MeasurePanelTest.kt
├── blueprints/                 # ATLAS_ENGINE_MASTER_BLUEPRINT.md, MASTER_OPERATING_DIRECTIVE.md,
│                               # 01_MODULAR_MAP_ARCHITECTURE.md, 02_TRUE_3D_DEM_AND_VIEWSHED.md,
│                               # 03_MESHTASTIC_LORA_TACTICAL_TRANSPORT.md,
│                               # 04_FIELD_GIS_INGESTION.md, app-track/, atlas-production/,
│                               # gis/, phase-0..13/, camera-layers-sprint.md
├── datasets/                   # manifests/, schemas/
├── docs/                       # REPO_STATE.md (stale — describes 896dd7bd),
│                               # state/ (README index, audits, specs, REA reports —
│                               # merged #58, content describes 896dd7bd, refresh owed),
│                               # architecture/ (ADR-001..013, DEC-020..024, README.md),
│                               # atlas-production/ (evidence/ + templates/),
│                               # decisions/masterbook-closeout-2026-12-06.md,
│                               # data-sources/ (.gitkeep), guides/ (.gitkeep),
│                               # handbooks/ (16 books + README.md)
├── examples/atlas_demo/
├── independent-publisher/      # Python publisher (pyproject.toml, atlas_publisher/, tests/)
├── integrations/               # recovery_for_all/, sovereign_mantle/ (README.md each)
├── samples/sdk-consumer/       # external consumer sample (ExternalConsumerVerificationTest.kt)
└── tools/                      # a4/ (CANDIDATE_PACKER.md, tests/ — CI runs them),
                                # generic-protobuf-author/standalone/
```

## Modules

- `:app` — the Android application. Pure-logic packages (`core/`,
  `geo/`, `camera/`, `layers/`, `field/`, `measure/`, `goto/`,
  `track/`, `offline/`, `tactical/`) carry zero MapLibre / Android /
  Compose imports; rendering lives in `map/` + `ui/` (per
  `AGENTS.md`). `geo/` splits into `cot/`, `elevation/`,
  `gis/`, `graphics/`, `location/`, `los/`, `render/`, `routing/`,
  `viewshed/`. `map/` splits into `cot/`, `graphics/`, `historical/`.
  `ui/` splits into `chat/`, `gis/`, `historical/`, `hud/`, `los/`,
  `mesh/`, `settings/`, `theme/`. `android/` is the platform layer
  (`comms/`, `data/`, `gis/`, `location/`, `map/mbtiles/`, `mesh/`,
  `navigation/`, `offline/`, `services/`, `settings/`, `sync/`).
- `:atlas-sdk` — the standalone SDK (ADR-008). `:sdk-consumer` — the
  in-repo consumer the CI builds against (ADR-008).
- `samples/sdk-consumer/` — the external consumer sample; its
  verification test is the `sdk-consumer-maven` CI check.
- `tools/a4/` — candidate packer + tests (CI runs
  `python3 -B -m unittest discover -s tools/a4/tests`).
- `tools/generic-protobuf-author/` — standalone protobuf authoring
  tool (see `docs/atlas-production/evidence/GENERIC_PROTOBUF_*`).

## Entry points

- `apps/atlas-android/app/src/main/java/com/sovereignatlas/atlas/MainActivity.kt`
  — app entry; splash wiring (`installSplashScreen()`, keep-on-screen
  until `mapReady`, 45 s P2 backstop) + `Theme.Atlas.Launcher`.
- `.../atlas/AtlasApplication.kt` + `AtlasServices.kt` +
  `AppServices.kt` — application + service wiring.
- `.../atlas/map/AtlasMap.kt` — map host (`rotateMap` per heading
  event — C15 lives here).
- `.../atlas/offline/PackTileServer.kt` + `LocalTileServer.kt` —
  loopback tile server for offline packs (B2 fix: unified pack dir).
- `.../atlas/android/mesh/MeshTransportSupervisor.kt` —
  BLE/USB radio transport supervisor (issue #9).
- `.../atlas/android/services/AtlasTacticalService.kt` — foreground
  service (location | connectedDevice).
- `.../atlas/android/sync/FirestoreSyncProvider.kt` — Firebase
  Firestore/Auth sync (the only Firebase surface).
- `apps/atlas-android/app/src/main/assets/offline_style.json` — the
  offline style (terrain source must exist — C1 fix).

## Commands (exact; laptop + device are the acceptance authority)

- CI (`.github/workflows/atlas-ci-safe.yml`, jobs `verify` +
  `sdk-consumer-maven`, JDK 21, Android SDK 35): from
  `apps/atlas-android/` —
  `./gradlew :atlas-sdk:test :sdk-consumer:test
  :app:testPlayDebugUnitTest :app:testEnterpriseDebugUnitTest
  --console=plain --continue --stacktrace --rerun-tasks
  --no-build-cache`; `python3 -B -m unittest discover -s
  tools/a4/tests -v`; `./gradlew atlasDistributionGateTest`.
- Laptop Gradle gate (from `apps/atlas-android/`): the CI unit-test
  command above, plus `:app:assembleDebug` for the full gate.
  Laptop per-terminal setup: `$env:JAVA_HOME = "C:\android\Android
  Studio\jbr"`, `$env:ANDROID_HOME = "C:\android\sdk"`.
- This VM has no Java/Android SDK and no device — the Gradle gate
  cannot run here. Kotlin verification on this VM is CI + code
  review only.
- Device: Moto G 5G (2025, Android 16) — the requirement device.
  Zero device evidence on it yet.

## Knowledge links (typed)

- **Handbooks on main** (`docs/handbooks/`, 16 books + `README.md`):
  Jetpack Compose; Android Sensors/GNSS/CameraX; Git/GitHub Actions
  CI-CD; Play Billing & Store Release; Offline Mesh/CRDT v1.1;
  Transit/GTFS; OSS Licensing/Compliance/SBOM v1.1; Multimedia /
  MediaStore / FFmpeg / Whisper; Android Background/Sensors/Thermal
  v1.1; Offline Backup/Restore/Encrypted Portability; Kotlin &
  Android 10-Pack; SQL/SQLite; Testing & QA v1.2; Android Gradle
  KTS/NDK/16 KB; Android Security Hardening; Geo/MapLibre v1.2.
  Zero open handbook PRs.
- **Blueprints** (`blueprints/`): `ATLAS_ENGINE_MASTER_BLUEPRINT.md`,
  `MASTER_OPERATING_DIRECTIVE.md`, `01`–`04` domain blueprints,
  `phase-0`..`phase-13`, `app-track/`, `atlas-production/`, `gis/`.
- **Architecture decisions** (`docs/architecture/`): ADR-001..013
  (locked), DEC-020..024, `BLUEPRINT-ALIGNMENT-001.md`,
  `SOURCE-MATERIAL.md`.
- **Closeout decisions** (`docs/decisions/`):
  `masterbook-closeout-2026-12-06.md` (QA D15, Geo D14, TS MCP D12,
  Godot D11, Federal D11, Flutter D1/C9, FFmpeg D2, GGUF canonical).
- **Production evidence** (`docs/atlas-production/evidence/`):
  `MESHTASTIC_LICENSING_AUDIT.md`, `DISTRIBUTION_GATE.md`,
  `GATE_MATRIX.md`, `DECISION_REGISTER.md`, `RELEASE_ACCEPTANCE.md`,
  `SDK_INTERFACE_INVENTORY.md`, `DATA_LICENSE_SECURITY_SBOM.md`,
  `FIREBASE_GOOGLE_FEATURE_MAP.md`, dependency inventories
  (`sdk.json`, `play.json`, `enterprise.json`).
- **Drive — "coding cheat sheets" folder** (Google Drive, link only —
  do not move; the Codex Brain skill inventories it live, 64 sets +
  1 zip as of 8 Dec ~02:44 CST). PDFs are human reading; the
  canonical agent memory is Markdown.
- **REA** (VM side): `~/workspace/atlas-rea/` (pass-1 report + notes),
  `~/workspace/your_files/atlas-engine-rea-pass-2-2026-12-07.md`
  (top 12, ideas-only, 0 copied). Clean rooms live outside any repo
  (`~/workspace/rea-cleanrooms/atlas-engine/`).

## Pending — refreshes owed (on main, content stale; no open PR carries them)

- `docs/state/` refresh — on main since #58 merged 8 Dec, but content describes main `896dd7bd`/`1a63b17`. Refresh owed before it can be treated as current.
- `docs/REPO_STATE.md` refresh — on main but describes `896dd7bd`; refresh owed (no open PR carries it).
- Nothing else is open. No open PRs exist.
