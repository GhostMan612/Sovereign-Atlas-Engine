# Work order — P27: Run independent-publisher tests in CI

- **Repo:** GhostMan612/Sovereign-Atlas-Engine, head `ec1b005` (main)
- **Audit:** `~/workspace/your_files/sovereign-atlas-adversarial-audit-2026-12-04.md`
- **Plan:** P27 — `ci(publisher): run independent-publisher tests in CI`
- **Status:** SPEC ONLY. Fully Glenn-applies (workflow). Read-only spec; no repo changes made by this spec.

## 1. Finding

| ID | Severity | Title |
|----|----------|-------|
| D6 | **Major** | `independent-publisher/` tests have no CI coverage and are not runnable from the repo root |

### Re-verified evidence (head `ec1b005`, local clone — all lines confirmed 6 Dec 2026)

- No CI job touches `independent-publisher/` (grep-verified: no `independent-publisher` in
  `.github/workflows/atlas-ci-safe.yml`). The workflow's only Python step is
  `python3 -B -m unittest discover -s tools/a4/tests -v` (`atlas-ci-safe.yml:53`).
- `independent-publisher/` contents (verified): `README.md`, `atlas_publisher/` (package),
  `pyproject.toml`, `tests/` containing exactly three test files: `test_gate.py`,
  `test_handoff.py`, `test_provenance.py`.
- `independent-publisher/pyproject.toml:9`: `dependencies = ["cryptography>=45,<47"]`.
- `independent-publisher/README.md:15`: "The declared dependency is `cryptography>=45,<47`. Run
  tests from this directory on a native Linux filesystem in an isolated environment with that
  dependency installed: `python -m unittest discover -s tests -v`. No test authorizes a release."
- The audit's environmental verification (Track D ran it on this VM): from the repo root the suite
  fails 3/3 with `ModuleNotFoundError: No module named 'atlas_publisher'` (tests assume CWD /
  `PYTHONPATH` = `independent-publisher/`) and `No module named 'cryptography'` (not installed
  here; no venv exists). **This is environmental, recorded as D6, not a code verdict** — the tests
  themselves are not accused of failing. `SESSION_HANDOFF.md:81` records 23/23 passing on
  2026-11-15 in an isolated Linux verifier — but nothing re-verifies that on any later commit.
- `independent-publisher/README.md:9` documents the gate CLI's honest limits (review-only check,
  always exits 2, no trust root) — the suite under test is the publisher's verification logic,
  and its passing is what P27 protects.

### Drift / corrections vs the audit

- **None on the finding itself.** All cited lines/paths match `ec1b005` exactly.
- Clarification: "fails 3/3" in the audit means the three test *files* error on import in the
  wrong-CWD/no-dependency environment — not that three test *cases* fail. The suite is 23 tests
  (per `SESSION_HANDOFF.md:81`), all blocked on the same two environmental causes.

## 2. Acceptance criteria (copied verbatim from the audit plan table, P27)

> New CI job installing `cryptography>=45,<47` and running the suite from `independent-publisher/`;
> pin the dependency. Acceptance: publisher suite green on every PR touching `independent-publisher/`
> (and on main). **Glenn-applies.**

## 3. Decision needed

**None.** P27 has no G-decision attached.

**What can be done before the workflow patch lands (i.e. now, on the laptop or this VM):**

- Reproduce the green suite locally the way CI will run it: create a venv (or use the
  system Python), `pip install "cryptography>=45,<47"`, `cd independent-publisher`, and run
  `python -m unittest discover -s tests -v`. Confirm 23/23 pass on `ec1b005`. If any test fails
  (not errors on import — actual failures), that is a P27 finding to report, not a CI problem.
  Note: this VM currently has no `cryptography` installed and no venv — installing it for a
  read-only verification run is acceptable local tooling, not a repo change.
- Confirm the exact Python version the CI job should use (the A4 step runs bare `python3` on
  `ubuntu-latest`; the publisher job should pin the same way — see Section 5).

## 4. Constraints

- **Fully Glenn-applies (workflow).** This VM's GitHub token 404s on `.github/workflows/*`
  (verified 30 Nov 2026). The new job needs Glenn's browser or a token with workflow scope. The
  spec gives Glenn exact patch text; the implementer must NOT attempt to push workflow changes
  from this VM.
- **No Java/Android SDK on this VM** — irrelevant to this plan (pure Python), but the laptop
  pre-proof in Section 3 can run on this VM too (Python only). Do not attempt any Gradle build here.
