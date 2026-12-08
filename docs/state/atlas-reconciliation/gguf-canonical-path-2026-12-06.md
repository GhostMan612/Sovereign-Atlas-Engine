# Shared GGUF store — canonical path record (Atlas side)

## Timeline (all 6 Dec 2026, CST)

- **21:14** — Glenn confirms root (`/storage/emulated/0/.Sovereign_GGUFs`) in the StoryWeaver chat.
- **21:42** — Glenn confirms root again in the Atlas chat ("No, canonical is storage/emulated/0/.Sovereign_GGUFs").
- **21:43** — Atlas chat propagates root to four built-in-AI side chats: HuntingDog, LexiForge, MemoirForge, IndiOSINT (re-point from Documents to root). MemoirForge was already building the re-point on Glenn's own confirmation there a minute earlier.
- **21:55** — Glenn reverses in the MemoirForge chat: "Keep Documents — root is blocked" + "Update all other repos that use onboard AI".
- **22:13** — Glenn confirms the reversal in the main chat: keep `Documents/.Sovereign_GGUFs` as the canonical parent, stop the root re-point.

## Canonical (current, decided)

**`Documents/.Sovereign_GGUFs`** — i.e. `/storage/emulated/0/Documents/.Sovereign_GGUFs`.
Folder name exactly `.Sovereign_GGUFs` (dot-prefixed, case-sensitive). Shared across all AI apps.

Root (`/storage/emulated/0/.Sovereign_GGUFs`) is OUT — it was the call from 21:14–21:43, reversed 21:55/22:13.

## Scope

Reversal is GLOBAL per Glenn's 22:13 main-chat call ("keep Documents/.Sovereign_GGUFs as the canonical parent") — not MemoirForge-only. The MemoirForge worker's open question on this is already answered by that call. Note: its claim that "HuntingDog, IndiOSINT are still on root work" is stale — both confirmed Documents at 22:16 CST.

## Corrections sent 22:13–22:14 CST (Atlas chat)

- HuntingDog — stop the root re-point in PR #30 / picker WO; keep Documents. **CONFIRMED 22:16 CST: Documents stands. Branch `feat/shared-gguf-store` still at `4421cb74`; the re-point commit (`4a2a90b3`) was prepared but never pushed, so nothing to revert — abandoned and annotated as cancelled. Store file still reads "Canonical parent is Documents", settings copy still "Pick Documents (recommended)". Picker/verifier WO revised to Documents-based. PR #30 proceeds Documents-based, mergeable clean, CI on that head still running.**
- LexiForge — do not re-point to root; keep Documents. **STILL OUTSTANDING 22:31 CST — and harder than the others: root already MERGED there as PR #144 (squash 40d2050, ~21:50 CST, branch gguf/root-parent, head 8eb2fbf), before the reversal. A revert PR is needed, not just stopping work. Follow-up sent 22:31 CST.**
- IndiOSINT — do not re-point to root; keep Documents. **CONFIRMED 22:16 CST: Documents stands. PR #100 (root re-point, head de87922) CLOSED, never merged; branch `fix/shared-gguf-store-root-parent` deleted from the remote. Store never re-pointed in code (PR #86 Documents parent correct as shipped); UI copy unchanged. Local AI notes fold-in (§8.3) + rebuild spec corrected to Documents; zero "canonical parent is ROOT" strings left in notes. No re-point PR open anywhere in the repo.**
- MemoirForge — NOT messaged; Glenn reversed it directly in that chat at 21:55. **REVERT LANDED 22:31 CST: PR #41 ("gguf(documents): revert root re-point; migrate root folder back to Documents") squash-merged as fb61131, now remote HEAD — verified live (CANONICAL_PATH = "Documents/.Sovereign_GGUFs", CI green, MERGEABLE/CLEAN, branch pruned). Reverse migration built in: a root .Sovereign_GGUFs is detected and moved back to Documents with SHA-256-verified copies, models.json rebuilt by scan, collisions left in place and reported. Zero open PRs/issues.**

## Still needing the same reversal (not Atlas's lane)

- Recovery-for-All Wave 2 lane: was correcting SPEC D2 + #111 to root; needs to go back to Documents.
- StoryWeaver WO-004 draft: built with root throughout; needs Documents.
- SPEC.md D2: the global spec correction goes back to Documents (Recovery lane owns it).

## Atlas itself

No code to change — Atlas has no on-device GGUF usage (verified 21:17 CST; only hit is a rejected Nov Ollama experiment in tools/). Standing path for whenever Atlas adopts the shared store: `Documents/.Sovereign_GGUFs`.

## Note

`~/MEMORY.md` could not be updated with this correction: the file is 634,480 bytes, over its 20,000-byte budget, so edits are refused until it is reconciled. This file is the durable record in the meantime.

## Standing rule confirmation (7 Dec 2026 ~16:52 CST)
- Glenn confirmed the Documents path holds for EVERY repo: canonical shared GGUF folder for ALL Sovereign Android apps is Documents/.Sovereign_GGUFs (/storage/emulated/0/Documents/.Sovereign_GGUFs), reached via SAF — never the storage root.
- Standing rule for any NEW repo/project that loads GGUFs on-device: adopt the shared-store spec (~/workspace/shared-gguf-store/SPEC.md) + the Documents path from the start.
- The root location (/storage/emulated/0/.Sovereign_GGUFs) was reversed 6 Dec and is not to be re-proposed.
- Atlas: no GGUF code to re-point (verified 6 Dec); standing path if it ever adopts the shared store is Documents/.Sovereign_GGUFs.
