# Decisions

One file for each decision that shaped JayPay: the situation, the options, the choice, what it cost, and the release it was made for. The code shows what was built. These records say why, so that someone who takes the project over does not have to dig through issues and PRs.

## When to write one

Add a record in the PR that makes the decision when any of these is true:

- The PR picks one of two or more options that an issue or a review named.
- It adds a component, a workload, a Kafka topic or a tool, or removes one.
- It changes a rule in `CLAUDE.md`, `CONTRIBUTING.md` or the gate.
- It undoes or replaces an earlier decision. Mark the old record `superseded` and link the new one.

A bug fix that follows the existing design does not need one. Write down only what the issue, the PR or the review says. When the reason for a choice is not written anywhere, ask before you record it.

## Format

Name the file `NNNN-short-name.md` with the next free number, and add it to the index below. Use these sections, in this order:

| Section | What it says |
| --- | --- |
| Release | The release the decision went into, as `X.Y.Z`. A decision on `develop` that is not released yet is `X.Y.Z (unreleased)` with the next milestone |
| Status | `accepted`, `superseded by NNNN`, or `open` |
| Context | The situation and the problem, with the evidence |
| Options | The options that were on the table. Say so when only one was recorded |
| Decision | What was chosen and how it works now |
| What we gave up | The costs, limits and leftovers the choice accepted |
| When to decide again | The event or the open issue that would reopen it |
| Links | The issues and PRs |

Keep it to one page. Leave out secrets, account values and request examples that would work as an attack.

## Index

