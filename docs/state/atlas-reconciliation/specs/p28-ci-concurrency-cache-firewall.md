# Work order — P28: Concurrency cancel-in-progress + Gradle cache + firewall step

- **Repo:** GhostMan612/Sovereign-Atlas-Engine, head `ec1b005` (main)
- **Audit:** `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`
- **Plan:** P28 — `chore(ci): concurrency cancel-in-progress + Gradle cache + firewall step`
- **Status:** SPEC ONLY. Fully Glenn-applies (workflow + one test-file rename). Read-only spec; no repo changes made by this spec.

## 1. Finding

| ID | Severity | Title |
|----|----------|-------|
| D11 | **Major** | No `concurrency`/cancel-in-progress, no Gradle cache; every CI run is cold |
| D12 | **Major** | The workflow firewall is enforced only indirectly, via a unit test, never as a workflow step |

### Re-verified evidence (head `ec1b005`, local clone — all lines confirmed 6 Dec 2026)

**D11:**
- `.github/workflows/atlas-ci-safe.yml` has **no** `concurrency` block (grep-verified 6 Dec 2026).
- No `actions/cache` and no `actions/setup-gradle` caching anywhere in the workflow (grep-verified).
- Unit tests pass `--no-build-cache --rerun-tasks` (`atlas-ci-safe.yml:45–48`) and the
  Maven-consumer job repeats `--no-build-cache` (`:97`, `:158`).
- Handbook (Git/CI-CD Pack 2, per audit): "`concurrency: cancel-in-progress: true` is the single
  highest-value adoption" and built-in Gradle caching instead of hand-rolled keys. (Handbook
  caveat, also per audit: single-OS by design under the 2,000 min/month cap — Atlas is already
  ubuntu-only, correctly.)

**D12:**
- `tools/a4/workflow_release_firewall.py` is **never invoked by the workflow** (grep-verified:
  no `workflow_release_firewall` in `atlas-ci-safe.yml`).
- Its only enforcement is `test_current_repository_matches_recorded_diagnostic_baseline` in
  `tools/a4/tests/test_workflow_release_firewall.py:88–90`, which runs inside the A4 unittest step
  (`atlas-ci-safe.yml:53`). If that test is ever dropped, workflow drift goes undetected.
- **Baseline digest re-verified 6 Dec 2026:** recomputed SHA-256 (CRLF-normalized) of
  `.github/workflows/atlas-ci-safe.yml` is
  `01b86d0de4b38db0410efb3554b100c515cadc893d2703932aab8c93ef30f8da` — exactly the `BASELINE`
  recorded in `tools/a4/workflow_release_firewall.py:15`. The mechanism works; it is the
  enforcement point that is missing.
- The A4 suite passes 12/12 on this VM (audit-verified; the firewall test file's own tests are
  part of that suite).
- **Cosmetic drift:** the test fixtures still use the filename `atlas.yaml`
  (`test_workflow_release_firewall.py:44–45,49,62,70,74`) while the real baseline is
  `atlas-ci-safe.yml` — confusing to the next reader. The audit also notes `atlas.yaml` was
  deleted in `90c4ca1` and `ReleasePipelineContractTest.kt:99` correctly asserts the old file
  does not exist.

### Drift / corrections vs the audit

- **None on the findings.** All cited lines match `ec1b005` exactly; the firewall baseline digest
  was independently recomputed (not just trusted from the audit) and matches.
- Addition: the exact fixture line numbers above (44–45, 49, 62, 70, 74) — the audit cited only
  `:44–45`.

## 2. Acceptance criteria (copied verbatim from the audit plan table, P28)

> Add `concurrency` group with `cancel-in-progress: true`; add `actions/setup-gradle` caching
> (keep `--no-build-cache --rerun-tasks` only where determinism is wanted); add a dedicated step
> invoking `tools/a4/workflow_release_firewall.py --root .`; rename `atlas.yaml` fixtures in
> `test_workflow_release_firewall.py` to `atlas-ci-safe.yml`. Acceptance: concurrent main pushes
> cancel superseded runs; firewall fails the run directly on workflow drift. **Glenn-applies.**

