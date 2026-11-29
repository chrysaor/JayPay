# 0049. keycloak-config-cli applies the realm files to a running Keycloak

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

[#269](https://github.com/chrysaor/JayPay/issues/269): Keycloak starts with `--import-realm`, which imports a realm file only when the realm does not exist yet. A Keycloak that already holds a realm keeps its old settings when the file changes, and nothing reports the difference. While #252 was verified on 2026-11-29, the local cluster still had the Postgres volume of an earlier run, the log said `Realm 'customer' already exists. Import skipped`, and `make k8s-smoke` failed because the client `admin-cli` of the realm `customer` still gave a token for a password, which #255 had turned off in the file. On Compose only `make seed`, which empties the Keycloak database, brought a change in. A cluster that keeps its data had no such step.

## Options

The issue named three, and they went to the owner as a report first because one adds a component:

- A: a job that applies the realm files through the Keycloak admin API at each release.
- B: a tool that reconciles realm files with a running Keycloak, a new component.
- C: a check that compares the running realms with the files and fails the smoke test on a difference, with the change applied by hand.

## Decision

- B, with keycloak-config-cli, run once after Keycloak is up: a Compose service that exits, a Job in the cluster. The owner decided it on 2026-11-29 after the comparison report.
- A trial on a throwaway Keycloak 26.8.2 with `adorsys/keycloak-config-cli:6.6.0-26.8.1` came first and is recorded in the issue: the three realm files are accepted as they are once the substitution is enabled with the prefix `${` and the suffix `}`, a customer account and its password survive an apply, a change to `accessTokenLifespan` changes only that value and the attributes where the tool keeps its state, and an apply without a change changes nothing.
- Keycloak keeps `--import-realm` for the first start. The Compose health check waits until the three realms answer, and the tool runs only after Keycloak is healthy, so without the import neither would ever start. The tool runs right after the import, so the realms end in the state the tool leaves.
- In Compose the container `keycloak-config` runs at each `make up` after Keycloak is healthy, and the gateway waits until it exited with 0. In the cluster the `keycloak` release renders the Job `keycloak-config-<hash>` in sync wave 1, named after a hash of the release's files and its values, so a change to a realm file gives a new Job that runs once.
- The issue asked to take the staff accounts out of what the tool applies if that needs no second set of files. The tool has no option that leaves accounts out, its file exclusion works per file, and the staff realm and its accounts are in one file. The password credential of each default staff account carries the label `initial` instead, which the tool sets only when it creates the account ([FEATURES.md](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/FEATURES.md), "User - initial password"). Before, a reset of the password was refused only by the policy `passwordHistory(5)` of the realm.
- The smoke test checks that no `${...}` placeholder of a file is left in a running realm, and that the settings of each realm and of its clients equal their files, so a difference fails `make smoke` and `make k8s-smoke` with the setting and both values.

## What we gave up

- A new component and image. The container and the Job take up to 512 MiB while they run.
- The first apply adds the default scope `service_account` to the client `jaypay-membership-service`, so a realm that was only imported differs from one the tool applied. The gateway waits for the tool in Compose, and the cluster has no such order.
- The tool skips a file whose content it applied before, so a setting changed by hand in the admin console stays until the file or the environment changes. The smoke test reports it.
- Only the password of a default staff account is kept. Its name, email address, roles and enabled flag come from the file whenever the file changes.
- In the cluster a new value in the Secret `jaypay` does not run the Job again until the Job is deleted.
- The image of the tool names the Keycloak version it was built for, 26.8.1, and the trial ran it on 26.8.2. A Keycloak upgrade needs the same check again.

## When to decide again

When keycloak-config-cli has no release for the Keycloak version JayPay moves to, or when the realms are managed from somewhere other than the files in `infra/docker/keycloak/import`.

## Links

- Issue [#269](https://github.com/chrysaor/JayPay/issues/269), with the trial in its comments
- Decisions [0010](0010-staff-sign-in-through-keycloak.md), [0044](0044-customers-sign-in-through-keycloak.md), [0045](0045-customer-requests-marked-by-the-gateway.md) and [0047](0047-partner-saml-through-a-keycloak-realm.md), whose realm changes did not reach a Keycloak that held the realm
