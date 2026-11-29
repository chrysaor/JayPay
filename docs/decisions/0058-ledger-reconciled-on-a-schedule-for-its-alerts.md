# 0058. money-service reconciles the ledger every minute, and Prometheus raises an alert when it is off or stops

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

money-service computes the reconciliation of the ledger only when `GET /ledger/reconciliation` is called ([0052](0052-double-entry-ledger-in-money-service.md)), and payment-service calls it only when a settlement run has a payment to pay ([0056](0056-payout-stop-on-an-unreconciled-ledger.md)). A ledger that goes off while nothing waits for settlement raised nothing. The issue asks Prometheus to raise an alert when the difference is not 0, when an entry does not balance, and when the reconciliation has not run for longer than its interval, the way `GatewayRateLimitFailedOpen` is raised ([#311](https://github.com/chrysaor/JayPay/issues/311), [0053](0053-rate-limit-fails-open-in-sight.md)). The brief of this PR asked to weigh the cost of summing the whole ledger at each scrape and an alert that stays silent when the value is missing, and to add no library.

## Options

- A gauge that reconciles at each scrape, the way `jaypay_settlement_payouts_stopped` reads the payout stop. Prometheus scrapes every 10 seconds, so the database would sum every ledger line and join every wallet six times a minute for each replica, inside the 5 second scrape timeout. A reconciliation that fails at a scrape gives the gauge no number, which no rule compares, so the alert would stay silent, and the rule could not tell a reconciliation that stopped from one that ran.
- A scheduled reconciliation that keeps its answer and the time it succeeded, which the gauges read. The cost is one reconciliation a minute for each replica. A reconciliation that stops leaves the time of the last success behind, and a rule compares that time with now.

## Decision

The scheduled reconciliation.

- At start and every `money.ledger.reconcile.every`, 60 seconds, money-service reconciles the ledger in the same `REPEATABLE READ` transaction as the endpoint and keeps the answer.
- The gauges `jaypay_ledger_difference`, `jaypay_ledger_mismatched_wallets`, `jaypay_ledger_unbalanced_entries`, `jaypay_ledger_clearing_oldest_item_age_seconds{account}` and `jaypay_ledger_reconciled_timestamp_seconds` read the last answer that succeeded. They are registered with the first success, so before it they do not exist, and a reconciliation that fails changes none of them.
- `LedgerDoesNotReconcile` fires while the difference or the count of mismatched wallets is not 0. The mismatched wallets are in it because they also stop the payouts, and two wallets changed by opposite amounts leave the difference at 0.
- `LedgerEntryUnbalanced` fires while an entry does not balance.
- `LedgerNotReconciled` fires when `time() - max(jaypay_ledger_reconciled_timestamp_seconds) > 120 or absent(jaypay_ledger_reconciled_timestamp_seconds)` holds for 3 minutes, which is no success for 5 minutes, or 3 minutes without any money-service that reports one. The `absent` part covers a money-service that is down or has not reconciled once since it started. `max` makes one replica that reconciles enough, because each replica reconciles the same database.
- The age of the oldest clearing item is a gauge without an alert. A balance in a clearing account is normal, the items of the direct top-up clearing never close in 0.8.0 ([0057](0057-ledger-clearing-accounts.md)), and the issue names no age at which an item of the bank transfer clearing needs action.

## What we gave up

- Each replica reconciles the whole ledger every minute.
- A ledger that goes off shows in the alert up to a minute and a scrape later, and the age of a clearing item is its age at the last reconciliation.
- At the first start of a stack, `LedgerNotReconciled` can fire if money-service needs more than 3 minutes after Prometheus to reconcile once.
- No Alertmanager sends any of the alerts anywhere.

## When to decide again

When an owner names an age at which an open item of the bank transfer clearing needs an alert, when the ledger grows so that one reconciliation a minute costs too much, or when the bank statement is matched against the ledger.

## Links

- Issues [#311](https://github.com/chrysaor/JayPay/issues/311), [#162](https://github.com/chrysaor/JayPay/issues/162), [#309](https://github.com/chrysaor/JayPay/issues/309), [#310](https://github.com/chrysaor/JayPay/issues/310), [#328](https://github.com/chrysaor/JayPay/issues/328)
- [0053](0053-rate-limit-fails-open-in-sight.md), the first alert rule, [0056](0056-payout-stop-on-an-unreconciled-ledger.md), the payout stop, and [0057](0057-ledger-clearing-accounts.md), the clearing accounts