## 3. Decision needed

**None.** P28 has no G-decision attached.

**What can be done before the workflow patch lands (i.e. now):**

- The **test-file rename** (fixtures `atlas.yaml` → `atlas-ci-safe.yml`) is a normal code change
  that does **not** need workflow scope and can be built and PR'd from this VM's side by the
  implementer — it is the one P28 item that is not Glenn-applies. Do it first, verify the A4
  suite still passes 12/12, and keep it as its own commit in the P28 PR so the workflow half
  and the test half are separately reviewable.
- Draft the exact workflow patch (Section 5). Verify the `concurrency` group syntax and the
  `setup-gradle` usage against the pinned action versions already in the file.
- **Do not** apply the workflow change from this VM under any circumstances.

## 4. Constraints

- **Fully Glenn-applies (workflow half).** This VM's GitHub token 404s on `.github/workflows/*`
  (verified 30 Nov 2026). The `concurrency` block, `setup-gradle` caching, and firewall step
  need Glenn's browser or a token with workflow scope. The spec gives Glenn exact patch text; the
  implementer must NOT attempt to push workflow changes from this VM.
- **No Java/Android SDK on this VM** — do not attempt any Gradle build here. The caching change
  is verified by CI run times, not by a local build.
- **Keep `--no-build-cache --rerun-tasks` only where determinism is wanted.** The audit's
  instruction is explicit: the diagnostic unit-test step (`atlas-ci-safe.yml:45–48`) may keep
  those flags if determinism is wanted there. Do not strip them blindly from every step, and do
  not keep them everywhere "just in case" — each step's flags must be a deliberate choice recorded
  in the PR body. (The Maven-consumer job's `--no-build-cache` at `:97` and `:158` is part of the
  same decision.)
- **The firewall step must fail the run directly on drift.** It runs
  `python3 tools/a4/workflow_release_firewall.py --root .` as a standalone step (not inside the
  A4 unittest step), so a dropped firewall test cannot silently remove enforcement. The step must
  run on every PR and every main push — i.e. in the `verify` job, which the existing triggers
  already cover. Do not gate it behind a paths filter.
- **Concurrency group must not cancel in-flight PR runs it should not.** The audit's prescribed
  group is `${{ github.workflow }}-${{ github.ref }}` — per-ref, so a PR's runs cancel only
  that PR's superseded runs, and main's runs cancel only main's. Do not use a single global group
  (that would cancel a PR run when main pushes).
- **The firewall baseline must be updated in the same change as any intentional workflow edit.**
  The firewall compares the workflow against the pinned digest; if this PR itself changes the
  workflow (it does), the `BASELINE` in `tools/a4/workflow_release_firewall.py:15` must be
  recomputed and updated in the same PR, or the new firewall step fails on its first run. The
  recompute command is `python3 -c` with CRLF normalization (see Section 5, step 3). This is the
  easiest way to get P28 wrong — do not forget it.
- **Release hold:** main is frozen by ruleset 27326190. Open a **draft PR**; Glenn is sole merge
  authority.

### Laptop host gate (exact commands — from `~/workspace/custom-skills/android_gradle_host_gate/SKILL.md`)

The workflow half has no Gradle code of its own; the test-rename half is pure Python and is
verified by the A4 suite on this VM. The laptop gate is recorded here for completeness (the
implementer runs it if they touch anything Gradle-adjacent; the P28 PR should not need it):

```powershell
cd apps/atlas-android
.\gradlew.bat :atlas-sdk:test :sdk-consumer:test :app:testPlayDebugUnitTest :app:testEnterpriseDebugUnitTest --console=plain --continue --stacktrace --rerun-tasks --no-build-cache
```

**A4 suite verification (this VM, for the test-rename half):**

```bash
python3 -B -m unittest discover -s tools/a4/tests -v
# Expected: 12/12 pass (audit baseline on this VM).
```

## 5. Implementation checklist

### Test-rename half (implementer — no workflow scope needed)

