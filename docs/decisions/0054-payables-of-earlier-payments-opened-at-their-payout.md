# 0054. The payables of a payment from before the ledger are opened from the bank with its payout

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

The migration `V2` of money-service opens the ledger with the wallet balances ([0052](0052-double-entry-ledger-in-money-service.md)) and cannot see the payments of payment-service. A payment taken before `V2` and settled after it has no entry that credits the payables of its merchant, so its payout takes those payables below zero by the payout, and they stay there. The totals still balance ([#314](https://github.com/chrysaor/JayPay/issues/314)). Payouts recorded on `develop` before this change already left such accounts below zero.

The same happens to a payment that a payment-service of 0.7.0 debited through a money-service of this release: its debit names no merchant, so its entry credits the bank and not the payables.

## Options

- payment-service reports every payment that is paid and not settled when the ledger opens, and money-service writes one opening entry for each, keyed by the payment. This is the way #314 describes.
- money-service writes the opening entry of a payment when its payout is recorded, in the same transaction and before the payout, when the entry of its debit does not credit the payables of its merchant.

## Decision

The second, because it needs no report, no new call between workloads and no order between a report and the settlement job of settlement-service, which runs every 30 seconds. An opening written in the transaction of the payout cannot come after the payout, and a crash leaves either both or neither.

- payment-service sends `debitRequestId`, the request id of the debit of the payment, with `POST /ledger/payouts`.
- When the entry under that key does not credit the payables of the merchant, money-service records `opening:payment:<paymentId>`, which debits the bank and credits the payables of the merchant by the payout, and then the payout. The key makes a repeat write nothing.
- The counter account is the bank, as for the opening of a wallet in `V2`. The money of a payment that is not paid out is still in the company account, and the `difference` of the reconciliation stays 0.
- The migration `V3` writes the same entry for every payout already recorded whose payment has no such credit, looking for the debit under `payment-<paymentId>-decrease`, the request id that payment-service has given every debit since 0.4.0. A database that 0.7.0 left has no payouts, and `V3` writes nothing there.

## What we gave up

- Until a payment from before `V2` is paid out, the payables and the bank are low by its payout. A payment of a switched-off merchant stays that way until the merchant is switched on and settled.
- The fees of the payments before `V2` are not in the fee revenue.
- money-service trusts the `debitRequestId` it is sent. A wrong one writes an opening for a payment whose payables were already credited.

## When to decide again

When settlement moves into payment-service ([#163](https://github.com/chrysaor/JayPay/issues/163)), or when the payables of a merchant have to be right before its payments are settled.

## Links

- Issues [#314](https://github.com/chrysaor/JayPay/issues/314), [#162](https://github.com/chrysaor/JayPay/issues/162)
- [0052](0052-double-entry-ledger-in-money-service.md), the double-entry ledger in money-service
