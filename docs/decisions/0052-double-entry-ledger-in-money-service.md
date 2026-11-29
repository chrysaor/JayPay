# 0052. A double-entry ledger in money-service, written with each wallet change, with the company account as its one bank account

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

A payment lowers the customer's wallet, and the amount owed to the merchant and the fee exist only as columns of the `payment` row. Nothing shows that the wallet balances plus what the merchants are owed equal the money in the bank ([#135](https://github.com/chrysaor/JayPay/issues/135), finding 2). Step 2 of option B ([0051](0051-merchant-model-in-payment-service.md)), [#162](https://github.com/chrysaor/JayPay/issues/162), asks for accounts for the wallets, the merchant payables, the fee revenue and the bank, with every payment, top-up, remittance and payout as balanced entries, and for one definition of the company account.

The corrections of #135 found that payouts and bank remittances go from settlement-service and remittance-service straight to banking-service, and that the debit of a payment carries no merchant and no fee. The ledger needs new calls into money-service or a home that sees both the wallet and the bank movements. [0020](0020-company-account-owned-by-banking-service.md) already made banking-service the owner of one company account that every charge goes into and every remittance and payout leaves.

## Options

- How the ledger learns of an event: entries written by money-service in the transaction of each wallet change, with new calls for what money-service does not see, or a home that sees the wallet and the bank movements, such as a consumer of events from banking-service.
- What the bank account of the ledger is: one account for the company account of 0020, or one per bank account or per purpose.
- How a remittance between two members is booked: through the bank account, or through an account of its own for money on its way.
- Who records a payout: settlement-service with a new call into money-service, or payment-service when settlement-service finishes the settlement.
- The wallets and payments stored before: an opening entry for each wallet in the migration, or a ledger that starts empty.
- Where the reconciliation is read: on the service port, or also through the admin gateway with a screen in the admin console.

## Decision

The smallest change of each pair:

- money-service writes every entry, in the same transaction as the wallet change it records. Accounts are a kind, `WALLET`, `MERCHANT_PAYABLES`, `FEE_REVENUE` or `BANK`, and an owner, the member for a wallet and for the payables of a merchant. A line holds an amount that is positive for a debit and negative for a credit, and an entry with lines that do not add up to 0 cannot be built. The key of an entry is unique: the request id of the wallet change, `payout:<paymentId>` or `opening:<membershipId>`, so a request id that a caller chose cannot take the key of a payout or an opening.
- `BANK` is the company account of 0020. The ledger does not copy its number.
- An increase debits the bank and credits the wallet, and a decrease does the reverse, so the debit and the credit of a remittance between members meet in the bank account, and remittance-service does not change. The debit of a payment names `merchantId` and `fee`, and credits the payables of the merchant and the fee revenue. A refund reverses the lines of the decrease it gives back.
- payment-service records the payout with `POST /ledger/payouts` in `POST /payment/finish-settlement`, before it marks the payment settled. It already calls money-service, so no call between workloads is added, and the call stays where #163 moves settlement.
- The migration `V2` gives every wallet with a balance an opening entry from the bank.
- `GET /ledger/reconciliation` answers on the service port of money-service, and `make smoke` checks with it that the bank equals the wallet balances, the payables and the fee revenue, and that no wallet differs from its account.

## What we gave up

- The bank account is what the ledger records, not a balance of the bank. A direct top-up records money that no transfer brought, and an unfinished remittance between members shows as money out of the bank. A consumer of the bank movements would see the real transfers but would not share a transaction with the wallet.
- Payments, fees and payouts before `V2` are not in the ledger. A payment paid out after `V2` makes the payables of its merchant negative, until [0054](0054-payables-of-earlier-payments-opened-at-their-payout.md) opens them with its payout.
- A wallet change made by a money-service of 0.7.0 on the new schema has no entry. The reconciliation shows it as a `difference` and a mismatched wallet, and nothing corrects it. A payout settled by a payment-service of 0.7.0 is missing as well, and the `difference` does not show it.
- While money-service runs 0.7.0 next to a payment-service of this release, `POST /ledger/payouts` answers 404, so `POST /payment/finish-settlement` answers 503 and the paid payments stay `PAID` until money-service is upgraded. No payout is sent twice.
- The admin console cannot read the reconciliation.

## When to decide again

When settlement moves into payment-service ([#163](https://github.com/chrysaor/JayPay/issues/163)), when a balance of the bank can be read to compare with the bank account, or when an operator needs to correct a mismatch.

## Links

- Issues [#162](https://github.com/chrysaor/JayPay/issues/162), [#135](https://github.com/chrysaor/JayPay/issues/135), [#140](https://github.com/chrysaor/JayPay/issues/140), [#163](https://github.com/chrysaor/JayPay/issues/163)
- [0020](0020-company-account-owned-by-banking-service.md), the company account owned by banking-service
- [0041](0041-schema-changes-only-go-forward.md), the rule that the schema only goes forward
- [0051](0051-merchant-model-in-payment-service.md), option B and the merchant record
