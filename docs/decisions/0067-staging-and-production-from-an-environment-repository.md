# 0067. Staging and production run the charts and values that a private environment repository pins

## Release

0.9.0 (unreleased)

## Status

accepted

## Context

[#256](https://github.com/chrysaor/JayPay/issues/256): Argo CD on the local cluster read every environment from a local mirror of the working tree, and the images were loaded into the node, so a merge changed nothing in the cluster until `make k8s-up` ran again. The issue asks for a private environment repository that Argo CD reads from GitHub, with the charts from this repository and the images from the registry a release publishes to, where a commit that changes an image tag deploys that version and its revert rolls it back. [#324](https://github.com/chrysaor/JayPay/issues/324) runs `development`, `staging` and `production` as three namespaces of the local cluster.

On 2026-11-30, every image of the eleven workloads was published for `linux/amd64` and `linux/arm64` under `v0.8.0`, `0.8.0-rc.e75099a` and `0.8.0-rc.2c97a3a`. The charts of `v0.8.0` render the environment `local` in the namespace `jaypay`, and their `network-policy` schema refuses a caller in another namespace such as `platform/prometheus`, which every environment of #324 needs. The backend code is the same at `v0.8.0` and at `develop` after #324, apart from the JVM options in `backend/Dockerfile`.

## Options

The owner chose these on 2026-11-29 and 2026-11-30:

- Three stages, `development`, `staging` and `production`, without a preprod stage. `development` is `develop` as it is today. `staging` and `production` are directories of the environment repository, not branches, and the branches of this repository stay as they are.
- A person moves a version with a pull request in the environment repository. CI doing it comes later.
- Two sources in each Application, the chart from this repository and the values from the environment repository as `$values`, over a private copy of this repository.
- A read-only deploy key as the credential.

This PR chose how the environment pins the charts it runs:

- A. The charts follow `develop`. A merge into `develop` would change `staging` without a commit in the environment repository, and a revert there would not roll the charts back.
- B. The environment repository pins a full commit of this repository per environment in `<env>/charts.yaml`, read by the ApplicationSet through a matrix generator.
- C. The chart revision is derived from the image tag. The 0.8.0 images could then run only the charts of 0.8.0, which do not fit the three namespaces.

## Decision

Option B. The version of an environment is `chartRevision` in `<env>/charts.yaml` and `image.tag` in `<env>/spring-service.yaml` and `<env>/frontend.yaml`, so one commit changes both the charts and the images and one revert restores both.

- `make k8s-up` turns `staging` and `production` over to the environment repository when `K8S_ENV_REPO` and `K8S_ENV_REPO_KEY` are set, and only for an environment whose directory the repository has. Neither variable has a default, and this repository names no environment repository. Without them every environment reads the local mirror as before, which is what CI and `make verify` see.
- The key reaches the cluster from its file through `kubectl create secret --from-file` as the Argo CD repository Secret `environment-repository`. The host keys of `github.com` come with the pinned Argo CD install.
- The images come from `ghcr.io/chrysaor` with `IfNotPresent`. `make k8s-up` refuses `pullPolicy: Never` and the tag `working-tree` in the environment repository, as the gate refuses `Never` outside the local mirror.
- `make k8s-up` and `make k8s-smoke` wait until every Application of the environment is synced to its chart revision and to the head of the branch, and healthy.
- The first content pins the charts of `develop` after #324 with the images `0.8.0-rc.2c97a3a`, so the deployment of `v0.8.0` and its revert can be shown before a 0.9.0 candidate exists.

## What we gave up

- A version is three values in three files, and nothing checks that the chart revision fits the images. A promotion copies the three by hand.
- The environment repository has no checks of its own. `make k8s-up` checks it when it clones it.
- `make k8s-smoke` runs the smoke test of the working tree against whatever version the environment runs, and `make k8s-policy-check` compares with the NetworkPolicies that this repository renders.
- The 0.8.0 images start the JVM without the smaller options of [0064](0064-requests-near-measured-use.md).

## When to decide again

When the promotion moves the digest instead of the tag ([#322](https://github.com/chrysaor/JayPay/issues/322), [#323](https://github.com/chrysaor/JayPay/issues/323)), when CI moves the version, or when a cloud cluster reads the repository.

## Links

- Issue [#256](https://github.com/chrysaor/JayPay/issues/256)
