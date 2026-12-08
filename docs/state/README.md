# Sovereign-Atlas-Engine — state handoff index

**Date:** 8 Dec 2026 (refresh 2; original placement 7 Dec 2026)
**Base:** main `3d6d0ac52dd0a6bb4d53c2ac5057dd5c5a20d57f` (P28 test-rename half, PR #63)
**Snapshot source:** live state verified 8 Dec 2026 ~14:26 CST — `gh api` (0 open PRs, issues #9/#10/#16 open, main CI run `48150553883` success on `3d6d0ac5`)
**Model:** Vision handoff model — this file is the live-state index for the handoff placed under `docs/state/`.

**Refresh note (8 Dec 2026):** the header state below is updated to main `ade99059` (PRs #58, #60, #61 merged since the 7 Dec placement). The file inventory table is unchanged — it records the 7 Dec placement as placed; the placed files themselves are untouched by this refresh.

**Refresh note 2 (8 Dec 2026):** header state updated to main `3d6d0ac5` (PRs #62 state refresh, #63 P28 test-rename half merged since refresh 1). Three files added after the 7 Dec placement (below) — the original inventory table is unchanged, it still records the 7 Dec placement as placed.

## Files added after the 7 Dec placement

| Target path | Source | Bytes | SHA-256 | Date |
|---|---|---|---|---|
| `docs/state/laptop-handoff-2026-12-08.md` | `atlas-reconciliation/laptop-handoff-2026-12-08.md` | 12,754 | `0adc3c8e617003e43034b8a58003f48d265d8865b1b6d4f715303fc9deef788c` | 2026-12-08 |
| `docs/state/atlas-reconciliation/p26-p27-p28-status-2026-12-08.md` | `atlas-reconciliation/p26-p27-p28-status-2026-12-08.md` | 4,000 | `5e53500722fb94f0b1be2b2362a58acad47fcc2e845f930854df4b2f2b0ed5ab` | 2026-12-08 |
| `docs/state/living-repo-self-aware-scan-2026-12-08.md` | `your_files/living-repo-self-aware-scan-2026-12-08.md` | 30,047 | `41042a370376bae326840815443fcf390370b9233e8725c5e3f249c9631990fe` | 2026-12-08 |

This PR places the inventoried handoff-grade workspace files into the repo as a
single snapshot. Draft only; Glenn decides merges. No code in this PR is new
production code: the `atlas-kml/` parsers/tests are handoff copies of workspace
work (Oct 2026), and the `atlas-rea/` notes and REA reports are research
records. No decompiled content is included anywhere in this PR.

## Repo state at snapshot time

- **Main:** `3d6d0ac5` — main CI run `48150553883` success.
- **Open PRs:** 0 (PR #58 state handoff merged `644bba68`; PR #60 Kotlin & Android 10-pack merged `5f14e78e`; PR #61 4-file foundation merged `ade99059`; PR #62 state refresh merged `69c846db`; PR #63 P28 test-rename half merged `3d6d0ac5`; all branches auto-deleted).
- **Open issues:** #16 (Meshtastic protobuf licensing — LEGAL blocker before any SDK/APK distribution), #10 (release job / signed APK artifacts), #9 (Meshtastic ToRadio/FromRadio BLE+USB — code landed, pending physical radio verification).
- **Handbooks on main:** 16 sets, 16 PDFs under `docs/handbooks/` (verified live from the API tree at `3d6d0ac5`). Root foundation files `soul.md` / `intent.md` / `memory.md` / `brain.md` on main since PR #61. Laptop handoff on main at `docs/state/laptop-handoff-2026-12-08.md`.
- **Freeze:** ruleset `27326190` ("Release hold - freeze main") verified disabled 6 Dec 2026. Tag ruleset `27326032` remains active.
- **Audit:** Geo/MapLibre adversarial audit, 4 Dec 2026 — NOT RECONCILED (3 blockers / 29 majors / 35 minors, 67 unique findings). 21 of 30 plans merged as code; P24/P25 Gradle halves merged; P3, P7, P12, P20, P24/P25 workflow halves, P26, P27, P28 remain specced/gated.
- **Local clone:** `~/workspace/repos/Sovereign-Atlas-Engine` was at `a937bd2` at last check 7 Dec 2026; resync to `3d6d0ac5` owed.
- **GGUF:** Atlas has no on-device GGUF usage. Canonical shared store for ALL Sovereign Android apps is `Documents/.Sovereign_GGUFs` (`/storage/emulated/0/Documents/.Sovereign_GGUFs`), via SAF, never the storage root — standing rule confirmed 7 Dec ~16:52 CST.

## Open decisions carried as open

- **G1** — KML style model for P12 (per-feature properties + `match` expressions, or per-feature layers).
- **G3** — glyph/sprite sourcing for P7 (generate at build time, vendor prebuilt files, or delete the `glyphs`/`sprite` keys).
- **G4** — release-prep timing for P3/P24 (API 36, 16 KB alignment, R8 now or defer to release prep).
- **G5** — `addLayerBelow` device verdict for P20 (one device check before migrating call sites).
- **Issue #16** — Meshtastic protobuf licensing disposition (legal; not resolvable from code). REA pass 2 sharpened it, did not close it.
- **Atlas repo license** — Atlas has NO repo-level LICENSE file (verified live). Gates REA auto-copy: the pass-2 copy ledger is copied 0, rewritten 0, ideas-only 12/12 until Glenn names a license.
- **4-file foundation** — merged as PR #61 (8 Dec, `ade99059`): `soul.md` / `intent.md` / `memory.md` / `brain.md` at the repo root, Vision PR #47 pattern, Atlas-specific.

## REA status

- **Pass 1 DONE 7 Dec 2026:** top 10 ranked + first pass on top 3 (OsmAnd, Organic Maps, Meshtastic app).
- **Pass 2 DONE 7 Dec 2026:** top 12 deep, decomp-REA into clean rooms under `~/workspace/rea-cleanrooms/atlas-engine/` (Glenn decision B). Report and all 12 per-app notes are placed in this PR. No decompiled source appears in any placed file; only behavioral specs crossed from the clean rooms.
- **Auto-copy:** authorized globally 7 Dec ~14:37 CST, but BLOCKED for Atlas on the repo-license call above. Queue note placed in this PR.
- **License posture:** GPL/AGPL candidates ideas-only; Apache 2.0 (Organic Maps) attribution-required; proprietary ideas-only.

## r2 README generations — triage

`atlas-reconciliation/r2/` holds many README generations from merge run 2 (PRs #52–#56). Only ONE is placed: `readme-final.md` (48,943 B), the final cumulative handbook index at `a937bd2`. Verified byte-identical groups (SHA-256):

- `readme-final.md` = `readme-merged-56.md` = `readme-verify-56.md` — `9d0c0b9c74aab97fefa1986f255f0e041d404d52dc3205f0ea86ce405050a8f8`
- `readme-c843c86.md` = `readme-merged-55.md` = `readme-verify-55.md` — `907ef606be486111b8b932a4db0844ab6dcb3b3d18ecc214687db0db7f5989f5`
- `readme-d7aae38.md` = `readme-merged-54.md` = `readme-verify-54.md` — `73d2a63d970348f76cb3287dd2f9a2b8ea6d71f6715aa3c581f9cb8823c04f6b`
- `readme-f161b8f.md` = `readme-merged-53.md` = `readme-verify-53.md` — `91c26e21ac8924336b51341fe96c729e732d58e197832218db051e3e0eb0bb72`

The other generations and the r2 JSON payload files (`blob-*.json`, `commit-*.json`, `tree-*.json`) are working scratch and are NOT placed.

## Clone files note

`SESSION_HANDOFF.md`, `ATLAS_OVERLAY_README.md`, `OVERLAY_SHA256.json`, and `COLD_START.md` are already tracked on main at the repo root (verified in the API tree at `1a63b173`). The copies under `docs/state/` are the handoff snapshot of the same files as read from the local clone on 7 Dec 2026.

## File inventory — 48 placed files + this index

| Target path | Source path | Bytes | SHA-256 | Date |
|---|---|---|---|---|
| `docs/state/atlas-reconciliation/REPO_STATE-refresh-2026-12-07.md` | `atlas-reconciliation/REPO_STATE-refresh-2026-12-07.md` | 7,800 | `f8558f4f05d14ad6d872c36835547984b1f3b6d1d0413f4f5c5147142f7919c8` | 2026-12-07 |
| `docs/state/atlas-reconciliation/PROGRESS.md` | `atlas-reconciliation/PROGRESS.md` | 17,509 | `3ee3205deb0724dae40bfcf12a204b7073781bc8f7a06422209941529afc5f99` | 2026-12-06 |
| `docs/state/atlas-reconciliation/gguf-canonical-path-2026-12-06.md` | `atlas-reconciliation/gguf-canonical-path-2026-12-06.md` | 4,999 | `f6bf34d61d4b62123fcbf063686eb6ade0b16f1f93940722f022063ff084fed2` | 2026-12-07 |
| `docs/state/atlas-reconciliation/specs/issue-09-radio-verification.md` | `atlas-reconciliation/specs/issue-09-radio-verification.md` | 6,364 | `8f7ed291dff9280a5d920f625e5bbba333bbb5a4aadd0c5ca76d3c47abf86e51` | 2026-12-06 |
| `docs/state/atlas-reconciliation/specs/p01-unify-pack-directory.md` | `atlas-reconciliation/specs/p01-unify-pack-directory.md` | 10,015 | `2df70ea6c65cf5f98289dc6ebb03c7f21226b6af0df95b789f283253056e8b7b` | 2026-12-06 |
| `docs/state/atlas-reconciliation/specs/p03-target-api-36.md` | `atlas-reconciliation/specs/p03-target-api-36.md` | 9,526 | `9abda203435b8074081f0d7a2c9ca20e65cd723e06a2b26c507cb483e5d55ca7` | 2026-12-06 |
| `docs/state/atlas-reconciliation/specs/p07-glyphs-sprites.md` | `atlas-reconciliation/specs/p07-glyphs-sprites.md` | 11,568 | `8173187dfe39cd767e553915ac68e31dc9179d53d15c0f655720d152d236aa9d` | 2026-12-06 |
| `docs/state/atlas-reconciliation/specs/p12-kml-styles.md` | `atlas-reconciliation/specs/p12-kml-styles.md` | 11,644 | `9468fb56c1d2f92d4a342cd4e3fae81a000e43d0e06c57be11d9a4b6f5524d73` | 2026-12-06 |
| `docs/state/atlas-reconciliation/specs/p20-retire-addlayerbelow.md` | `atlas-reconciliation/specs/p20-retire-addlayerbelow.md` | 11,751 | `e36b239cdbf197826969d4cdbb3816bdd61ffc359d79cf0bf5311c6f77c378c2` | 2026-12-06 |
| `docs/state/atlas-reconciliation/specs/p24-workflow-half.md` | `atlas-reconciliation/specs/p24-workflow-half.md` | 14,339 | `d4d51a617e02ea58cbbf62aa636e880437f2336a7c9f13336592c943fe6b2a38` | 2026-12-06 |
| `docs/state/atlas-reconciliation/specs/p25-workflow-half.md` | `atlas-reconciliation/specs/p25-workflow-half.md` | 11,194 | `6605ca17807d0178b4450764e08540318e31b6f8654658ecd9ad745de468b487` | 2026-12-06 |
| `docs/state/atlas-reconciliation/specs/p26-release-graphs-evidence.md` | `atlas-reconciliation/specs/p26-release-graphs-evidence.md` | 12,614 | `7bc92b72943a1e54628ce54f0f9a186fe594615beff2a6554b82d4c89f39fda7` | 2026-12-06 |
| `docs/state/atlas-reconciliation/specs/p27-publisher-ci.md` | `atlas-reconciliation/specs/p27-publisher-ci.md` | 9,582 | `3a6cf50df7eab0e6692cf79265b48861ceb2685d2b056320ea36adf864b6a929` | 2026-12-06 |
| `docs/state/atlas-reconciliation/specs/p28-ci-concurrency-cache-firewall.md` | `atlas-reconciliation/specs/p28-ci-concurrency-cache-firewall.md` | 11,803 | `a7ff9d7c13e9f963223bd3b7362a5a10007763d38675b5a4301fc19659e33582` | 2026-12-06 |
| `docs/state/atlas-reconciliation/r2/readme-final.md` | `atlas-reconciliation/r2/readme-final.md` | 48,943 | `9d0c0b9c74aab97fefa1986f255f0e041d404d52dc3205f0ea86ce405050a8f8` | 2026-12-07 |
| `docs/state/atlas-rea/REA-top10-and-top3-first-pass-2026-12-07.md` | `atlas-rea/REA-top10-and-top3-first-pass-2026-12-07.md` | 23,475 | `d15342adcc904e19354cc0b08a22b3a29d66089758bdcbddcad97e61136b5247` | 2026-12-07 |
| `docs/state/atlas-rea/REA-pass2-top3-deepening-2026-12-07.md` | `atlas-rea/REA-pass2-top3-deepening-2026-12-07.md` | 31,265 | `0b0ce4b960b3c463ce7cafab246d612e968b2ae16683668e859bc314b2e54c09` | 2026-12-07 |
| `docs/state/atlas-rea/auto-copy-queued-2026-12-07.md` | `atlas-rea/auto-copy-queued-2026-12-07.md` | 2,333 | `6f59561fd5f7a97a872c561215fef7d906abea2d4dbedc375d3c88e94edf187d` | 2026-12-07 |
| `docs/state/atlas-rea/notes/atak-civ-deep-pass-2026-12-07.md` | `atlas-rea/notes/atak-civ-deep-pass-2026-12-07.md` | 21,939 | `d448f69c20f5ff1611b7dac79393894e6ededfbe4cbe87b723f459fecf064d96` | 2026-12-07 |
| `docs/state/atlas-rea/notes/avenza-maps-deep-pass-2026-12-07.md` | `atlas-rea/notes/avenza-maps-deep-pass-2026-12-07.md` | 25,581 | `060282a226e66dfe3fd540accf1b14aea390a71eb21f23403892d8043a1f255e` | 2026-12-07 |
| `docs/state/atlas-rea/notes/gaia-gps-deep-pass-2026-12-07.md` | `atlas-rea/notes/gaia-gps-deep-pass-2026-12-07.md` | 47,264 | `8c012b63a772407601c187a2dda669311debbc04e8f2102cac85cbc931fa1a13` | 2026-12-07 |
| `docs/state/atlas-rea/notes/locus-map-deep-pass-2026-12-07.md` | `atlas-rea/notes/locus-map-deep-pass-2026-12-07.md` | 21,116 | `2b16366d7674a0c7c9d8ad4f8b3d87e5f54320def7971013a92d6a8651aa6f01` | 2026-12-07 |
| `docs/state/atlas-rea/notes/mergin-maps-deep-pass-2026-12-07.md` | `atlas-rea/notes/mergin-maps-deep-pass-2026-12-07.md` | 14,116 | `ff277e603c8a02cf5b5b2086e0dc3ff6e45f2b4fe952afed581c8ced80cdea76` | 2026-12-07 |
| `docs/state/atlas-rea/notes/meshtastic-first-pass-2026-12-07.md` | `atlas-rea/notes/meshtastic-first-pass-2026-12-07.md` | 36,916 | `04e7412a7d26f07a5fd27bb121069055a1b4e24c7e97b7fac274948cccf0107b` | 2026-12-07 |
| `docs/state/atlas-rea/notes/onx-hunt-deep-pass-2026-12-07.md` | `atlas-rea/notes/onx-hunt-deep-pass-2026-12-07.md` | 26,536 | `f0f5f8f5754af51ef11101908fa8dcfb228ea212a82d8f10f7167606064fdb79` | 2026-12-07 |
| `docs/state/atlas-rea/notes/organicmaps-first-pass-2026-12-07.md` | `atlas-rea/notes/organicmaps-first-pass-2026-12-07.md` | 34,387 | `281483ec0b164d42a576a29bfbdff0811ce7df405c03ec2780656cdac792f9a7` | 2026-12-07 |
| `docs/state/atlas-rea/notes/oruxmaps-deep-pass-2026-12-07.md` | `atlas-rea/notes/oruxmaps-deep-pass-2026-12-07.md` | 9,538 | `70b257c4fca2d867c4d40a6068c9d9445cca64ee175e53c99d52d93650acc1af` | 2026-12-07 |
| `docs/state/atlas-rea/notes/osmand-first-pass-2026-12-07.md` | `atlas-rea/notes/osmand-first-pass-2026-12-07.md` | 28,703 | `eb25a6e5550a7ff393b7a0c46c18713356be125bcb056ebe3f15c46ce290000c` | 2026-12-07 |
| `docs/state/atlas-rea/notes/osmtracker-deep-pass-2026-12-07.md` | `atlas-rea/notes/osmtracker-deep-pass-2026-12-07.md` | 30,563 | `52f4df6e587f58be2ee6f7d09a2b694086f3cd3bcf577dc86345bb95d39afbe5` | 2026-12-07 |
| `docs/state/atlas-rea/notes/qfield-deep-pass-2026-12-07.md` | `atlas-rea/notes/qfield-deep-pass-2026-12-07.md` | 16,843 | `1315eb320e41514b7dcafe8c2e299e1fb2293fece6b203189ffc790dd72c2d23` | 2026-12-07 |
| `docs/state/atlas-kml/KmlStreamingParserTestV2.kt` | `atlas-kml/KmlStreamingParserTestV2.kt` | 15,775 | `be07689ad5f516481a9c897f23f72abf5c48d87cf71d1582b176aecceb0d640e` | 2026-10-27 |
| `docs/state/atlas-kml/KmlStreamingParserTestV3.kt` | `atlas-kml/KmlStreamingParserTestV3.kt` | 17,389 | `e1b2f4bf7d57f8fbd799edcfefdf5caa85c7205a5b6613d8f7494271e5a25168` | 2026-10-27 |
| `docs/state/atlas-kml/KmlStreamingParserTestV4.kt` | `atlas-kml/KmlStreamingParserTestV4.kt` | 18,485 | `91e13c67e10bbc89ed2f4faf3ab1e2fc97f28a68718b3eaee61f276ae8d3daa9` | 2026-10-27 |
| `docs/state/atlas-kml/KmlStreamingParserTestV5.kt` | `atlas-kml/KmlStreamingParserTestV5.kt` | 19,262 | `f9b7d73ee9cd729acb86313541a4d192f704a6ecf8e8e0ff23a88f8c3f5c2c54` | 2026-10-27 |
| `docs/state/atlas-kml/KmlStreamingParserV2.kt` | `atlas-kml/KmlStreamingParserV2.kt` | 21,941 | `4e380dd76769ee26785ad05811fd248facca6bbe191ae8664d72200526d4ba61` | 2026-10-27 |
| `docs/state/atlas-kml/KmlStreamingParserV3.kt` | `atlas-kml/KmlStreamingParserV3.kt` | 25,488 | `62f8205a94e61e9a3cad5d6bdbd45041a92ea288a8174355d4bc59dd99c24d7f` | 2026-10-27 |
| `docs/state/atlas-kml/KmlStreamingParserV4.kt` | `atlas-kml/KmlStreamingParserV4.kt` | 25,976 | `9d1f711b5520dc97060e319a2f0a45338caf751f776daad04b34a1ad5cd446d2` | 2026-10-27 |
| `docs/state/atlas-kml/KmlStreamingParserV5.kt` | `atlas-kml/KmlStreamingParserV5.kt` | 26,068 | `ae2b0284d700bf6ba9e0b67e1456e11ce41cc8aa54f01c9b1362935a73bfc627` | 2026-10-27 |
| `docs/state/atlas-kml/atlas.yaml` | `atlas-kml/atlas.yaml` | 5,189 | `fe4e4ebd6e97826ec50464f22c14d2804cc91c7e29b1b512198e5b5adff92b81` | 2026-10-27 |
| `docs/state/atlas-kml/push_file.py` | `atlas-kml/push_file.py` | 885 | `e781d5e43e4a3ee85abfdec349db4cc202fb44714ecd1361501efc9a18488149` | 2026-10-27 |
| `docs/state/atlas-kml/settings.gradle` | `atlas-kml/settings.gradle` | 539 | `b25c9c5a61a4e17bc116eae8e1a4e72fc4c3ac9cdb52946a39091e449b7754e4` | 2026-10-27 |
| `docs/state/sweeps-2026-12-07-Sovereign-Atlas-Engine.md` | `sweeps/2026-12-07/Sovereign-Atlas-Engine.md` | 25,936 | `917f3a3bbb09e1ce939db88a5a4c39d96099e679c221784f350741c37f3c65bf` | 2026-12-07 |
| `docs/state/atlas-engine-rea-pass-2-2026-12-07.md` | `your_files/atlas-engine-rea-pass-2-2026-12-07.md` | 110,527 | `47781dd81edc2309be5e68892ca1233db331e40dcf7853bff9fca952cf4cebe0` | 2026-12-07 |
| `docs/state/sovereign-atlas-adversarial-audit-2026-12-04.md` | `your_files/sovereign-atlas-adversarial-audit-2026-12-04.md` | 78,773 | `54c2143abb6c2a7041f616aa732ae59b844e61570d35b3fc19311f575c17b789` | 2026-12-05 |
| `docs/state/SESSION_HANDOFF.md` | `repos/Sovereign-Atlas-Engine/SESSION_HANDOFF.md` | 64,310 | `f17ee18b3fa0d7426231f5c927abfb4219406ae86ae26344ffa1cceb72b99697` | 2026-12-05 |
| `docs/state/ATLAS_OVERLAY_README.md` | `repos/Sovereign-Atlas-Engine/ATLAS_OVERLAY_README.md` | 1,695 | `1c1203780f9c6900ea4fe3dbebe7d83de1c206871e1c945c140a0952e2f3e338` | 2026-11-18 |
| `docs/state/OVERLAY_SHA256.json` | `repos/Sovereign-Atlas-Engine/OVERLAY_SHA256.json` | 2,475 | `da27ed3d5a2a0adf32b12ff79ae977f42f5c6310f173891e101b3368ec45b46a` | 2026-11-18 |
| `docs/state/COLD_START.md` | `repos/Sovereign-Atlas-Engine/COLD_START.md` | 12,517 | `aa516262e0add686e55e7a5b568d935123a7d12507251cf08ae68b7965fea3c0` | 2026-11-18 |
