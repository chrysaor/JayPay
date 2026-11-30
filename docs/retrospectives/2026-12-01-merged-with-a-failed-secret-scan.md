# A PR was merged while its secret scan had failed

## What happened

[#362](https://github.com/chrysaor/JayPay/pull/362) was merged into `develop` with the check GitGuardian Security Checks failed. Nine checks had passed and one had failed. It was found one command later, when the result of the checks was read after the merge. No secret was exposed: the finding is a made-up value in a test.

## Cause

`scripts/test_k8s_environment_repository.py` assigned a literal to a name that reads like a key, to prove that the content of the deploy key is never printed. GitGuardian reports a literal under such a name whatever its value.

## Why the checks missed it

- The scan did not miss it. The merge did not wait for it: the command printed the count of the checks and ran `gh pr merge` whatever the count said. `develop` requires no check to pass.
- The review of the diff looked at how `scripts/k8s.sh` handles the key and did not read the test for such a literal.
- `make verify` and gitleaks pass with the literal. Only GitGuardian reports it.

## Fix

The test writes a generated value under a name that does not read like a secret. This PR.

## What changed so it is caught next time

- `CLAUDE.md`, step 7 of the workflow: the merge command is `gh pr checks <pr> --watch && gh pr merge <pr> --merge --delete-branch`, and `gh pr checks` exits non-zero when a check failed.
- `CLAUDE.md`, code rules: a name that reads like a secret never gets a literal, not even a fake one in a test.