1. [ ] In `tools/a4/tests/test_workflow_release_firewall.py`, rename every `atlas.yaml` fixture
      to `atlas-ci-safe.yml`: lines 44–45 (baseline dict + file write), 49 (CRLF test), 62
      (addition test), 70 (unlink test), 74 (path assignment). Do not change the test logic,
      the fixture contents, or the `BASELINE` digest — only the filename.
2. [ ] Run the A4 suite on this VM (`python3 -B -m unittest discover -s tools/a4/tests -v`).
      Confirm 12/12 pass, including `test_current_repository_matches_recorded_diagnostic_baseline`
      (`:88–90`) — which must still pass because the *real* workflow file is unchanged by a
      fixture rename.
3. [ ] Keep the rename as its own commit in the P28 PR.

### Workflow half (Glenn-applies — exact patch text)

4. [ ] Glenn (browser, or a token with workflow scope) applies these three changes to
      `.github/workflows/atlas-ci-safe.yml`:

**a) Concurrency block** — top level, after `permissions:` (file lines 1–9):

```yaml
concurrency:
  group: ${{ github.workflow }}-${{ github.ref }}
  cancel-in-progress: true
```

**b) Gradle caching** — add `actions/setup-gradle` (pinned to a full 40-char SHA, matching the
file's existing pinning discipline — verify the current pinned version at apply time; do not
introduce a floating version) to each job that runs Gradle (`verify` and `sdk-consumer-maven`),
after the `setup-java` step. Decide per step whether `--no-build-cache --rerun-tasks` stays
(the diagnostic unit-test step may keep it; see Section 4) and record the decision in the PR body.

**c) Firewall step** — in the `verify` job, after the "Test A4 candidate checks" step (`:53`):

```yaml
      - name: Enforce workflow release firewall
        run: python3 tools/a4/workflow_release_firewall.py --root .
```

5. [ ] **Update the firewall `BASELINE` in the same PR.** After the workflow edits above are
      final, recompute the digest and update `tools/a4/workflow_release_firewall.py:15`:

```bash
python3 -c "
import hashlib
raw = open('.github/workflows/atlas-ci-safe.yml','rb').read()
print(hashlib.sha256(raw.replace(b'\r\n', b'\n')).hexdigest())
"
```

      The current baseline (pre-P28) is `01b86d0de4b38db0410efb3554b100c515cadc893d2703932aab8c93ef30f8da`
      (recomputed 6 Dec 2026). The new value must be the digest of the *edited* workflow.
      If the firewall step and the baseline update land in different commits, the intermediate
      state fails CI — land them together.
6. [ ] After Glenn applies the patch, CI runs on the PR. Confirm:
      - The firewall step is green (baseline matches the edited workflow).
      - The A4 unittest step is still green (12/12, with renamed fixtures).
      - Both Gradle jobs are green with caching enabled.
      - **Concurrency proof:** push twice in quick succession to the PR branch (or to main, if
        Glenn approves the test) and confirm the first run is cancelled and the second completes.
        If that live test is not run, record that the cancel-in-progress behavior is
        config-verified only, not live-proven.

## 6. What "done" looks like

- `concurrency: { group: ${{ github.workflow }}-${{ github.ref }}, cancel-in-progress: true }`
  is in the workflow; concurrent pushes cancel superseded runs (live-proven, or honestly
  recorded as config-only).
- `actions/setup-gradle` caching is enabled in the Gradle jobs; `--no-build-cache --rerun-tasks`
  remains only where the PR body says determinism is wanted.
- A dedicated firewall step runs `python3 tools/a4/workflow_release_firewall.py --root .` on every
  run and fails the run directly on workflow drift (baseline updated to match the edited workflow).
- `test_workflow_release_firewall.py` has zero `atlas.yaml` fixtures; A4 suite passes 12/12.
- Unit suites still green; no other workflow behavior changed (triggers, permissions, action pins
  untouched except the deliberate `setup-gradle` addition).
- Draft PR open, unmerged (merge is Glenn's call; main is frozen).