| # | Decision | Release | Status | Evidence |
| --- | --- | --- | --- | --- |
| [0001](0001-java-25-and-spring-boot-4.md) | Rebuild the backend on Java 25, Spring Boot 4 and PostgreSQL | 0.1.0 | accepted | [#44](https://github.com/chrysaor/JayPay/pull/44), [changelog 0.1.0](../../CHANGELOG.md#010---2026-11-25) |
| [0002](0002-hexagonal-layers-checked-by-archunit.md) | Hexagonal layers in every service, checked by ArchUnit | 0.1.0 | accepted | [#57](https://github.com/chrysaor/JayPay/pull/57), [changelog 0.1.0](../../CHANGELOG.md#010---2026-11-25) |
| [0003](0003-one-gate-for-local-runs-and-ci.md) | One gate, `make verify`, for local runs and CI | 0.1.0 | accepted | [#48](https://github.com/chrysaor/JayPay/pull/48), [changelog 0.1.0](../../CHANGELOG.md#010---2026-11-25) |
| [0004](0004-branch-flow-and-owner-confirmed-releases.md) | `master`, `develop` and release branches, with releases confirmed by the owner | 0.1.0 | accepted | [#48](https://github.com/chrysaor/JayPay/pull/48), [changelog 0.1.0](../../CHANGELOG.md#010---2026-11-25) |
| [0005](0005-tools-and-images-pinned-by-digest.md) | Scanners, tools and base images pinned by digest | 0.1.0, 0.3.0 | accepted | [#45](https://github.com/chrysaor/JayPay/pull/45), [#105](https://github.com/chrysaor/JayPay/pull/105), [changelog 0.1.0](../../CHANGELOG.md#010---2026-11-25), [changelog 0.3.0](../../CHANGELOG.md#030---2026-11-26) |
| [0006](0006-staff-sign-in-in-auth-service.md) | Staff sign-in written in a new auth-service | 0.2.0 | superseded by 0010 | [#70](https://github.com/chrysaor/JayPay/pull/70), [changelog 0.2.0](../../CHANGELOG.md#020---2026-11-25) |
| [0007](0007-kubernetes-and-gitops-foundation.md) | Kubernetes and GitOps as the target, with only the foundation in this repository | 0.3.0 | accepted | [#78](https://github.com/chrysaor/JayPay/pull/78), [#80](https://github.com/chrysaor/JayPay/pull/80), [#82](https://github.com/chrysaor/JayPay/pull/82), [#87](https://github.com/chrysaor/JayPay/pull/87), [changelog 0.3.0](../../CHANGELOG.md#030---2026-11-26) |
| [0008](0008-dependabot-merges-patch-and-minor.md) | Dependabot patch and minor updates merge by themselves | 0.3.0 | superseded by 0069 | [#92](https://github.com/chrysaor/JayPay/pull/92), [changelog 0.3.0](../../CHANGELOG.md#030---2026-11-26) |
| [0009](0009-changelog-checked-by-the-gate.md) | A changelog that the gate keeps current and the release publishes | 0.4.0 | accepted | [#116](https://github.com/chrysaor/JayPay/pull/116), [changelog 0.4.0](../../CHANGELOG.md#040---2026-11-26) |
| [0010](0010-staff-sign-in-through-keycloak.md) | Staff sign in through Keycloak | 0.4.0 | accepted | [#120](https://github.com/chrysaor/JayPay/pull/120), [changelog 0.4.0](../../CHANGELOG.md#040---2026-11-26) |
| [0011](0011-kafka-for-events-not-tasks.md) | Kafka stays for events, and the Kafka task top-up goes | 0.4.0 | accepted | [#128](https://github.com/chrysaor/JayPay/pull/128), [changelog 0.4.0](../../CHANGELOG.md#040---2026-11-26) |
| [0012](0012-event-flow-service-and-topic.md) | Event flow as its own service fed by a Kafka topic | 0.4.0 | accepted | [#131](https://github.com/chrysaor/JayPay/pull/131), [#145](https://github.com/chrysaor/JayPay/pull/145), [changelog 0.4.0](../../CHANGELOG.md#040---2026-11-26) |
| [0013](0013-saga-first-token-at-stream-start.md) | The saga processor's first token starts at the beginning of the stream | 0.4.0 | accepted | [#133](https://github.com/chrysaor/JayPay/pull/133), [changelog 0.4.0](../../CHANGELOG.md#040---2026-11-26) |
| [0014](0014-flow-type-and-step-stored-as-text.md) | Event flow stores its flow type and step as text | 0.4.0 | accepted | [#145](https://github.com/chrysaor/JayPay/pull/145), [retrospective](../retrospectives/2026-11-26-event-flow-schema-refuses-new-steps.md) |
| [0015](0015-coverage-without-an-external-service.md) | Test coverage measured by JaCoCo and vitest, without an external service | 0.4.0 | accepted | [#141](https://github.com/chrysaor/JayPay/pull/141), [changelog 0.4.0](../../CHANGELOG.md#040---2026-11-26) |
| [0016](0016-java-25-and-node-26-lts.md) | Java stays on 25 and the sites build on Node 26, the LTS lines | 0.5.0 | accepted | [#169](https://github.com/chrysaor/JayPay/pull/169), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0017](0017-payment-resumes-before-checking-parties.md) | A repeated payment resumes before the parties are checked | 0.5.0 | accepted | [#170](https://github.com/chrysaor/JayPay/pull/170), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0018](0018-membership-outage-is-not-a-missing-member.md) | A membership-service outage is not a missing member | 0.5.0 | accepted | [#175](https://github.com/chrysaor/JayPay/pull/175), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0019](0019-payout-attempts-in-settlement-service.md) | settlement-service keeps a payout attempt for each payment | 0.5.0 | superseded by 0055 | [#174](https://github.com/chrysaor/JayPay/pull/174), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0020](0020-company-account-owned-by-banking-service.md) | banking-service owns the company bank account | 0.5.0 | accepted | [#177](https://github.com/chrysaor/JayPay/pull/177), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0021](0021-region-total-counts-wallet-increases.md) | The region total counts wallet increases, once per recharge | 0.5.0 | accepted | [#178](https://github.com/chrysaor/JayPay/pull/178), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0022](0022-enum-columns-without-value-checks.md) | Enum columns keep no check of their values, without a migration tool | 0.5.0 | superseded by 0048 | [#180](https://github.com/chrysaor/JayPay/pull/180), [retrospective](../retrospectives/2026-11-27-status-columns-refuse-later-values.md), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0023](0023-kafka-rebalance-latency-total-left-out.md) | The Kafka rebalance latency total is left out of the metrics | 0.5.0 | accepted | [#179](https://github.com/chrysaor/JayPay/pull/179), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0024](0024-log-levels-by-what-the-operator-does.md) | Log levels follow what the operator has to do | 0.5.0 | accepted | [#189](https://github.com/chrysaor/JayPay/issues/189), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0025](0025-top-up-rollback-sent-again-by-the-saga.md) | The saga sends a top-up rollback again, a set number of times | 0.5.0 | accepted | [#191](https://github.com/chrysaor/JayPay/pull/191), [retrospective](../retrospectives/2026-11-27-top-up-rollback-sent-once.md), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0026](0026-lost-top-up-deadlines-found-by-a-sweep.md) | A sweep finds top-up sagas whose deadline a restart dropped | 0.5.0 | accepted | [#193](https://github.com/chrysaor/JayPay/issues/193), [retrospective](../retrospectives/2026-11-27-saga-deadlines-lost-on-restart.md), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0027](0027-unconfirmed-payments-finished-by-a-sweep.md) | A sweep finishes payments that money-service did not confirm | 0.5.0 | accepted | [#171](https://github.com/chrysaor/JayPay/issues/171), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0028](0028-top-up-rollback-ends-on-a-confirmed-refund.md) | A top-up rollback ends only on a refund the bank confirmed | 0.5.0 | accepted | [#194](https://github.com/chrysaor/JayPay/issues/194), [retrospective](../retrospectives/2026-11-27-top-up-rollback-ended-on-an-unconfirmed-refund.md), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0029](0029-refund-passes-whatever-the-member-state.md) | money-service gives back money it took, whatever the state of the member | 0.5.0 | accepted | [#184](https://github.com/chrysaor/JayPay/issues/184), [retrospective](../retrospectives/2026-11-27-refund-refused-for-an-invalid-sender.md), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0030](0030-releases-do-not-depend-on-the-order-of-the-services.md) | A release does not depend on the order in which the services are upgraded | 0.5.0 | accepted | [#199](https://github.com/chrysaor/JayPay/issues/199), [retrospective](../retrospectives/2026-11-27-upgrade-depended-on-the-order-of-the-services.md), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0031](0031-unfinished-remittances-finished-by-a-sweep.md) | A sweep finishes remittances that were not confirmed | 0.5.0 | accepted | [#201](https://github.com/chrysaor/JayPay/issues/201), [changelog 0.5.0](../../CHANGELOG.md#050---2026-11-27) |
| [0032](0032-smoke-in-ci-on-pushes-not-pull-requests.md) | CI runs the smoke against the Compose stack on pushes to `develop` and releases, not on pull requests | 0.6.0 | accepted | [#143](https://github.com/chrysaor/JayPay/issues/143) |
| [0033](0033-three-postgres-connections-per-service.md) | Each service keeps three PostgreSQL connections, and the memory limit of PostgreSQL stays | 0.6.0 | accepted | [#215](https://github.com/chrysaor/JayPay/issues/215) |
| [0034](0034-postgres-memory-limit-of-512-mib.md) | PostgreSQL gets a memory limit of 512 MiB | 0.6.0 | accepted | [#217](https://github.com/chrysaor/JayPay/issues/217), [Unreleased](../../CHANGELOG.md#unreleased) |
| [0035](0035-an-outage-of-a-checked-service-answers-503.md) | A request whose member or bank account cannot be checked answers 503 and leaves no flow step | 0.6.0 | accepted | [#176](https://github.com/chrysaor/JayPay/issues/176), [#223](https://github.com/chrysaor/JayPay/issues/223), [retrospective](../retrospectives/2026-11-28-other-callers-read-an-outage-as-a-refusal.md) |
| [0036](0036-region-total-asks-for-the-address-for-a-fixed-time.md) | The region total asks for a member's address for a fixed time, then leaves the top-up out | 0.6.0 | accepted | [#228](https://github.com/chrysaor/JayPay/issues/228), [retrospective](../retrospectives/2026-11-28-top-up-during-an-outage-left-out-of-the-region-total.md) |
| [0037](0037-sign-in-refusals-answer-401.md) | The sign-in endpoints refuse with 401, and an access token names its member | 0.6.0 | accepted | [#224](https://github.com/chrysaor/JayPay/issues/224) |
| [0038](0038-cold-start-restarts-are-accepted.md) | Restarts on a cold start of the cluster are accepted | 0.6.0 | accepted | [#205](https://github.com/chrysaor/JayPay/issues/205) |
| [0039](0039-no-mutation-testing-for-now.md) | No mutation testing for now | 0.6.0 | accepted | [#149](https://github.com/chrysaor/JayPay/issues/149) |
| [0040](0040-gateway-api-with-envoy-gateway.md) | The gateway is the Kubernetes Gateway API with Envoy Gateway | 0.7.0 | accepted | [#115](https://github.com/chrysaor/JayPay/issues/115) |
| [0041](0041-schema-changes-only-go-forward.md) | A schema change only goes forward, and the previous release runs on the new schema | 0.7.0 | accepted | [#242](https://github.com/chrysaor/JayPay/issues/242) |
| [0042](0042-rate-limits-of-the-customer-api.md) | The customer API is limited to 300 requests a minute per address, and the sign-up to 30 | 0.7.0 | accepted | [#239](https://github.com/chrysaor/JayPay/issues/239) |
| [0043](0043-seed-data-in-plain-files-with-generated-credentials.md) | Seed data is kept in plain files, and the credentials of its accounts are generated at install | 0.7.0 | accepted | [#251](https://github.com/chrysaor/JayPay/issues/251) |
| [0044](0044-customers-sign-in-through-keycloak.md) | Customers sign in through Keycloak, and the gateway names the member of a request | 0.7.0 | accepted | [#91](https://github.com/chrysaor/JayPay/issues/91) |
| [0045](0045-customer-requests-marked-by-the-gateway.md) | The gateway marks every request of the customer site, and a service refuses a marked request without a member | 0.7.0 | accepted | [#255](https://github.com/chrysaor/JayPay/issues/255) |
| [0046](0046-another-member-is-shown-only-the-name.md) | Another member is shown only the name | 0.7.0 | accepted | [#258](https://github.com/chrysaor/JayPay/issues/258) |
| [0047](0047-partner-saml-through-a-keycloak-realm.md) | The partner site signs in over SAML through a Keycloak realm of its own | 0.7.0 | accepted | [#252](https://github.com/chrysaor/JayPay/issues/252) |
| [0048](0048-flyway-changes-the-schema-when-a-service-starts.md) | Flyway changes the schema when a service starts, and Hibernate only checks it | 0.8.0 | accepted | [#243](https://github.com/chrysaor/JayPay/issues/243) |
| [0049](0049-realm-files-applied-by-keycloak-config-cli.md) | keycloak-config-cli applies the realm files to a running Keycloak | 0.8.0 | accepted | [#269](https://github.com/chrysaor/JayPay/issues/269) |
| [0050](0050-member-stored-before-its-account.md) | A sign-up stores the member before its account, and an edit changes the account before the member | 0.8.0 | accepted | [#272](https://github.com/chrysaor/JayPay/issues/272), [retrospective](../retrospectives/2026-11-29-sign-up-and-edit-left-account-and-member-apart.md) |
| [0051](0051-merchant-model-in-payment-service.md) | Option B for the service boundaries, starting with a merchant record in payment-service that holds a fee rate and a status | 0.8.0 | accepted | [#135](https://github.com/chrysaor/JayPay/issues/135), [#161](https://github.com/chrysaor/JayPay/issues/161) |
| [0052](0052-double-entry-ledger-in-money-service.md) | A double-entry ledger in money-service, written with each wallet change, with the company account as its one bank account | 0.8.0 | accepted | [#162](https://github.com/chrysaor/JayPay/issues/162) |
| [0053](0053-rate-limit-fails-open-in-sight.md) | The rate limit lets a request through when its service fails, and Prometheus raises an alert when it does | 0.8.0 | accepted | [#290](https://github.com/chrysaor/JayPay/issues/290), [retrospective](../retrospectives/2026-11-29-smoke-failed-on-one-uncounted-sign-up.md) |
| [0054](0054-payables-of-earlier-payments-opened-at-their-payout.md) | The payables of a payment from before the ledger are opened from the bank with its payout | 0.8.0 | accepted | [#314](https://github.com/chrysaor/JayPay/issues/314) |
| [0055](0055-settlement-in-payment-service.md) | payment-service settles the paid payments and keeps one payout row for each transfer, with the payments it covers | 0.8.0 | accepted | [#163](https://github.com/chrysaor/JayPay/issues/163) |
| [0056](0056-payout-stop-on-an-unreconciled-ledger.md) | Settlement pays nothing out while the ledger does not reconcile, until an admin lifts the stop | 0.8.0 | accepted | [#309](https://github.com/chrysaor/JayPay/issues/309) |
| [0057](0057-ledger-clearing-accounts.md) | The ledger keeps money the bank has not confirmed in two clearing accounts | 0.8.0 | accepted | [#310](https://github.com/chrysaor/JayPay/issues/310) |
| [0058](0058-ledger-reconciled-on-a-schedule-for-its-alerts.md) | money-service reconciles the ledger every minute, and Prometheus raises an alert when it is off or stops | 0.8.0 | accepted | [#311](https://github.com/chrysaor/JayPay/issues/311) |
| [0059](0059-endpoint-contract-records-fields.md) | The endpoint contract records the fields of every request and response, read from the Java sources | 0.8.0 | accepted | [#321](https://github.com/chrysaor/JayPay/issues/321) |
| [0060](0060-logging-consumer-and-the-log-topic-removed.md) | logging-consumer, the log topic and the aspect that wrote it are removed | 0.8.0 | accepted | [#165](https://github.com/chrysaor/JayPay/issues/165) |
| [0061](0061-compose-publishes-no-service-port.md) | Compose publishes no service port, and the services check no caller until the Rust version | 0.8.0 | accepted | [#273](https://github.com/chrysaor/JayPay/issues/273) |
| [0062](0062-saml-link-by-a-persistent-name-id.md) | The partner realm links a SAML account by a persistent name id | 0.8.0 | accepted | [#273](https://github.com/chrysaor/JayPay/issues/273) |
| [0063](0063-observability-in-a-platform-namespace.md) | The tools that observe the stack run once in the namespace platform, for every environment | 0.9.0 | accepted | [#324](https://github.com/chrysaor/JayPay/issues/324) |
| [0064](0064-requests-near-measured-use.md) | Memory requests follow measured use, and the JVMs start smaller | 0.9.0 | accepted | [#324](https://github.com/chrysaor/JayPay/issues/324) |
| [0065](0065-release-tag-publishes-the-tested-candidate.md) | A release tag publishes the candidate of the release branch head it merges, and builds nothing | 0.9.0 | accepted | [#322](https://github.com/chrysaor/JayPay/issues/322) |
| [0066](0066-dashboards-pick-one-environment.md) | The dashboards pick one environment, and Compose metrics show under All | 0.9.0 | accepted | [#357](https://github.com/chrysaor/JayPay/issues/357) |
| [0067](0067-staging-and-production-from-an-environment-repository.md) | Staging and production run the charts and values that a private environment repository pins | 0.9.0 | accepted | [#256](https://github.com/chrysaor/JayPay/issues/256) |
| [0068](0068-promotion-pins-digests-and-records-their-checks.md) | A promotion pins each image by digest and lists the checks of the run that built it | 0.9.0 | accepted | [#322](https://github.com/chrysaor/JayPay/issues/322), [#323](https://github.com/chrysaor/JayPay/issues/323) |
| [0069](0069-dependabot-is-off-while-the-java-version-is-frozen.md) | Dependabot is off while the Java version is frozen | 0.9.0 | accepted | [#373](https://github.com/chrysaor/JayPay/issues/373) |
| [0070](0070-java-version-frozen-and-continued-in-rust.md) | The Java version is frozen at 0.9.0, and the backend is written again in Rust in jaypay-rs | 0.10.0 (unreleased) | accepted | [#325](https://github.com/chrysaor/JayPay/issues/325) |

The release of each record comes from the changelog section that lists its PR, or from where the PR's merge falls between the release tags.

## Open decisions

The open issues with the `needs-decision` label. Each waits for the owner. A record is added when the decision is made.

| Decision | Options in the issue | Blocks release | Issue |
| --- | --- | --- | --- |
| Whether the third-party images join the image scan | Scan them or not, fail on a HIGH finding with no fixed version or not, and accept the Keycloak findings until a fixed image is published or not | not scheduled | [#121](https://github.com/chrysaor/JayPay/issues/121) |
| Supply chain of the release workflow | Splitting verify from publish, Gradle checksums and the otel-collector image need no new component. Signing images does, and waits for the owner's approval | not scheduled | [#102](https://github.com/chrysaor/JayPay/issues/102) |
| Trust between services | The issue lists the gaps (service identity for internal endpoints, one database role per service, Kafka and Axon Server authentication, egress policy) and no options yet | not scheduled | [#100](https://github.com/chrysaor/JayPay/issues/100) |
| Verified apply of the DynamoDB module to AWS | The issue waits for the AWS account profile to use | not scheduled | [#62](https://github.com/chrysaor/JayPay/issues/62) |