- **Run from `independent-publisher/`, not the repo root.** The tests import `atlas_publisher` as
  a top-level package; running from the root errors on import (the exact D6 symptom). The job must
  set `working-directory: independent-publisher` (or `cd` there) — this is the most likely way to
  get the job wrong.
- **Pin the dependency.** `cryptography>=45,<47` per `pyproject.toml:9`. Do not install unpinned
  `cryptography` (latest could break the suite silently later) and do not install it from a
  different bound than the repo declares.
- **Do not merge publisher changes without it green** (audit). The job must run on every PR that
  touches `independent-publisher/` — the workflow's existing `pull_request:` trigger (no paths
  filter) already covers this; do not add a paths filter that would narrow it.
- **Release hold:** main is frozen by ruleset 27326190. Open a **draft PR**; Glenn is sole merge
  authority. (This PR's only repo change, if any, is none — the job is a workflow change, so the
  "PR" here is Glenn applying the patch; if a draft PR is used as the vehicle, it contains only
  the workflow file.)
- **No test authorizes a release** (`README.md:15`). The job is a regression guard, not a trust
  root. Do not present its green run as publisher authorization.

### Laptop / local pre-proof (exact commands)

```bash
python3 -m venv /tmp/publisher-venv   # or any local venv path; do NOT commit a venv
source /tmp/publisher-venv/bin/activate
pip install "cryptography>=45,<47"
cd independent-publisher
python -m unittest discover -s tests -v
# Expected: 23 tests, all passing (per SESSION_HANDOFF.md:81, 2026-11-15 baseline).
```

If the count differs from 23, record the actual count and the names of any failing tests — do not
assume the baseline still holds.

## 5. Implementation checklist

### Pre-work (implementer — no workflow change yet)

1. [ ] Local pre-proof (Section 4): install `cryptography>=45,<47` in a venv, run the suite from
      `independent-publisher/`, confirm 23/23 pass on `ec1b005`. Record the Python version used.
2. [ ] If any test fails (real failure, not import error), stop and report it with the test name
      and failure text — that is a code finding, and the CI job must not be written to hide it.

### Workflow half (Glenn-applies — exact patch text)

3. [ ] Glenn (browser, or a token with workflow scope) adds a new job to
      `.github/workflows/atlas-ci-safe.yml` — suggested shape (adapt to the file's existing style;
      the existing jobs are `verify` and `sdk-consumer-maven`, both `runs-on: ubuntu-latest`,
      `permissions: contents: read`):

```yaml
  independent-publisher:
    runs-on: ubuntu-latest
    timeout-minutes: 15
    permissions:
      contents: read
    steps:
      - uses: actions/checkout@fbc6f3992d24b796d5a048ff273f7fcc4a7b6c09
        with:
          persist-credentials: false
      - name: Install publisher dependency
        run: python3 -m pip install "cryptography>=45,<47"
      - name: Run independent-publisher tests
        working-directory: independent-publisher
        run: python -m unittest discover -s tests -v
```

      Notes on the patch text:
      - The `checkout` action SHA above is copied from the existing workflow
        (`atlas-ci-safe.yml:16`) — verify it is still the pinned version in the file at apply
        time; do not introduce an unpinned or differently-pinned action.
      - `working-directory: independent-publisher` is load-bearing — without it the suite errors
        on import (D6's exact symptom). Do not "simplify" it away.
      - The `pip install` bound must match `pyproject.toml:9` exactly (`cryptography>=45,<47`).
        If `pyproject.toml` changes the bound later, this job must change with it — note that in
        the PR body.
      - No `setup-python` step is specified: the A4 step in the same workflow runs bare `python3`
        on `ubuntu-latest` without one. If the implementer's pre-proof (step 1) shows the system
        Python cannot install `cryptography>=45,<47` (e.g. externally-managed environment), add
        the minimal fix (venv or `setup-python`) and record why — do not leave a known-broken job.
4. [ ] After Glenn applies the patch, CI runs. Confirm the new job is green on the PR and on main
      (push trigger). Confirm it also runs — and is green — on a PR that touches
      `independent-publisher/` (the `pull_request:` trigger already covers this; verify by
      inspection of the run, not by assumption).

## 6. What "done" looks like

- A dedicated `independent-publisher` CI job exists, installs `cryptography>=45,<47`, and runs the
  suite from `independent-publisher/` — green on every PR and on main.
- The suite passes 23/23 (or the actual current count, recorded honestly if it differs).
- No publisher change can land without this job green (it runs on all PRs via the existing
  `pull_request:` trigger).
- The job's green run is not presented as release authorization anywhere (README's "No test
  authorizes a release" still holds).
- Draft PR / applied patch in place, unmerged to main by anyone but Glenn (main is frozen).
