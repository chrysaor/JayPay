# 0068. A promotion pins each image by digest and lists the checks of the run that built it

## Release

0.9.0 (unreleased)

## Status

accepted

## Context

[#322](https://github.com/chrysaor/JayPay/issues/322) asks that a promotion be a PR in the environment repository of [#256](https://github.com/chrysaor/JayPay/issues/256) that changes the digest, and that the same digest move from staging to production. [#323](https://github.com/chrysaor/JayPay/issues/323) asks that the values of an environment name each JayPay image by digest, that the promotion PR list the checks that digest passed with links to the runs, and that a promotion without those checks be visible in the PR. The owner added on #323 that the digest to pin is the one of the image list, so that each node pulls the image of its own architecture.

Decision [0067](0067-staging-and-production-from-an-environment-repository.md) made the version of an environment `chartRevision` in `<env>/charts.yaml` and `image.tag` in `<env>/spring-service.yaml` and `<env>/frontend.yaml`. A tag can later name another image, and the eleven images have eleven digests, so one `image.tag` cannot carry them.

On 2026-11-30, `0.8.0-rc.2c97a3a` named an image list for `linux/amd64` and `linux/arm64` in each of the eleven repositories. The release run of its commit, 46371885082, ran the gate and the image scan in the `images` jobs, the smoke and the end to end test in `smoke / smoke`, and the image list in the job `release`, which `release.yml` now calls `candidate`.

## Options

The issues set the target. This PR chose where the digests live:

- A. `image.digest` in each workload file, `<env>/spring-service/<workload>.yaml`. A promotion changes eleven files that also hold other settings.
- B. `image.digests`, a map from workload to digest, next to `image.tag` in `<env>/spring-service.yaml` and `<env>/frontend.yaml`. A promotion changes the same three files as before.
- C. A file of its own, `<env>/images.yaml`. The ApplicationSet would have to pass it to the spring-service and frontend Applications only, because the other charts refuse an `image` map.

And what a PR without checks does: it is written anyway with what is missing at the top, because #323 asks that it be visible, not refused.

## Decision

Option B.

- The spring-service and frontend charts render `<registry>/jaypay-<release>:<tag>@<digest>` for an image the node pulls, and fail to render when `image.digests` has no digest for the release. With `pullPolicy: Never`, the images of `make k8s-up`, they render the tag alone as before and refuse a digest. The tag stays as the name a person reads and finds the release run by.
- `make deploy-staging FROM=<candidate> ENV_REPO_DIR=<clone>` reads the digest of the image list of every workload of `staging` from the registry before it writes anything, writes them with the tag, and sets `chartRevision` to the commit the candidate was built from, or to `CHART_REVISION`. `make promote-production ENV_REPO_DIR=<clone>` copies the chart revision, the tag and the digests of `staging` to `production`.
- Both write the PR body to `build/promotion/<env>.md`: the digests and platforms, and every step of the newest `release.yml` run of that commit that ran `make verify`, `make scan-images`, `make smoke`, `make e2e` or `make push-manifest`, with its result and link. A section `Not checked` comes first when that run is missing or failed, a check has no step or one that did not pass, the charts are not of the commit that built the images, or the tag now names another digest than the one promoted.
- The tool changes files only. A person commits, pushes and opens the PR, as the owner decided on #256.
- `make k8s-up` and `make k8s-smoke` refuse an environment of the repository in which a spring-service or frontend workload has no digest.

## What we gave up

- The PR body is what the tool wrote. The environment repository has no check of its own, so a digest changed by hand shows only in the diff, without a list of checks.
- The checks are those of the newest release run of the commit. A run that published the tag again would replace the image the PR names, and only the comparison with the registry says so.
- The charts of the 0.8.0 candidates cannot render a digest, so pinning them needs `CHART_REVISION` of a commit with this change, and the PR says those charts were not checked with those images.
- An environment repository that names images by tag only fails `make k8s-up` until it is promoted again with the tool.

## When to decide again

When CI moves the version, when the environment repository gets checks of its own, or when image signing is approved.

## Links

- Issue [#322](https://github.com/chrysaor/JayPay/issues/322)
- Issue [#323](https://github.com/chrysaor/JayPay/issues/323)
- Decision [0067](0067-staging-and-production-from-an-environment-repository.md)
