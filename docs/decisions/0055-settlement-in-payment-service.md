# 0055. payment-service settles the paid payments and keeps one payout row for each transfer, with the payments it covers

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

settlement-service was a Spring Batch job that read the paid payments from `GET /payment/normal-status` on payment-service, paid each payout through firm banking and called `POST /payment/finish-settlement` back. It kept one `payout_attempt` row per payment in its own database `settlement` ([0019](0019-payout-attempts-in-settlement-service.md)), so nothing held a payout with the payments it covered next to the payments themselves. The review in [#135](https://github.com/chrysaor/JayPay/issues/135) found the settlement record missing, and the owner chose option B on 2026-11-26, which merges settlement into payment-service. [#163](https://github.com/chrysaor/JayPay/issues/163) is that step: one row per payout with the payments it covers, settlement as a batch module of payment-service, and the settlement-service workload removed from `compose.yaml`, `deploy/`, `docs/services.md` and the diagrams.

## Options

The issue names the step and the record. This PR chose the shape of the record and how the batch runs:

- One table `payout` with one row per transfer, and a table `payout_payment` that links a payout to the payment and the attempt it covers. Chosen.
- The attempt columns of `payout_attempt` moved onto `payment`, or one row per payment as before. Rejected in this PR: a payout that covers more than one payment, the row per payout of #163, would need another table later.
- A payout row without a link table, keyed by the payment. Rejected in this PR for the same reason.
- Spring Batch moved into payment-service with its tables. Rejected in this PR: payment-service already runs its sweep on the Spring scheduler, and the batch has one step, so the scheduler runs it without a new library or the Spring Batch tables in the `payment` database.

## Decision

- payment-service runs the settlement every `payment.settlement.every`, 30 seconds, on the Spring scheduler of its sweep, with two threads so neither waits for the other. It reads the paid payments that `GET /payment/normal-status` lists, the merchant's account from banking-service, sends the payout through firm banking, records it with `POST /ledger/payouts` and settles the payment, in process. The steps, log lines and flow records are those of settlement-service. The flow records now carry the service `payment-service`.
- The migration `V3` adds `payout`, with `request_id` unique, `merchant_id`, `amount`, `bank_name`, `bank_account_number`, `payout_status`, `requested_at` and `answered_at`, and `payout_payment`, with the key `(payment_id, attempt)` and an index on `payout_id`. `payout_status` is `UNCONFIRMED`, `PAID` or `REFUSED`, as text without a check of its values ([0048](0048-flyway-changes-the-schema-when-a-service-starts.md)). The check `payout_amount_not_negative` stays.
- A run stores the attempt before it sends the transfer, the payout and its link in one `INSERT ... ON CONFLICT (request_id) DO NOTHING`, and reads back the newest attempt of the payment. The bank's answer moves the payout out of `UNCONFIRMED` once, with `answered_at`, through an update on `payout_status = 'UNCONFIRMED'`. An unanswered transfer stays `UNCONFIRMED` until a later run gets the answer, so a crash, a retry or a concurrent run converges on one transfer per request id.
- The request ids stay `settlement-<paymentId>` for attempt 1 and `settlement-<paymentId>-<attempt>` after it, and the rules of 0019 for the next attempt stay, so a payout sent by 0.7.0 keeps its id and banking-service answers it as a repeat.
- `GET /payment/normal-status` and `POST /payment/finish-settlement` stay, so the admin console's settlement list keeps working and a settlement-service of 0.7.0 still works against payment-service during a rollout or a rollback.
- settlement-service, its image, its Compose service, its values in `deploy/`, its NetworkPolicy, its Prometheus target and the Spring Batch entry of the version catalog are removed. payment-service gets `SERVICE_BANKING_URL`. Its memory limit stays `512m`.
- The database `settlement` and its `payout_attempt` rows stay. `01-databases.sql` still creates it, and nothing drops it, so 0.7.0 runs on it again after a rollback.

## What we gave up

- The attempts of 0.7.0 are not copied. payment-service starts each payment it finds `PAID` at attempt 1. A payment whose payout 0.7.0 sent to an account the merchant has changed since gets `REQUEST_ID_REUSED` from banking-service and stays `PAID` with an `UNCONFIRMED` payout for an operator. Nothing is paid twice, as in the lost-table case of 0019.
- After a rollback to 0.7.0, its `payout_attempt` misses the attempts that payment-service made. A payment that payment-service moved to a later attempt is asked again at the older one, which banking-service answers as a repeat or with `REQUEST_ID_REUSED`. Nothing is paid twice.
- A run on payment-service and one on a settlement-service of 0.7.0 at the same time may each hold their own attempt for a payment. banking-service sends one transfer per request id, so a payment is still paid once.
- `payout_payment` links one payment per payout. Paying several payments in one transfer needs a change to the run, not to the tables.

## When to decide again

When one payout should cover several payments, when the settlement site of [#315](https://github.com/chrysaor/JayPay/issues/315) needs totals the tables cannot give, when a refused payout should be retried without an account change, or when the database `settlement` can be dropped after the last release that could roll back to 0.7.0.

## Links

- Issues [#163](https://github.com/chrysaor/JayPay/issues/163), [#135](https://github.com/chrysaor/JayPay/issues/135), [#138](https://github.com/chrysaor/JayPay/issues/138)
- [0019](0019-payout-attempts-in-settlement-service.md), the payout attempts of settlement-service, and [0051](0051-merchant-model-in-payment-service.md), option B of #135
- [0041](0041-schema-changes-only-go-forward.md), the rule that the schema only goes forward
