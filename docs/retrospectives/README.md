# Retrospectives

One file for each bug that was worth learning from. The point is the last two sections: why the checks missed it, and what changed so the same kind of bug is caught next time.

## When to write one

Write a retrospective in the PR that fixes the bug when any of these is true:

- The bug reached `develop` or a release.
- `make verify` and CI passed with the bug in place.
- The fix took more than one attempt.
- The same kind of bug has shown up before.

A typo or a bug caught by the first test run does not need one.

## Format

Name the file `<date>-<short-name>.md` and add it to the list below. Use these sections:

| Section | What it says |
| --- | --- |
| What happened | What a user or an operator saw, and how it was found |
| Cause | The first place the system went wrong |
| Why the checks missed it | Which test, gate or review should have caught it and why it did not |
| Fix | What changed, with the PR |
| What changed so it is caught next time | A test, a gate step or a rule, or the issue that tracks it |

Keep it to one page. Leave out secrets, account values and request examples that would work as an attack.

## List

| Date | Retrospective | Fixed in |
| --- | --- | --- |
| 2026-11-26 | [A top-up asked right after a first start was never processed](2026-11-26-saga-skips-events-on-first-start.md) | [#133](https://github.com/chrysaor/JayPay/pull/133) |
| 2026-11-26 | [An existing event flow database refused the steps of new flows](2026-11-26-event-flow-schema-refuses-new-steps.md) | [#145](https://github.com/chrysaor/JayPay/pull/145) |
| 2026-11-26 | [Two tests that passed or failed by timing](2026-11-26-tests-that-depend-on-timing.md) | [#133](https://github.com/chrysaor/JayPay/pull/133), [#145](https://github.com/chrysaor/JayPay/pull/145) |
| 2026-11-26 | [event-flow-service was killed at its memory limit on the cluster](2026-11-26-event-flow-service-killed-at-its-memory-limit.md) | [#157](https://github.com/chrysaor/JayPay/pull/157) |
| 2026-11-27 | [The 0.4.0 release branch failed its own checks three times](2026-11-27-release-branch-failed-its-own-checks.md) | [#158](https://github.com/chrysaor/JayPay/pull/158) |
| 2026-11-27 | [A payment whose debit answer was lost could never finish](2026-11-27-payment-checks-parties-before-resuming.md) | [#170](https://github.com/chrysaor/JayPay/pull/170) |
| 2026-11-27 | [A wallet change asked during a membership-service outage failed for good](2026-11-27-membership-outage-read-as-missing-member.md) | [#175](https://github.com/chrysaor/JayPay/pull/175) |
| 2026-11-27 | [A top-up asked during a banking-service outage failed for good](2026-11-27-banking-outage-read-as-missing-account.md) | [#186](https://github.com/chrysaor/JayPay/pull/186) |
| 2026-11-27 | [A refused payout could not be sent again after the merchant changed the account](2026-11-27-refused-payout-bound-to-one-request-id.md) | [#174](https://github.com/chrysaor/JayPay/pull/174) |
| 2026-11-27 | [The region total kept top-ups the saga rolled back](2026-11-27-region-total-kept-rolled-back-top-ups.md) | [#178](https://github.com/chrysaor/JayPay/pull/178) |
| 2026-11-27 | [The company bank account had four definitions in four services](2026-11-27-company-account-defined-in-four-services.md) | [#177](https://github.com/chrysaor/JayPay/pull/177) |
| 2026-11-27 | [One negative Kafka counter took logging-consumer out of Prometheus](2026-11-27-negative-kafka-counter-failed-every-scrape.md) | [#179](https://github.com/chrysaor/JayPay/pull/179) |
| 2026-11-27 | [The status columns of four released services would refuse a value added later](2026-11-27-status-columns-refuse-later-values.md) | [#180](https://github.com/chrysaor/JayPay/pull/180) |
| 2026-11-27 | [A top-up rollback that failed was never sent again](2026-11-27-top-up-rollback-sent-once.md) | [#191](https://github.com/chrysaor/JayPay/pull/191) |
| 2026-11-27 | [A restart of money-service dropped the deadlines of running top-ups](2026-11-27-saga-deadlines-lost-on-restart.md) | [#193](https://github.com/chrysaor/JayPay/issues/193) |
| 2026-11-27 | [A top-up rollback ended while the bank had not confirmed the refund](2026-11-27-top-up-rollback-ended-on-an-unconfirmed-refund.md) | [#194](https://github.com/chrysaor/JayPay/issues/194) |
| 2026-11-27 | [The upgrade to 0.5.0 depended on the order of the services](2026-11-27-upgrade-depended-on-the-order-of-the-services.md) | [#199](https://github.com/chrysaor/JayPay/issues/199) |
| 2026-11-27 | [The first-start saga test stopped the processor before its worker ran](2026-11-27-first-start-saga-test-failed-without-a-reason.md) | [#187](https://github.com/chrysaor/JayPay/pull/187), [#188](https://github.com/chrysaor/JayPay/pull/188) |
| 2026-11-27 | [A remittance refund asked after the sender became invalid never landed](2026-11-27-refund-refused-for-an-invalid-sender.md) | [#184](https://github.com/chrysaor/JayPay/issues/184) |
| 2026-11-27 | [Checks that passed without checking](2026-11-27-checks-that-passed-without-checking.md) | [#208](https://github.com/chrysaor/JayPay/issues/208) |
| 2026-11-28 | [A top-up handled during an outage was left out of the region total](2026-11-28-top-up-during-an-outage-left-out-of-the-region-total.md) | [#228](https://github.com/chrysaor/JayPay/issues/228) |
| 2026-11-28 | [The other callers still read an outage as a refusal](2026-11-28-other-callers-read-an-outage-as-a-refusal.md) | [#229](https://github.com/chrysaor/JayPay/pull/229) |
| 2026-11-28 | [A member who registered another bank account kept the first one](2026-11-28-account-lookup-kept-the-first-registered-account.md) | [#225](https://github.com/chrysaor/JayPay/issues/225) |
| 2026-11-28 | [A changed configuration file did not reach the pods of the local cluster](2026-11-28-a-changed-config-file-did-not-reach-the-pods.md) | [#247](https://github.com/chrysaor/JayPay/pull/247) |
| 2026-11-29 | [The event flow reversed the steps of a flow when a clock stepped back](2026-11-29-flow-steps-ordered-by-wall-clock.md) | [#263](https://github.com/chrysaor/JayPay/issues/263) |
| 2026-11-29 | [A sign-up without a name or an email answered 500](2026-11-29-sign-up-without-a-name-or-an-email-answered-500.md) | [#257](https://github.com/chrysaor/JayPay/issues/257) |
| 2026-11-29 | [The sign-up form trimmed the password and marked the email as verified](2026-11-29-sign-up-trimmed-the-password.md) | [#271](https://github.com/chrysaor/JayPay/issues/271) |
| 2026-11-29 | [The sign-up limit of the cluster did not count a sign-up with a query string](2026-11-29-sign-up-limit-missed-a-query-string.md) | [#273](https://github.com/chrysaor/JayPay/issues/273) |
| 2026-11-29 | [The smoke test failed when the settlement job ran before its history check](2026-11-29-smoke-expected-a-payment-not-yet-settled.md) | [#271](https://github.com/chrysaor/JayPay/issues/271) |
| 2026-11-29 | [Compose reported Keycloak healthy before it had started](2026-11-29-keycloak-reported-healthy-before-it-started.md) | [#278](https://github.com/chrysaor/JayPay/issues/278) |
| 2026-11-29 | [The Compose gateway kept the address of a recreated container for minutes](2026-11-29-gateway-kept-the-address-of-a-recreated-container.md) | [#284](https://github.com/chrysaor/JayPay/issues/284) |
| 2026-11-29 | [make k8s-up failed when the certificate Job of Envoy Gateway failed at the start](2026-11-29-k8s-up-failed-on-a-failed-certificate-job.md) | [#293](https://github.com/chrysaor/JayPay/pull/293) |
| 2026-11-29 | [A failed sign-up or an edit left the Keycloak account and the member apart](2026-11-29-sign-up-and-edit-left-account-and-member-apart.md) | [#272](https://github.com/chrysaor/JayPay/issues/272) |
| 2026-11-29 | [The smoke test of the cluster failed when one call to the rate limit service failed](2026-11-29-smoke-failed-on-one-uncounted-sign-up.md) | [#290](https://github.com/chrysaor/JayPay/issues/290) |
| 2026-11-29 | [The lockout check of the smoke test failed when Keycloak locked the account early](2026-11-29-lockout-check-slept-instead-of-waiting.md) | [#303](https://github.com/chrysaor/JayPay/issues/303) |
| 2026-11-29 | [The sign-up limit check of the cluster smoke could straddle the start of a minute](2026-11-29-sign-up-limit-check-straddled-a-minute.md) | [#301](https://github.com/chrysaor/JayPay/issues/301) |
| 2026-11-29 | [The smoke test failed when the settlement job ran before its repeated payment](2026-11-29-repeated-payment-compared-with-a-settled-one.md) | [#307](https://github.com/chrysaor/JayPay/issues/307) |
| 2026-11-30 | [Two recharge saga tests failed on a loaded machine](2026-11-30-recharge-saga-tests-failed-on-a-loaded-machine.md) | [#320](https://github.com/chrysaor/JayPay/issues/320) |
| 2026-11-30 | [The ledger reconciliation read the ledger and the wallets at different moments](2026-11-30-reconciliation-read-several-snapshots.md) | [#328](https://github.com/chrysaor/JayPay/issues/328) |
| 2026-11-30 | [Keycloak refused about 1 in 1700 good passwords as listed](2026-11-30-password-list-refused-good-passwords.md) | [#332](https://github.com/chrysaor/JayPay/issues/332) |
| 2026-11-30 | [A restart of money-service stopped the payouts of a ledger that balanced](2026-11-30-restart-stopped-the-payouts.md) | [#331](https://github.com/chrysaor/JayPay/issues/331) |
| 2026-11-30 | [The first request after a start built the Kafka clients and timed out at the gateway](2026-11-30-first-request-built-the-kafka-clients.md) | [#327](https://github.com/chrysaor/JayPay/issues/327) |
| 2026-11-30 | [The trace picker of Grafana hid a request that one service answered alone](2026-11-30-trace-picker-hid-single-service-requests.md) | [#338](https://github.com/chrysaor/JayPay/issues/338) |
| 2026-11-30 | [The trace picker trusted the clocks of two services](2026-11-30-trace-picker-trusted-the-clocks-of-two-services.md) | [#353](https://github.com/chrysaor/JayPay/pull/353) |
| 2026-12-01 | [A PR was merged while its secret scan had failed](2026-12-01-merged-with-a-failed-secret-scan.md) | [#362](https://github.com/chrysaor/JayPay/pull/362) |
