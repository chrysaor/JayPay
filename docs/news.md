# News

What each release was about, newest first: the theme, the changes that matter, the [decisions](decisions/README.md) made for it, the [retrospectives](retrospectives/README.md) written in it, and the documents it added or changed. [CHANGELOG.md](../CHANGELOG.md) has every change line by line.

## In progress and next

The Java version is frozen at 0.9.0, see decision [0070](decisions/0070-java-version-frozen-and-continued-in-rust.md). The next milestones are built in [chrysaor/jaypay-rs](https://github.com/chrysaor/jaypay-rs), which takes over their issues. [handover.md](handover.md) lists where each open issue goes.

| Milestone | Repository | Theme | Issues |
| --- | --- | --- | --- |
| 0.10.0 | jaypay-rs | The backend written again in Rust, with the settlement site, the service boundaries, the ledger checks against the bank and the checks of a running stack | [#135](https://github.com/chrysaor/JayPay/issues/135), [#164](https://github.com/chrysaor/JayPay/issues/164), [#166](https://github.com/chrysaor/JayPay/issues/166), [#312](https://github.com/chrysaor/JayPay/issues/312), [#313](https://github.com/chrysaor/JayPay/issues/313), [#315](https://github.com/chrysaor/JayPay/issues/315), [#316](https://github.com/chrysaor/JayPay/issues/316), [#317](https://github.com/chrysaor/JayPay/issues/317), [#159](https://github.com/chrysaor/JayPay/issues/159), [#160](https://github.com/chrysaor/JayPay/issues/160), [#190](https://github.com/chrysaor/JayPay/issues/190), [#202](https://github.com/chrysaor/JayPay/issues/202), [#259](https://github.com/chrysaor/JayPay/issues/259) |
| 0.11.0 | jaypay-rs | A merchant checkout: a test shop that sends a purchase through a real payment and gets the result back | [#250](https://github.com/chrysaor/JayPay/issues/250), [#262](https://github.com/chrysaor/JayPay/issues/262) |

The decisions that wait for the owner are listed under [Open decisions](decisions/README.md#open-decisions).

## 0.9.0 (2026-12-01)

The deployment flow, and the last Java release. The local cluster runs development, staging and production as three namespaces, a release candidate is built once, and a pull request in a private environment repository moves it to staging and to production by digest.

### What changed

- `make k8s-up` runs `development`, `staging` and `production`, each in the namespace of its name, with ClickHouse, the OpenTelemetry Collector, Prometheus and Grafana once in the namespace `platform`.
- The services start with a smaller JVM and use about 300 to 370 MiB, and the memory requests of the cluster follow measured use.
- With a private environment repository and its read-only deploy key, Argo CD runs staging and production from that repository: the charts of the commit it names, its values, and the images from the registry. A merged pull request there deploys, and its revert rolls back.
- A `vX.Y.Z` tag builds nothing. It gives the tag to the digests of the release candidate that was tested.
- `make deploy-staging` and `make promote-production` write the chart revision and the digest of every image into the environment repository, and the body of the pull request with the checks those digests passed.
- The Grafana dashboards show one environment or all.
- A service test binds its web server and its management server to `127.0.0.1` only.

### Upgrading from 0.8.0

- `deploy/envs/local` is `deploy/envs/development`, and the namespace `jaypay` is `development`. A port-forward to Grafana or Prometheus names `--namespace platform`.
- The node of the local cluster asks for 20 GiB by default, for three environments.
- A release tag needs the candidate of the release branch that its merge commit merges. A hotfix goes through a `release/X.Y.Z` cut from `master`.
- No schema changed.

### Decisions

- [0063](decisions/0063-observability-in-a-platform-namespace.md) The tools that observe the stack run once in the namespace platform, for every environment
- [0064](decisions/0064-requests-near-measured-use.md) Memory requests follow measured use, and the JVMs start smaller
- [0065](decisions/0065-release-tag-publishes-the-tested-candidate.md) A release tag publishes the candidate of the release branch head it merges, and builds nothing
- [0066](decisions/0066-dashboards-pick-one-environment.md) The dashboards pick one environment, and Compose metrics show under All
- [0067](decisions/0067-staging-and-production-from-an-environment-repository.md) Staging and production run the charts and values that a private environment repository pins
- [0068](decisions/0068-promotion-pins-digests-and-records-their-checks.md) A promotion pins each image by digest and lists the checks of the run that built it

### Retrospectives

- [The trace picker trusted the clocks of two services](retrospectives/2026-11-30-trace-picker-trusted-the-clocks-of-two-services.md)
- [A PR was merged while its secret scan had failed](retrospectives/2026-12-01-merged-with-a-failed-secret-scan.md)

### Documents

- Updated: [CLAUDE.md](../CLAUDE.md), [CONTRIBUTING.md](../CONTRIBUTING.md), [README.md](../README.md), [deploy/README.md](../deploy/README.md), [docs/services.md](services.md)

## 0.8.0 (2026-11-30)

Money that adds up. payment-service keeps the merchants and settles their payments, money-service keeps a double-entry ledger of every wallet change and reconciles it every minute, and settlement pays nobody out while the ledger does not reconcile.

### What changed

- A merchant has a record in payment-service with its own fee rate and a status, and a switched-off merchant takes no new payment and gets no payout.
- money-service writes a balanced ledger entry with every top-up, remittance, payment, refund and payout, and keeps money the bank has not confirmed in two clearing accounts.
- money-service reconciles the ledger every minute from one snapshot, and Prometheus raises `LedgerDoesNotReconcile`, `LedgerEntryUnbalanced`, `LedgerNotReconciled` and `BankTransferNotConfirmed`.
- payment-service settles the paid payments every 30 seconds, and settlement-service is gone. Settlement stops the payouts while the ledger does not reconcile, until an admin lifts the stop with a reason. A run that cannot read the reconciliation pays nothing out in that run and stops nothing.
- The services change their schema with Flyway when they start, and Hibernate only checks it.
- keycloak-config-cli applies the realm files to a Keycloak that already holds the realms, at each `make up`.
- logging-consumer and its Kafka topic are gone.
- Compose publishes no service port on the host. The sites, Keycloak and the tools keep theirs.
- The release publishes every image for `linux/arm64` as well as `linux/amd64`.
- `docs/api-contract.md` records every field of every request and response, and `make verify` fails when one changes without `make contract`.

### Upgrading from 0.7.0

- A database that 0.7.0 made is taken over by Flyway at version 1 on the first start and keeps its rows. The migration `V3` of money-service opens the payables of merchants whose payments came before the ledger.
- settlement-service and logging-consumer have no image in 0.8.0. `make up` removes their containers from a running Compose stack.
- A tool that called a service on `localhost:8081` to `8087` or `8093` goes through a site port, or runs on the Compose network. The frontend dev servers read `JAYPAY_WEB_URL` and `JAYPAY_ADMIN_URL`.
- A partner account that was linked over SAML by the email address before 0.8.0 is linked again by the persistent id only after it is removed from the realm `partner`.

### Decisions

- [0048](decisions/0048-flyway-changes-the-schema-when-a-service-starts.md) Flyway changes the schema when a service starts, and Hibernate only checks it
- [0049](decisions/0049-realm-files-applied-by-keycloak-config-cli.md) keycloak-config-cli applies the realm files to a running Keycloak
- [0050](decisions/0050-member-stored-before-its-account.md) A sign-up stores the member before its account, and an edit changes the account before the member
- [0051](decisions/0051-merchant-model-in-payment-service.md) Option B for the service boundaries, starting with a merchant record in payment-service that holds a fee rate and a status
- [0052](decisions/0052-double-entry-ledger-in-money-service.md) A double-entry ledger in money-service, written with each wallet change, with the company account as its one bank account
- [0053](decisions/0053-rate-limit-fails-open-in-sight.md) The rate limit lets a request through when its service fails, and Prometheus raises an alert when it does
- [0054](decisions/0054-payables-of-earlier-payments-opened-at-their-payout.md) The payables of a payment from before the ledger are opened from the bank with its payout
- [0055](decisions/0055-settlement-in-payment-service.md) payment-service settles the paid payments and keeps one payout row for each transfer, with the payments it covers
- [0056](decisions/0056-payout-stop-on-an-unreconciled-ledger.md) Settlement pays nothing out while the ledger does not reconcile, until an admin lifts the stop
- [0057](decisions/0057-ledger-clearing-accounts.md) The ledger keeps money the bank has not confirmed in two clearing accounts
- [0058](decisions/0058-ledger-reconciled-on-a-schedule-for-its-alerts.md) money-service reconciles the ledger every minute, and Prometheus raises an alert when it is off or stops
- [0059](decisions/0059-endpoint-contract-records-fields.md) The endpoint contract records the fields of every request and response, read from the Java sources
- [0060](decisions/0060-logging-consumer-and-the-log-topic-removed.md) logging-consumer, the log topic and the aspect that wrote it are removed
- [0061](decisions/0061-compose-publishes-no-service-port.md) Compose publishes no service port, and the services check no caller until the Rust version
- [0062](decisions/0062-saml-link-by-a-persistent-name-id.md) The partner realm links a SAML account by a persistent name id

### Retrospectives

- [The Compose gateway kept the address of a recreated container for minutes](retrospectives/2026-11-29-gateway-kept-the-address-of-a-recreated-container.md)
- [make k8s-up failed when the certificate Job of Envoy Gateway failed at the start](retrospectives/2026-11-29-k8s-up-failed-on-a-failed-certificate-job.md)
- [The lockout check of the smoke test failed when Keycloak locked the account early](retrospectives/2026-11-29-lockout-check-slept-instead-of-waiting.md)
- [The smoke test failed when the settlement job ran before its repeated payment](retrospectives/2026-11-29-repeated-payment-compared-with-a-settled-one.md)
- [A failed sign-up or an edit left the Keycloak account and the member apart](retrospectives/2026-11-29-sign-up-and-edit-left-account-and-member-apart.md)
- [The sign-up limit check of the cluster smoke could straddle the start of a minute](retrospectives/2026-11-29-sign-up-limit-check-straddled-a-minute.md)
- [The sign-up limit of the cluster did not count a sign-up with a query string](retrospectives/2026-11-29-sign-up-limit-missed-a-query-string.md)
- [The smoke test of the cluster failed when one call to the rate limit service failed](retrospectives/2026-11-29-smoke-failed-on-one-uncounted-sign-up.md)
- [The first request after a start built the Kafka clients and timed out at the gateway](retrospectives/2026-11-30-first-request-built-the-kafka-clients.md)
- [Keycloak refused about 1 in 1700 good passwords as listed](retrospectives/2026-11-30-password-list-refused-good-passwords.md)
- [Two recharge saga tests failed on a loaded machine](retrospectives/2026-11-30-recharge-saga-tests-failed-on-a-loaded-machine.md)
- [The ledger reconciliation read the ledger and the wallets at different moments](retrospectives/2026-11-30-reconciliation-read-several-snapshots.md)
- [A restart of money-service stopped the payouts of a ledger that balanced](retrospectives/2026-11-30-restart-stopped-the-payouts.md)
- [The trace picker of Grafana hid a request that one service answered alone](retrospectives/2026-11-30-trace-picker-hid-single-service-requests.md)

### Documents

- Updated: [CLAUDE.md](../CLAUDE.md), [CONTRIBUTING.md](../CONTRIBUTING.md), [README.md](../README.md), [SECURITY.md](../SECURITY.md), [deploy/README.md](../deploy/README.md), [docs/api-contract.md](api-contract.md), [docs/architecture.md](architecture.md), [docs/components.md](components.md), [docs/services.md](services.md), [docs/test-audit.md](test-audit.md), [frontend/README.md](../frontend/README.md), [infra/docker/README.md](../infra/docker/README.md)

## 0.7.0 (2026-11-29)

One gateway and one sign-in. Envoy Gateway on the Kubernetes Gateway API stands in front of the services on Compose and on the cluster, customers and staff both sign in through Keycloak, and the gateway tells each service which member a request comes from.

### What changed

- Envoy Gateway serves the customer site on port 8090, the admin console on 8091 and a partner test site on 8094 from one route table in `deploy/charts/gateway`. auth-service, the Ingress and the proxy rules of the two nginx sites are gone.
- Customers sign in. The sign-up asks for a password, membership-service creates the account in the Keycloak realm `customer`, and the customer site signs in on the Keycloak page with the Authorization Code flow and PKCE.
- The gateway checks the customer token on every route but the sign-up and names the member to the service, and a service answers 403 `NOT_YOUR_MEMBERSHIP` when a customer asks for or changes another member's data.
- In the cluster one address may send 300 requests a minute to the customer API and 30 sign-ups a minute.
- The customer site has a History page with top-ups, remittances and payments, picks the merchant of a payment from a list, and shows the name of the member a remittance goes to.
- The admin console lists the members with search and pages, and a member page shows the profile, the balance, the bank account and the history.
- A partner test site signs a visitor in with their JayPay account over OpenID Connect and over SAML and shows what it received.
- `make seed` empties the databases of the Compose stack and fills it with three customers, a merchant and transactions to try.
- A schema change only goes forward, and the previous release runs on the schema a release leaves.

### Upgrading from 0.6.0

- A customer account of 0.6.0 has no Keycloak account and cannot sign in. `make seed` empties the Compose stack and creates accounts to try, with the password `SEED_CUSTOMER_PASSWORD` that `scripts/init-env.py` writes to `infra/docker/.env`.
- A Keycloak that already holds a realm does not take the changes of its realm file. On Compose `make seed` imports the files again, and a local cluster has to be created anew. [#269](https://github.com/chrysaor/JayPay/issues/269) tracks it.
- The sites are reached only through the gateway. The admin console of the local cluster is at `http://localhost:8091` through the port-forward of `make k8s-smoke`, and `frontend-web` has no host port.
- `POST /memberships` needs a `password`, and the sign-in endpoints of membership-service are gone with auth-service.
- A request through the customer site for another member's data answers 403 where it answered 200.

### Decisions

- [0040](decisions/0040-gateway-api-with-envoy-gateway.md) The gateway is the Kubernetes Gateway API with Envoy Gateway
- [0041](decisions/0041-schema-changes-only-go-forward.md) A schema change only goes forward, and the previous release runs on the new schema
- [0042](decisions/0042-rate-limits-of-the-customer-api.md) The customer API is limited to 300 requests a minute per address, and the sign-up to 30
- [0043](decisions/0043-seed-data-in-plain-files-with-generated-credentials.md) Seed data is kept in plain files, and the credentials of its accounts are generated at install
- [0044](decisions/0044-customers-sign-in-through-keycloak.md) Customers sign in through Keycloak, and the gateway names the member of a request
- [0045](decisions/0045-customer-requests-marked-by-the-gateway.md) The gateway marks every request of the customer site, and a service refuses a marked request without a member
- [0046](decisions/0046-another-member-is-shown-only-the-name.md) Another member is shown only the name
- [0047](decisions/0047-partner-saml-through-a-keycloak-realm.md) The partner site signs in over SAML through a Keycloak realm of its own

### Retrospectives

- [A changed configuration file did not reach the pods](retrospectives/2026-11-28-a-changed-config-file-did-not-reach-the-pods.md)
- [The event flow reversed the steps of a flow when a clock stepped back](retrospectives/2026-11-29-flow-steps-ordered-by-wall-clock.md)
- [A sign-up without a name or an email answered 500](retrospectives/2026-11-29-sign-up-without-a-name-or-an-email-answered-500.md)
- [The sign-up form trimmed the password and marked the email as verified](retrospectives/2026-11-29-sign-up-trimmed-the-password.md)
- [The smoke test failed when the settlement job ran before its history check](retrospectives/2026-11-29-smoke-expected-a-payment-not-yet-settled.md)
- [Compose reported Keycloak healthy before it had started](retrospectives/2026-11-29-keycloak-reported-healthy-before-it-started.md)

### Documents

- Updated: [README.md](../README.md), [CONTRIBUTING.md](../CONTRIBUTING.md), [SECURITY.md](../SECURITY.md), [deploy/README.md](../deploy/README.md), [frontend/README.md](../frontend/README.md), [docs/api-contract.md](api-contract.md), [docs/architecture.md](architecture.md), [docs/components.md](components.md), [docs/services.md](services.md), [docs/test-audit.md](test-audit.md)

## 0.6.0 (2026-11-28)

Confidence in what is there. CI starts the whole stack and runs the smoke and browser tests on every push to `develop`, an audit lists which behaviour of each use case has a test, and the faults that the audit and the 0.5.0 checks found are fixed.

### What changed

- CI runs `make smoke` and `make e2e` against the Compose stack on every push to `develop`, and a release publishes images only after the same smoke passed.
- `make e2e` drives the customer site and the admin console in Chromium with Playwright.
- `docs/test-audit.md` lists every use case against the normal path, the refusals, a repeated request, a lost answer and an outage, with the test that covers each or none.
- An outage of membership-service or banking-service answers 503 for a payment, a remittance, a bank account registration and the sum of balances too, and changes nothing, so the same request works once the service is back.
- A top-up handled while membership-service fails is counted in the region total when the service answers within 15 seconds, and an `ERROR` names the top-up that was left out when it does not.
- The sign-in endpoints of membership-service refuse with 401 or 404 and an `error` in place of 500 or an empty 200, and `POST /memberships/auth` answers the member of an access token.
- `GET /banking/account/{membershipId}` answers the account the member registered last.
- PostgreSQL has a memory limit of 512 MiB and each service keeps three connections, and the local cluster node starts with 14 GiB.

### Upgrading from 0.5.0

- A caller that read an empty 200 from `POST /memberships/login`, `/memberships/refresh-token` or `/memberships/auth` as a refusal now gets 401 `MEMBERSHIP_NOT_VALID` or `TOKEN_REFUSED`. The customer site handles both answers, so it works next to a membership-service of either release.
- A payment, a remittance and a bank account registration can now answer 503 `MEMBERSHIP_NOT_CONFIRMED` or `BANK_ACCOUNT_NOT_CONFIRMED`. Send the same request again later.
- Each service opens three PostgreSQL connections in place of ten. `SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE` raises it for a service.
- `make k8s-up` needs a Docker VM with at least 14 GiB of memory.

### Decisions

- [0032](decisions/0032-smoke-in-ci-on-pushes-not-pull-requests.md) CI runs the smoke against the Compose stack on pushes to `develop` and releases, not on pull requests
- [0033](decisions/0033-three-postgres-connections-per-service.md) Each service keeps three PostgreSQL connections, and the memory limit of PostgreSQL stays
- [0034](decisions/0034-postgres-memory-limit-of-512-mib.md) PostgreSQL gets a memory limit of 512 MiB
- [0035](decisions/0035-an-outage-of-a-checked-service-answers-503.md) A request whose member or bank account cannot be checked answers 503 and leaves no flow step
- [0036](decisions/0036-region-total-asks-for-the-address-for-a-fixed-time.md) The region total asks for a member's address for a fixed time, then leaves the top-up out
- [0037](decisions/0037-sign-in-refusals-answer-401.md) The sign-in endpoints refuse with 401, and an access token names its member
- [0038](decisions/0038-cold-start-restarts-are-accepted.md) Restarts on a cold start of the cluster are accepted
- [0039](decisions/0039-no-mutation-testing-for-now.md) No mutation testing for now

### Retrospectives

- [A member who registered another bank account kept the first one](retrospectives/2026-11-28-account-lookup-kept-the-first-registered-account.md)
- [The other callers still read an outage as a refusal](retrospectives/2026-11-28-other-callers-read-an-outage-as-a-refusal.md)
- [A top-up handled during an outage was left out of the region total](retrospectives/2026-11-28-top-up-during-an-outage-left-out-of-the-region-total.md)

### Documents

- Added: [docs/test-audit.md](test-audit.md)
- Updated: [README.md](../README.md), [CONTRIBUTING.md](../CONTRIBUTING.md), [deploy/README.md](../deploy/README.md), [docs/architecture.md](architecture.md), [docs/components.md](components.md), [docs/services.md](services.md)

## 0.5.0 (2026-11-27)

Money stays correct when something fails between two services. A top-up, a payment, a remittance or a payout that was not confirmed now finishes by itself, and an outage is no longer read as a refusal.

### What changed

- Payments and remittances that were not confirmed finish without the caller: a sweep in payment-service and in remittance-service asks again and completes or refunds them.
- A saga top-up survives a restart of money-service, sends a rollback again when the bank does not confirm it, and ends the rollback only on a refund the bank confirmed.
- An outage of membership-service or banking-service answers 503 and records nothing, so the same request works once the service is back.
- A remittance refund lands whatever happened to the sender since, and a refused payout is paid to the account the merchant registers next.
- The company bank account has one owner, banking-service, and the region total counts a top-up once, after the wallet increased.
- A release does not depend on the order in which the services are upgraded. The rule for messages between releases is in `CONTRIBUTING.md`.
- Log levels follow what the operator has to do, the sites build on Node 26, and `make scorecard` writes `docs/scorecard.md`.
- Five checks of the gate, the smoke test and CI now fail when the thing they guard breaks.

### Upgrading from 0.4.0

- The services can be upgraded in any order. While banking-service still runs 0.4.0, a remittance to a bank account ends `REFUNDED` and a settlement payout waits for the next run. No money is lost. The `ERROR` that settlement-service logs about the merchant's account in that window needs no action.
- Right after the upgrade, the sweeps complete or refund the payments and remittances that 0.4.0 left unfinished.

### Decisions

- [0016](decisions/0016-java-25-and-node-26-lts.md) Java stays on 25 and the sites build on Node 26, the LTS lines
- [0017](decisions/0017-payment-resumes-before-checking-parties.md) A repeated payment resumes before the parties are checked
- [0018](decisions/0018-membership-outage-is-not-a-missing-member.md) A membership-service outage is not a missing member
- [0019](decisions/0019-payout-attempts-in-settlement-service.md) settlement-service keeps a payout attempt for each payment
- [0020](decisions/0020-company-account-owned-by-banking-service.md) banking-service owns the company bank account
- [0021](decisions/0021-region-total-counts-wallet-increases.md) The region total counts wallet increases, once per recharge
- [0022](decisions/0022-enum-columns-without-value-checks.md) Enum columns keep no check of their values, without a migration tool
- [0023](decisions/0023-kafka-rebalance-latency-total-left-out.md) The Kafka rebalance latency total is left out of the metrics
- [0024](decisions/0024-log-levels-by-what-the-operator-does.md) Log levels follow what the operator has to do
- [0025](decisions/0025-top-up-rollback-sent-again-by-the-saga.md) The saga sends a top-up rollback again, a set number of times
- [0026](decisions/0026-lost-top-up-deadlines-found-by-a-sweep.md) A sweep finds top-up sagas whose deadline a restart dropped
- [0027](decisions/0027-unconfirmed-payments-finished-by-a-sweep.md) A sweep finishes payments that money-service did not confirm
- [0028](decisions/0028-top-up-rollback-ends-on-a-confirmed-refund.md) A top-up rollback ends only on a refund the bank confirmed
- [0029](decisions/0029-refund-passes-whatever-the-member-state.md) money-service gives back money it took, whatever the state of the member
- [0030](decisions/0030-releases-do-not-depend-on-the-order-of-the-services.md) A release does not depend on the order in which the services are upgraded
- [0031](decisions/0031-unfinished-remittances-finished-by-a-sweep.md) A sweep finishes remittances that were not confirmed

### Retrospectives

- [A top-up asked during a banking-service outage failed for good](retrospectives/2026-11-27-banking-outage-read-as-missing-account.md)
- [Checks that passed without checking](retrospectives/2026-11-27-checks-that-passed-without-checking.md)
- [The company bank account had four definitions in four services](retrospectives/2026-11-27-company-account-defined-in-four-services.md)
- [The first-start saga test stopped the processor before its worker ran](retrospectives/2026-11-27-first-start-saga-test-failed-without-a-reason.md)
- [A wallet change asked during a membership-service outage failed for good](retrospectives/2026-11-27-membership-outage-read-as-missing-member.md)
- [One negative Kafka counter took logging-consumer out of Prometheus](retrospectives/2026-11-27-negative-kafka-counter-failed-every-scrape.md)
- [A payment whose debit answer was lost could never finish](retrospectives/2026-11-27-payment-checks-parties-before-resuming.md)
- [A remittance refund asked after the sender became invalid never landed](retrospectives/2026-11-27-refund-refused-for-an-invalid-sender.md)
- [A refused payout could not be sent again after the merchant changed the account](retrospectives/2026-11-27-refused-payout-bound-to-one-request-id.md)
- [The region total kept top-ups the saga rolled back](retrospectives/2026-11-27-region-total-kept-rolled-back-top-ups.md)
- [The 0.4.0 release branch failed its own checks three times](retrospectives/2026-11-27-release-branch-failed-its-own-checks.md)
- [A restart of money-service dropped the deadlines of running top-ups](retrospectives/2026-11-27-saga-deadlines-lost-on-restart.md)
- [The status columns of four released services would refuse a value added later](retrospectives/2026-11-27-status-columns-refuse-later-values.md)
- [A top-up rollback ended while the bank had not confirmed the refund](retrospectives/2026-11-27-top-up-rollback-ended-on-an-unconfirmed-refund.md)
- [A top-up rollback that failed was never sent again](retrospectives/2026-11-27-top-up-rollback-sent-once.md)
- [The upgrade to 0.5.0 depended on the order of the services](retrospectives/2026-11-27-upgrade-depended-on-the-order-of-the-services.md)

### Documents

- Added: [docs/scorecard.md](scorecard.md)
- Updated: [README.md](../README.md), [CONTRIBUTING.md](../CONTRIBUTING.md), [docs/api-contract.md](api-contract.md), [docs/architecture.md](architecture.md), [docs/services.md](services.md)


## 0.4.0 (2026-11-26)

Money moves correctly, staff sign in through Keycloak, and operators can watch every money flow step by step. The money and security fixes answer the security review in [#88](https://github.com/chrysaor/JayPay/issues/88).

### What changed

- Wallets, payments, remittances and bank transfers take a request id, count a repeated request once, refuse bad amounts, and move money exactly once or give it back.
- A saga top-up checks the member first and adds money only after the bank confirmed the charge. The Kafka task top-up and the task-consumer workload are gone.
- The admin console has an **Event flow** page that follows top-ups, remittances, payments and settlements step by step, fed by the new event-flow-service.
- Staff sign in through Keycloak, with lockout, a password policy and an optional authenticator app. auth-service only checks the token.
- The customer site forwards only the requests its screens make, Actuator moved to a management port, membership-service fails closed when Vault has no key, and every local container runs unprivileged.
- The service images run a `jlink` runtime on distroless.
- `CHANGELOG.md` is kept by the gate and becomes the Release notes, `make coverage` prints the line coverage, the README has badges and a quick start, and JayPay is under the MIT License.

### Decisions

- [0009](decisions/0009-changelog-checked-by-the-gate.md) A changelog that the gate keeps current and the release publishes
- [0010](decisions/0010-staff-sign-in-through-keycloak.md) Staff sign in through Keycloak
- [0011](decisions/0011-kafka-for-events-not-tasks.md) Kafka stays for events, and the Kafka task top-up goes
- [0012](decisions/0012-event-flow-service-and-topic.md) Event flow as its own service fed by a Kafka topic
- [0013](decisions/0013-saga-first-token-at-stream-start.md) The saga processor's first token starts at the beginning of the stream
- [0014](decisions/0014-flow-type-and-step-stored-as-text.md) Event flow stores its flow type and step as text
- [0015](decisions/0015-coverage-without-an-external-service.md) Test coverage measured by JaCoCo and vitest, without an external service

### Retrospectives

- [A top-up asked right after a first start was never processed](retrospectives/2026-11-26-saga-skips-events-on-first-start.md)
- [An existing event flow database refused the steps of new flows](retrospectives/2026-11-26-event-flow-schema-refuses-new-steps.md)
- [Two tests that passed or failed by timing](retrospectives/2026-11-26-tests-that-depend-on-timing.md)
- [event-flow-service was killed at its memory limit on the cluster](retrospectives/2026-11-26-event-flow-service-killed-at-its-memory-limit.md)

### Documents

- Added: [docs/news.md](news.md), [docs/decisions/](decisions/README.md), [docs/retrospectives/](retrospectives/README.md), and the screenshots in `docs/images/`
- Updated: [README.md](../README.md), [CLAUDE.md](../CLAUDE.md), [CONTRIBUTING.md](../CONTRIBUTING.md), [docs/api-contract.md](api-contract.md), [docs/architecture.md](architecture.md), [docs/components.md](components.md), [docs/services.md](services.md), and the four diagrams in `docs/diagrams/`

## 0.3.0 (2026-11-26)

The whole stack runs on a local Kubernetes cluster synced by Argo CD, and every service has a reference page.

### What changed

- Helm charts for every workload, checked by the gate against the Kubernetes schema and against `compose.yaml`.
- `make k8s-up` runs the stack on minikube, Argo CD syncs it from `deploy/envs/local`, and the cluster runs the observability stack and a default-deny NetworkPolicy. Each step has a check that can be rerun.
- DynamoDB Local keeps its data, and one `table.json` defines the table everywhere.
- `docs/services.md` describes every service, `make diagrams` draws the README diagrams from the code, and the gate fails when either is out of date.
- Dependabot patch and minor updates merge by themselves once the checks pass.
- Both sites run nginx 1.31.10 from the official image, pinned by digest.

### Decisions

- [0005](decisions/0005-tools-and-images-pinned-by-digest.md) Scanners, tools and base images pinned by digest, extended to the site images
- [0007](decisions/0007-kubernetes-and-gitops-foundation.md) Kubernetes and GitOps as the target, with only the foundation in this repository
- [0008](decisions/0008-dependabot-merges-patch-and-minor.md) Dependabot patch and minor updates merge by themselves

### Retrospectives

None.

### Documents

- Added: [docs/services.md](services.md), [docs/components.md](components.md), and the four SVG diagrams in `docs/diagrams/`
- Updated: [README.md](../README.md), [CLAUDE.md](../CLAUDE.md), [CONTRIBUTING.md](../CONTRIBUTING.md), [docs/architecture.md](architecture.md)

## 0.2.0 (2026-11-25)

Staff sign in to the admin console, and every console request is checked against their role.

### What changed

- auth-service holds staff accounts with the roles viewer, operator and admin, one set of password rules and its own staff token.
- The admin site signs staff in, hides what a role may not do and manages staff accounts, and its nginx asks auth-service before forwarding any API request.
- `make up` creates one staff account per role from environment variables.

### Decisions

- [0006](decisions/0006-staff-sign-in-in-auth-service.md) Staff sign-in written in a new auth-service, superseded in 0.4.0

### Retrospectives

None.

### Documents

- Updated: [README.md](../README.md), [docs/api-contract.md](api-contract.md), [docs/architecture.md](architecture.md)

## 0.1.0 (2026-11-25)

The first release of the rebuild: the 2023 project on current Java and Spring, two React sites, a local stack with logs, traces and metrics, and one gate that CI runs too.

### What changed

- The backend runs on Java 25, Spring Boot 4 and Gradle 9 with PostgreSQL, and ArchUnit holds every service to the hexagonal layers.
- A customer site and an admin console.
- `make up`, `make smoke` and `make down` for a local Docker stack, with OpenTelemetry, ClickHouse, Prometheus and Grafana.
- `make verify`, CI, the security scans, Dependabot, and a release workflow that publishes candidate and final images.
- Secrets come only from environment variables, member emails are encrypted with AES-GCM, and the repository is in English.

### Decisions

- [0001](decisions/0001-java-25-and-spring-boot-4.md) Rebuild the backend on Java 25, Spring Boot 4 and PostgreSQL
- [0002](decisions/0002-hexagonal-layers-checked-by-archunit.md) Hexagonal layers in every service, checked by ArchUnit
- [0003](decisions/0003-one-gate-for-local-runs-and-ci.md) One gate, `make verify`, for local runs and CI
- [0004](decisions/0004-branch-flow-and-owner-confirmed-releases.md) `master`, `develop` and release branches, with releases confirmed by the owner
- [0005](decisions/0005-tools-and-images-pinned-by-digest.md) Scanners, tools and base images pinned by digest

### Retrospectives

None.

### Documents

- Added: [CLAUDE.md](../CLAUDE.md), [CONTRIBUTING.md](../CONTRIBUTING.md), [docs/api-contract.md](api-contract.md), [docs/architecture.md](architecture.md), [docs/legacy/README.md](legacy/README.md)
- Updated: [README.md](../README.md), rebuilt around the current architecture. The documents from before the rebuild moved to `docs/legacy/`
