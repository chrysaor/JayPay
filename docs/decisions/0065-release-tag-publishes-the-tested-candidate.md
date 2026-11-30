# 0065. A release tag publishes the candidate of the release branch head it merges, and builds nothing

## Release

0.9.0 (unreleased)

## Status

accepted

## Context

[#322](https://github.com/chrysaor/JayPay/issues/322): `release.yml` built the images on a push to `release/**` and built them again on the `v*` tag, so what was tested and what was published were two builds. In the registry, `jaypay-membership-service:0.8.0-rc.e75099a` is `sha256:3a9e7e3ec04150425d3587e9fd70286a88487226ca88707afad287c30ba3e174` and `jaypay-membership-service:v0.8.0` is `sha256:646cbf05fd8120b716aa5baaa846bd50358255fb4a671e100d5bbe95c7a01b98`.

A candidate is named `X.Y.Z-rc.<sha>` after the commit of the release branch it was built from. The tag goes on the merge commit of the release PR into `master` ([0004](0004-branch-flow-and-owner-confirmed-releases.md)), whose sha is not that commit's. Every tag from `v0.1.0` to `v0.8.0` is such a merge, its second parent holds the same tree, and none of those release branches exists any more.

## Options

The issue sets the target. The PR weighed three ways to find the candidate a tag publishes:

- The second parent of the tagged merge commit, or the tagged commit itself when it has one parent, and only when its tree equals the tag's.
- A commit of `release/X.Y.Z` with the tree of the tag. The branch is gone once its PR is merged with `--delete-branch`.
- The newest candidate of `X.Y.Z` in the registry. It is not tied to what the tag holds.

## Decision

The owner decided on 2026-11-30 that a candidate is built once and the tag publishes the digest that was tested, option B of decision 2 of the report on the deployment pipeline. The PR took the first option for the rule.

- `scripts/release_candidate.py resolve` gives a tag the candidate of the second parent of its merge commit, or of the tag commit itself when it has one parent. It fails when the tag is not on `master` or its tree differs from that commit's, which means `master` holds a change no candidate was built with.
- `make promote FROM=<candidate> TAG=vX.Y.Z` reads the digest of the candidate of every image before it tags any, fails when one is missing, gives `vX.Y.Z` to that digest with `docker buildx imagetools create`, and fails when the tag reads back another digest.
- The tag runs neither the smoke, nor `make verify`, nor the image scan. Those ran on the candidate, which `release.yml` publishes only after they pass. This narrows [0032](0032-smoke-in-ci-on-pushes-not-pull-requests.md), whose smoke ran on the tag too.

## What we gave up

- A release PR merged by squash or rebase has no candidate under the tagged sha, and the tag fails. So does a hotfix merged into `master` without a release branch, because only `release/**` builds candidates. A hotfix therefore goes through a `release/X.Y.Z` cut from `master`.
- A finding published between the candidate and the tag is not caught by the release. The image is the one that was scanned.
- That `imagetools create` keeps the digest of a single source is checked only when the tag reads it back, on the first release that runs it.

## When to decide again

When [#256](https://github.com/chrysaor/JayPay/issues/256) brings the environment repository, where the rest of #322 promotes the same digest by a PR, or when the release PRs are no longer merged with a merge commit.

## Links

- Issue [#322](https://github.com/chrysaor/JayPay/issues/322)
