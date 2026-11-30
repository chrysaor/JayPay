# CLAUDE.md

Rules for agents working in this repository. Every command runs from the repository root through `make`. Run `make` with no target to list them.

## Layout

| Area | Path | Commands |
| --- | --- | --- |
| Backend, Gradle 9, Java 25, Spring Boot 4 | `backend/` | `make build`, `make test`, `make images`, `make lock`, `make contract` |
| Frontend, React, Vite, npm workspaces `apps/web`, `apps/admin`, `packages/*` | `frontend/` | `make build`, `make test`, `make images` |
| Local stack, Docker Compose | `infra/docker/` | `make images`, `make up`, `make smoke`, `make down` |
| AWS, Terraform | `infra/terraform/` | `make verify STEPS=terraform`, see `infra/terraform/README.md` |
| Kubernetes, Helm charts and values per environment | `deploy/` | `make verify STEPS=charts`, see `deploy/README.md` |

Docker must be running. Backend tests start PostgreSQL through Testcontainers, and terraform, actionlint, helm, kubeconform, trivy and gitleaks run from images pinned by digest.

## The gate

`make verify` runs the `CHANGELOG.md` format check, the endpoint contract diff, the check that no released migration changed, the check of `docs/diagrams/`, `docs/services.md` and the README Service table against their sources, the English-only check, the unit tests of `scripts/`, terraform fmt and validate, actionlint, the Helm lint and render of every workload with the Kubernetes schema check and the comparison with `compose.yaml`, the frontend lint, tests and build, and the backend build with tests. It exits non-zero when any step fails and prints `FAILED: <steps>`. `make verify STEPS="contract backend"` runs a subset. CI calls the same target. On a push to `develop`, `.github/workflows/smoke.yml` also runs `make images`, `make up`, `make smoke` and `make down`, and `release.yml` calls it on a push to `release/*` and publishes a release candidate only after it passes. It does not run on pull requests.

Do not report work as done until `make verify` passes. On a PR into `develop`, CI runs the `changelog` step with `CHANGELOG_BASE=origin/develop`, which fails unless the branch adds a line to Unreleased in `CHANGELOG.md` or a commit message ends with the trailer `Changelog: none`. Run `CHANGELOG_BASE=origin/develop make verify STEPS=changelog` before you push. Changed an HTTP endpoint, or a field of its request or response, on purpose? Run `make contract` and commit `docs/api-contract.md`. Changed a workload's environment or `mem_limit` in `infra/docker/compose.yaml`? Change `deploy/envs/development` the same way. Added a workload or changed a memory limit? Run `make k8s-up` and `make k8s-smoke` before the merge, because a container over its limit swaps on Compose and is killed on Kubernetes. Changed a port, a memory limit, a call between workloads, a Kafka topic or an Axon handler? Run `make diagrams` and update `docs/services.md`.

## Workflow

`master` holds released code. `develop` is the integration branch.

1. Start from an issue. Ask for one if the task has none. Give every new issue at least one label, `bug`, `enhancement`, `documentation`, `test`, `security`, `infra`, `architecture` or `needs-decision`, and the milestone of the release it targets. Add it to the JayPay project and keep its Status current: Backlog without a milestone or while it waits for a decision, Ready, In Progress when work starts, Review when the PR is open, Verify while it is checked on a running stack, Done after the merge.
2. Branch from `develop` as `feature/<issue>-<short-name>`, for example `feature/40-workflow-release`.
3. Write the failing test first, then the code that makes it pass. Run a new test at least five times before you push when it waits on a processor, Kafka, a scheduler or polling.
4. Add a line to Unreleased in `CHANGELOG.md` that says what changed for a user or an operator, ending with the PR or issue link. Use the `Changelog: none` trailer only for a change nobody outside the repository notices, such as a typo, a CI internal or a test. The format is in `CONTRIBUTING.md`.
5. Run `make verify`.
6. Open the PR against `develop`. Fill in `.github/pull_request_template.md` and link the issue with `Closes #<issue>`.
7. Once every check of the PR passes, merge it into `develop` yourself with `gh pr checks <pr> --watch && gh pr merge <pr> --merge --delete-branch`, so that a failed check stops the merge, then delete the local branch and its worktree. A branch whose PR is merged does not stay, on GitHub or in the checkout.
8. Close the issue right after the merge. `Closes` only fires on `master`, so an issue merged into `develop` stays open until you close it. When a PR is replaced by another, close it and delete its branch.
9. When a PR fixes a bug that reached `develop`, that `make verify` missed, or that took more than one attempt, add a retrospective to `docs/retrospectives/` in the same PR. The format is in `docs/retrospectives/README.md`.
10. When a PR makes a decision, such as picking one of the options an issue names, adding or removing a component, or changing a rule, add a record to `docs/decisions/` in the same PR. Its Release section names the release it goes into, `X.Y.Z (unreleased)` while it is only on `develop`. Record only reasons that the issue, the PR or the owner gave. The format is in `docs/decisions/README.md`.

