# 0056. Settlement pays nothing out while the ledger does not reconcile, until an admin lifts the stop

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

money-service answers `GET /ledger/reconciliation` with the difference between the bank and the wallets, the payables and the fee revenue, the entries that do not balance and the wallets that differ from the ledger ([#162](https://github.com/chrysaor/JayPay/issues/162)). Nothing read it before money left: the settlement of payment-service ([0055](0055-settlement-in-payment-service.md)) paid merchants whatever the ledger said. The owner decided on 2026-11-29 that money that leaves fails closed ([#309](https://github.com/chrysaor/JayPay/issues/309)): a run pays nothing when the difference is not 0, an entry does not balance, a wallet differs from the ledger or the reconciliation cannot be read, payments and top-ups go on, and the stop stays until someone lifts it with a reason. The owner also decided that the page and the action are built in the settlement site of [#315](https://github.com/chrysaor/JayPay/issues/315), not in the admin console.

## Options

The issue names the behavior. The brief of this PR named the rest: the stop lives in the database of payment-service, it does not lift itself when the ledger reconciles again, only the highest existing staff role lifts it, no role is added, the name of who lifts it comes from the identity the gateway forwards and never from the request body, and the alert is a rule in the existing Prometheus rule file, with no Alertmanager. Only one option was recorded for each.

The admin gateway forwarded no staff identity. This PR forwards it the way the customer listener forwards the member id, through a claim of the token written into a header that the gateway removes from the client's request first. No other way was recorded.

## Decision

- Each settlement run first ends when a stop is in force, then reads the paid payments and ends when there are none, then reads the reconciliation once. A count that is not 0 stores a stop with its reason, logs an error and pays nothing. An error, an empty body, a body without one of the counts or no answer within `jaypay.http.request-timeout` pays nothing in that run, logs a warning and stores no stop, so the next run that reads a reconciliation that balances pays out without a lift. The owner chose this on 2026-11-30 ([#331](https://github.com/chrysaor/JayPay/issues/331)), because a money-service that restarted stopped the payouts of a ledger that balanced until an admin lifted the stop. `LedgerNotReconciled` alerts when the reconciliation stays unread.
- The migration `V4` adds `payout_stop` with `reason`, `stopped_at`, `lifted_by`, `lift_reason` and `lifted_at`. A partial unique index keeps one stop in force, and the check `payout_stop_lifted_by_someone_with_a_reason` keeps the lift columns empty together or filled with a name and a reason that are not blank. A lift fills its row and no row is deleted, so every stop and lift stays.
- `GET /settlement/payout-stop` answers the newest stop. `POST /settlement/payout-stop/lift` takes a reason of 1 to 1000 characters and the name in `X-JayPay-Staff`. It answers 400 `LIFT_REASON_REQUIRED`, 403 `STAFF_NOT_NAMED` or 409 `PAYOUTS_NOT_STOPPED`.
- The gateway routes the status for every staff role and the lift for `admin` only, through a new role group `admin: [admin]` of the existing Keycloak role. On the admin listener it removes `X-JayPay-Staff` from the client's request and writes `preferred_username` of the staff token into it, through `staff.nameClaim` and `staff.nameHeader`.
- The gauge `jaypay_settlement_payouts_stopped` is 1 while a stop is in force, and the rule `SettlementPayoutsStopped` in `infra/docker/prometheus/alerts.yml` fires while it is 1.
- The admin console test of the gateway routes allows the two routes without a screen until #315 builds one.

## What we gave up

- The reconciliation is read once, at the start of a run. A ledger that goes off during the run is found by the next run.
- money-service builds the reconciliation from several queries, so a write that commits between them can stop the payouts with a difference that is not there. An admin lifts it.
- While money-service does not answer, payments wait for the next run that reads the reconciliation.
- A payment-service that cannot reach a money-service that reconciles has no alert of its own; its warning is in the logs.
- A run with nothing to pay reads no reconciliation, so a ledger that is off raises no stop and no alert until a payment waits for settlement.
- The issue says an operator lifts the stop. Only an admin lifts it, which the owner confirmed on 2026-11-30.
- The alert has no value while the `payment` database does not answer, and no Alertmanager sends it anywhere.

## When to decide again

When the settlement site of #315 adds its own role or screens for the stop, when money-service reads the reconciliation in one snapshot, or when an alert needs to reach someone outside Prometheus and Grafana.

## Links

- Issues [#309](https://github.com/chrysaor/JayPay/issues/309), [#162](https://github.com/chrysaor/JayPay/issues/162), [#163](https://github.com/chrysaor/JayPay/issues/163), [#315](https://github.com/chrysaor/JayPay/issues/315)
- [0055](0055-settlement-in-payment-service.md), settlement in payment-service, and [0041](0041-schema-changes-only-go-forward.md), the rule that the schema only goes forward
- [0045](0045-customer-requests-marked-by-the-gateway.md), the header the gateway writes from a customer token
- [0053](0053-rate-limit-fails-open-in-sight.md), the first alert rule in Prometheus
