# 0051. Option B for the service boundaries, starting with a merchant record in payment-service that holds a fee rate and a status

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

A merchant is a member with `corp` set. Nothing holds its fee rate, its payout account or its status ([#135](https://github.com/chrysaor/JayPay/issues/135), finding 1). The member's `valid` and `corp` act as the status: payment-service checks them when it takes a payment, settlement-service does not, so a payout still goes to a merchant that was switched off. membership-service refuses an edit that makes a member invalid with `MEMBERSHIP_MUST_STAY_VALID`, so the one switch left to staff is `corp`, and it stops new payments only.

Every payment stored the one fee rate of `payment.fee-rate-basis-points`. The merchant registers its payout account itself in banking-service, which asks the bank about the account, and settlement-service reads that account on each run.

#135 reviewed whether the eleven services are split along the right lines for a payment service. It found the core split of members, bank integration, wallet and payment sound, and the payment side lacking a merchant, a ledger and a settlement record. The owner chose option B on 2026-11-26 and asked for the record with the first PR of its steps. The first step, [#161](https://github.com/chrysaor/JayPay/issues/161), gives the merchant a model of its own with the fee rate, the payout account and the status, owned by payment-service to start with. A payout must not go to a merchant that was switched off.

## Options

#135 named three:

- A: keep the eleven services and add merchant data, a ledger and a settlement record.
- B: A, plus settlement merged into payment-service, the two reporting services merged into one, and logging-consumer removed.
- C: B, plus a merchant service.

The review recommended B. #161 names the owner of the merchant model and what it holds. This PR chose how:

- Where a payout is held back: payment-service leaves the payments of a switched-off merchant out of `GET /payment/normal-status`, settlement-service skips them from a status in that list, or settlement-service asks membership-service.
- The payout account: it stays the account the merchant registered in banking-service, or staff copy a bank name and an account number into the merchant record.
- The merchants that 0.7.0 paid: the migration gives each one a record, each gets a record at its next payment, or both.

## Decision

- Option B of #135, in these steps: the merchant model (#161), the ledger ([#162](https://github.com/chrysaor/JayPay/issues/162)) and the settlement record with settlement merged into payment-service ([#163](https://github.com/chrysaor/JayPay/issues/163)), then one reporting service ([#164](https://github.com/chrysaor/JayPay/issues/164)), logging-consumer removed ([#165](https://github.com/chrysaor/JayPay/issues/165)), and fewer membership checks with the integration rule ([#166](https://github.com/chrysaor/JayPay/issues/166)). Each step brings its own record.
- A table `merchant` in payment-service holds the member id of the merchant, its fee rate in basis points with the check `merchant_fee_rate_in_range` of 0 to 10000, and its status, `ACTIVE` or `SUSPENDED`, as text without a check of its values ([0048](0048-flyway-changes-the-schema-when-a-service-starts.md)). The migration `V2` adds it.
- `V2` gives every merchant of a stored payment a record with the fee rate of its newest payment and `ACTIVE`. A corporate member without a record gets one at its first payment, at `payment.fee-rate-basis-points` and `ACTIVE`, through `INSERT ... ON CONFLICT DO NOTHING`.
- A payment is charged at the fee rate of its merchant, and the rate is stored on the payment as before. A payment to a switched-off merchant answers 400 `MERCHANT_SUSPENDED`, stores nothing and leaves a failed `PAYMENT_REQUESTED` step.
- `GET /payment/normal-status` leaves out the paid payments of a merchant whose status is not `ACTIVE`. settlement-service pays out only what that list holds, so it does not change. A payment whose merchant has no record, as one taken by 0.7.0 running on the new schema, is listed.
- `GET /merchants/{merchantId}` reads a record. `PUT /merchants/{merchantId}` sets the fee rate and the status, for a corporate member only. The admin gateway admits a viewer to the read and an operator or an admin to the change, and a corporate member's page in the admin console shows both.
- The payout account stays the account the merchant registered in banking-service. The merchant record does not copy it.

## What we gave up

- Options A and C, for the reasons of the review in #135.
- The model of #161 lacks the payout account. A copy in payment-service would have to be entered by staff, would skip the bank check of banking-service, and would be empty for every merchant of 0.7.0, so settlement-service would need two sources.
- A merchant switched off while a settlement run is under way still gets the payouts of that run. A payout the bank did not answer before the switch is asked again only after the merchant is switched on.
- The settlement screen no longer shows the held payments, and nothing lists the merchants or records who changed one and when.
- A member whose `corp` was taken away is refused new payments but still gets the payouts of its paid payments while its record is `ACTIVE`, as before.

## When to decide again

When settlement moves into payment-service (#163), which can read the record and the account in the same run, when the ledger needs a merchant payables account (#162), or when a merchant needs more than one payout account or its own settlement cycle.

## Links

- Issues [#161](https://github.com/chrysaor/JayPay/issues/161), [#135](https://github.com/chrysaor/JayPay/issues/135), [#162](https://github.com/chrysaor/JayPay/issues/162), [#163](https://github.com/chrysaor/JayPay/issues/163)
- [0019](0019-payout-attempts-in-settlement-service.md), the payout attempts of settlement-service
- [0041](0041-schema-changes-only-go-forward.md), the rule that the schema only goes forward, and [0048](0048-flyway-changes-the-schema-when-a-service-starts.md), Flyway