Never push to `master` or `develop` directly. Every change reaches them through a PR.

Merging into `master` and creating a `vX.Y.Z` tag need the user's explicit confirmation in the conversation, every time. `master` requires a PR but no approval, so nothing else stops you. Without that confirmation, do not merge into `master` and do not tag.

- Release: `make release-branch VERSION=X.Y.Z` cuts `release/X.Y.Z` from `develop` with one commit that sets the version and turns Unreleased in `CHANGELOG.md` into `## [X.Y.Z] - <today>`. It fails when Unreleased is empty. Each push to it builds, scans and publishes `X.Y.Z-rc.<sha>` images. On the release branch, add the section `## X.Y.Z (<today>)` to `docs/news.md` above the newest release, because `develop` has none, write it like the sections below it, update its In progress table, and drop `(unreleased)` from its decision records and from the index in `docs/decisions/README.md`. `make release-branch` does not touch these files. Open the release PR into `master`. After the user confirms, merge it and tag the merge commit `vX.Y.Z`, which gives `vX.Y.Z` to the digests of the candidate built from the head of the release branch, without building again, and publishes the GitHub Release with that changelog section as its notes. The tag fails when that candidate is missing or the merge commit holds a change it was not built with, see decision 0065. Then merge the release branch back into `develop`.
- Hotfix: cut `release/X.Y.Z` from `master`, set the version and the `CHANGELOG.md` section in it by hand, because `make release-branch` starts from `develop`, and bring the fix in through a PR from `hotfix/<issue>-<short-name>` into that branch. From there it is a release: each push builds a candidate, the PR into `master` and the tag need the same confirmation, and the branch merges back into `develop`. A tag on a commit that no release branch built fails, because the tag publishes a candidate and builds nothing.

## Code rules

- No comments in code or config. Names and tests carry the meaning.
- SOLID, applied with judgment. An interface with one implementation that is not a boundary, and a layer that only passes calls through, are anti-patterns. Delete them.
- Hexagonal dependency direction inside each service: `domain` ← `application` ← `adapter`. `domain` imports neither of the others. `application` talks to the outside only through its `port.in` and `port.out` interfaces.
- A schema change only goes forward, and the previous release must run on the schema a release leaves. Nothing reverts a change in a database: a failed release is answered by running the previous application version on the schema as it is, and a wrong change by a new change. Adding a column or a table is safe. Dropping or renaming a column, narrowing a type or adding NOT NULL to a column that exists is split over releases: add in one, remove in a later one. See `CONTRIBUTING.md` and decision 0041.
- Secrets come from environment variables only. Never commit them, never give them defaults. Local values live in `infra/docker/.env`, which git ignores. A name that reads like a secret, such as key, password, secret or token, never gets a literal, not even a fake one in a test, because GitGuardian fails the PR. Generate the value.

## Dependencies

- Backend versions live in one place, `backend/gradle/libs.versions.toml`. Build scripts and convention plugins in `backend/build-logic/` read the catalog and never hard-code a version.
- After changing the catalog or any `package.json` under `frontend/`, run `make lock` and commit every changed `gradle.lockfile` and `package-lock.json`.

## Language

Code, commit messages, PR descriptions and docs in this repository are written in English.
