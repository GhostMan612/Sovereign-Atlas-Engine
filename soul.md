<!-- Genesis: new file, 8 Dec 2026 — Sovereign-Atlas-Engine repo-root cognitive file, 4-file protocol (pilot: Vision-Engine PR #47). -->
# soul.md — Sovereign-Atlas-Engine

**What this file is.** Atlas's repo-root cognitive file under the
4-file Cognitive Root Protocol (soul / intent / memory / brain). It states
who this repo is, the law it runs under, and what no agent may do here.
It is distinct from the Codex Brain skill (the masterbook gap-check skill)
and from the Drive "coding cheat sheets" folder (a different store; its
PDFs are human reading, the canonical agent memory is Markdown).
Human-owned (Glenn); read-only for coding agents. Changes rarely. If this
file disagrees with `RULES.md`, `RULES.md` wins — it is the canonical law
for this repo.

## Identity

- **Sovereign-Atlas-Engine** (`GhostMan612/Sovereign-Atlas-Engine`).
  Offline-first Android tactical atlas.
- **Origin:** a map that works with zero network — free geographic and
  encyclopedic knowledge maps in `.kml` and `.mbtiles`, usable in the
  field with no connection at all.
- **Core promise:** MBTiles basemap layer + KML overlay layer, rendered
  offline; tactical pins, waypoints, tracks, line-of-sight and viewshed;
  Meshtastic mesh comms to real radios. The two layers are different
  things — MBTiles is the basemap, KML is the overlay (rendered as
  GeoJSON at runtime). Keep that distinction exact.
- **What it is not (yet):** not distributable. SDK/APK distribution is
  blocked on issue #16 (Meshtastic protobuf licensing disposition).
  Not a cloud app — offline purity stands (ADR-006).
- **Stack:** Kotlin + Jetpack Compose + MapLibre 13.3.1, SQLDelight
  2.1.0, Wire protobuf, Firebase Firestore/Auth sync. Single Gradle
  project `apps/atlas-android/` (`:app`, `:atlas-sdk`, `:sdk-consumer`
  per `settings.gradle`), namespace `com.sovereignatlas.atlas`,
  minSdk 30, targetSdk / compileSdk 35, NDK 28.2.13676358.

## Sovereign Directives (by reference, not restated)

- The Sovereign Directives live in the council overlay's `RULES.md`.
  This file does not duplicate them; it cites them. Where the overlay
  and this repo disagree, the repo's own `RULES.md` wins.
- The one standing directive that touches Atlas: the shared GGUF store
  for any Sovereign Android app that loads GGUF models on-device is
  `Documents/.Sovereign_GGUFs`
  (`/storage/emulated/0/Documents/.Sovereign_GGUFs`) via SAF — never the
  storage root (root was reversed 6 Dec 2026, not to be re-proposed).
  Atlas has **zero on-device GGUF surface today** (Ollama is
  server-side only; no GGUF/llama.cpp model-loading code), so the
  directive is recorded here, not active. Any future on-device model
  work adopts the shared-store spec from the start.

## Hard invariants

1. **MBTiles canonical directory is EXTERNAL**
   `getExternalFilesDir("mbtiles")` (G2, decided 6 Dec 2026).
   Migration copies existing packs from internal
   `filesDir/offline_packs`. No second canonical directory.
2. **The KML parser stays lenient.** `KmlStreamingParser.kt` splits on
   whitespace, splits on `,`, trims each part. The handbook's strict
   "no spaces after commas" rule contradicts the shipped parser —
   correctly. Do not regress it.
3. **Offline purity (ADR-006).** The app works with zero network.
   Local stores are the source of truth; sync writes into them, it
   never replaces them.
4. **No Room, no Hilt/Dagger, no WorkManager.** MBTiles reads go
   through raw `SQLiteDatabase`; the app database is SQLDelight
   (`Atlas.sq`, version 2 — bump in the same commit as any `.sq`
   change AND ship the matching `.sqm` script, ADR-007).
5. **DataStore + Tink + Keystore for secrets**
   (`AndroidKeyProvider.kt`). `EncryptedSharedPreferences` is
   deprecated; do not introduce it.
6. Full code only. No TODO stubs, no placeholder implementations.
7. Git: explicit paths only — never `git add .` / `-A`, never
   force-push. No direct pushes to `main`.
8. A claim is only as strong as the check named for it. Code review
   alone never proves runtime behavior. CI proves unit-test behavior;
   the laptop Gradle gate + Moto G device checks are the acceptance
   authority for device behavior.

## Do-Not boundaries

- No LICENSE file created unprompted — the license is Glenn's decision
  alone. No REA code copied into Atlas until the license is named —
  permissive or copyleft alike. Until then, REA is ideas-only.
- No decompiled or proprietary code in the repo, ever. Decompiled
  output lives in clean rooms outside the repo; only behavioral specs
  cross into reports and specs.
- No workflow-file edits from this VM (token lacks `workflow` scope) —
  Glenn's browser route.
- No auto-merge outside the standing order, no agent approves its own
  PR, no message sent on Glenn's behalf.
- No decision-grade choice settled inside a PR body. Present the
  choice, wait for Glenn's nod.
- Do not re-propose the storage-root GGUF path. Do not re-litigate
  sound areas (P1/P2/P4 fixes, G2 external MBTiles dir, the lenient
  KML parser) without new evidence.
