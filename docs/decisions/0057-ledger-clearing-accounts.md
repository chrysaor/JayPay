# 0057. The ledger keeps money the bank has not confirmed in two clearing accounts

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

The `BANK` account of the ledger ([0052](0052-double-entry-ledger-in-money-service.md)) is what the ledger computed, not what the bank holds. Two flows put money there that the bank never confirmed: a top-up through `POST /money/increase` that no bank transfer backs, and a bank transfer or a payout the bank has not answered or refuses ([#310](https://github.com/chrysaor/JayPay/issues/310)). The owner decided on 2026-11-29 that 0.8.0 adds two clearing accounts and reports their balances and the age of their oldest item, and that matching the ledger against a bank statement waits for a later release. The brief of this PR asked for the smallest change, no rewrite of a ledger row already written, a schema that the release before still runs on ([0041](0041-schema-changes-only-go-forward.md)), and a settlement that a balance in a clearing account alone does not stop ([0056](0056-payout-stop-on-an-unreconciled-ledger.md)).

## Options

The issue names the two accounts and when money leaves the second. Only one option was recorded for each of the following:

- How money-service tells the credit of a remittance from a direct top-up, which both come through `POST /money/increase`: by the request id `remittance-<id>-increase` and an entry under `remittance-<id>-decrease` that credited the bank by the same amount, so remittance-service sends nothing new for it.
- How money-service learns a bank transfer: remittance-service marks the debit with `"bankTransfer":true` and calls `POST /ledger/transfers/confirm` once the bank confirmed it.
- How a payout passes through the clearing: payment-service records it before it sends the transfer and calls `POST /ledger/payouts/confirm` once the bank confirmed it.
- What to do with the rows written before: keep them as they are.

## Decision

- Two account types, `DIRECT_TOP_UP_CLEARING` and `BANK_TRANSFER_CLEARING`, in `ledger_line.account_type`, which has no check on its values, so there is no migration. Each item is owned by the key of the entry that opened it, the request id of a top-up or of a debit, or `payout:<paymentId>`.
- A direct top-up debits the direct top-up clearing instead of the bank. Nothing closes its items in 0.8.0.
- A decrease with `"bankTransfer":true` credits the bank transfer clearing instead of the bank. `POST /ledger/transfers/confirm` moves it to the bank once under `confirmed:<request id>`. A refused transfer leaves the clearing through its refund, which reverses the debit.
- A payout debits the payables and credits the bank transfer clearing under `payout:<paymentId>` before the transfer is sent, and a payout the ledger did not record is not sent. `POST /ledger/payouts/confirm` moves it to the bank once under `confirmed:payout:<paymentId>`, and answers 409 `PAYOUT_NOT_RECORDED` when no payout was recorded. A payout the bank did not answer stays in the clearing and its payment `PAID`, and the next run sends it under the same request id and confirms it once.
- `GET /ledger/reconciliation` adds `directTopUpClearing` and `bankTransferClearing`, each with `balance` in its own sign, `items` and `oldestItemAgeSeconds`. `difference` becomes `bank + directTopUpClearing.balance - bankTransferClearing.balance - walletBalances - merchantPayables - feeRevenue`. Without the clearing balances in it, every unconfirmed top-up or transfer would be a difference, and the settlement would stop its payouts on it, which the brief ruled out. A balance in a clearing account shows in its own field instead.

## What we gave up

- The entries written before stay where they are. A direct top-up and the opening balances of `V2` stay in the bank, because a `wallet_change` row does not tell a direct top-up from a saga top-up. A payout or a bank transfer recorded before already credited the bank, so its confirmation moves nothing.
- A payout that a payment-service before 0.8.0 recorded without settling the payment, recorded again by 0.8.0, answers `PAYOUT_RECORDED_OTHERWISE` and stays `PAID` for an operator.
- A caller who sends `remittance-<id>-increase` with the amount of a debit it did not make, before remittance-service credits it, is booked against the bank instead of the direct top-up clearing.
- A remittance-service of 0.8.0 that talks to a money-service of 0.7.0 during a rollout gets no answer to the confirmation, and its bank remittances stay `TRANSFERRING` until money-service is upgraded. A remittance-service of 0.7.0 does not mark its bank transfers, so they credit the bank.
- Nothing matches a clearing item with a bank statement, so the items of the direct top-up clearing never close.

## When to decide again

When the ledger is matched against a bank statement, when the wallet page tops up through the saga ([#91](https://github.com/chrysaor/JayPay/issues/91)), or when an item that stays open needs an alert.

## Links

- Issues [#310](https://github.com/chrysaor/JayPay/issues/310), [#162](https://github.com/chrysaor/JayPay/issues/162), [#309](https://github.com/chrysaor/JayPay/issues/309)
- [0052](0052-double-entry-ledger-in-money-service.md), the double-entry ledger, [0056](0056-payout-stop-on-an-unreconciled-ledger.md), the payout stop, and [0041](0041-schema-changes-only-go-forward.md), the rule that the schema only goes forward
