# REA pass-2 auto-copy — queued (Atlas)

- Authorized: Glenn, 2026-12-07 ~14:37 CST — global auto-copy ALL, scope §8
  (~/workspace/your_files/rea-decomp-scope-2026-12-07.md).
- Status: QUEUED — Atlas pass-2 report has not landed yet (coordinator dispatched
  12:49 CST; report to ~/workspace/your_files/atlas-engine-rea-pass-2-2026-12-07.md).
  Copy runs when the report lands.
- Ordering: differentiators first, GUI/UI/UX second.
- Guardrails: permissive (MIT/Apache/BSD) only, attribution + license notice kept
  with the copy; GPL/AGPL clean-room spec only, never paste source; proprietary
  (including decompiled) understanding-only — behavioral spec → fresh
  reimplementation only, never paste decompiled code.
- Each copy its own draft PR; NO merges — Glenn decides merges under the
  standing rule (CI green + MERGEABLE/CLEAN, mark drafts ready, squash-merge,
  prune only after confirmed merge).
- Atlas has no per-repo gate in scope §8 (CI exists; merges allowed under the
  standing rule once Glenn approves).

## Merge posture update (7 Dec 2026 ~17:17 CST)
- Glenn's standing order: ALL green PRs auto-merge + auto-prune (CI green on
  the head + MERGEABLE/CLEAN; mark drafts ready first; squash-merge; prune
  only after confirmed merge, as a separate step; red stays open).
- This lifts the "no merges" guardrail for REA copy PRs: a green copy PR
  merges under this order — no per-PR approval card needed.
- Applied 7 Dec ~17:20 CST: PR #28 merged (896dd7bd) + branch auto-deleted;
  REPO_STATE refresh PR #57 merged (1a63b173) + branch auto-deleted. Zero
  open PRs. Main CI on 896dd7bd: success (run 47944312170).

## BLOCKED on license (7 Dec 2026 ~17:36 CST)
- Pass 2 landed (report ~/workspace/your_files/atlas-engine-rea-pass-2-2026-12-07.md,
  339 lines, 110 KB). Copy ledger: copied 0, rewritten 0, ideas-only 12/12.
- Atlas has NO repo-level LICENSE file — verified live (contents/LICENSE 404,
  license endpoint 404; only in-tree license is the Meshtastic protobuf
  LICENSE-GPL-3.0.txt). Atlas is all-rights-reserved by default.
- Consequence: auto-copy does NOT run for Atlas until Glenn names a repo
  license. Even permissive (Apache/MIT) patterns stay ideas-only + clean-room
  rewrite until then. Same shape as the TCS gate in scope §8.
- Awaiting: Glenn's license call for Atlas.
