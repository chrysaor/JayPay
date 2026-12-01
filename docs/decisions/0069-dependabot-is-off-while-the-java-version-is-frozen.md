# 0069. Dependabot is off while the Java version is frozen

## Release

0.9.0

## Status

accepted

## Context

After 0.9.0 the owner froze the Java version and moved development to the Rust repository, and decided that the two are not developed side by side. Dependabot kept opening weekly update PRs into `develop`, and decision [0008](0008-dependabot-merges-patch-and-minor.md) merged the patch and minor ones by themselves, so `develop` kept changing with no release planned to carry the changes. On 2026-12-01 the owner asked to turn Dependabot off ([#373](https://github.com/chrysaor/JayPay/issues/373)).

## Options

- Keep Dependabot and its auto-merge as they are.
- Turn Dependabot off.

## Decision

`.github/dependabot.yml` and `.github/workflows/dependabot-auto-merge.yml` are removed, Dependabot security update PRs are turned off in the repository settings, and the open Dependabot PRs are closed. Dependabot alerts stay on. The change went to `master` after the release of 0.9.0 without a new version, because Dependabot reads its configuration from the default branch and no application code changes.

## What we gave up

- Nothing proposes a dependency update any more. A vulnerable dependency shows up as a Dependabot alert, in the dependency review of a PR and in the weekly Trivy scan, and somebody has to act on it by hand.
- The pinned image digests and action versions stay as they were at 0.9.0.

## When to decide again

When the Java version is developed again or gets another release.

## Links

- Issue [#373](https://github.com/chrysaor/JayPay/issues/373)
- Decision [0008](0008-dependabot-merges-patch-and-minor.md)
