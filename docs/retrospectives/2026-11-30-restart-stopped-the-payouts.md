# A restart of money-service stopped the payouts of a ledger that balanced

## What happened

After #309 reached `develop`, every `make down`, `make up` and restart of money-service left a payout stop with the reason "money-service did not answer the reconciliation of the ledger", while the ledger balanced. An admin had to lift it each time, five times on 2026-11-30 alone. It was found when the smoke test of #310 waited for a payment that never settled.

## Cause

`SettlementService` treated a reconciliation it could not read like one that did not balance, and both stored a stop that only an admin lifts. A restart of money-service is a normal event, so the stop answered an operation and not a fault of the ledger.

## Why the checks missed it

The tests of #309 asserted that an unread reconciliation stops the payouts, which was the decision then. The smoke test runs on a stack that is already up, so no test restarted money-service while a payment waited.

## Fix

A run that cannot read the reconciliation pays nothing in that run, logs a warning and stores no stop. A reconciliation that does not balance still stops the payouts until an admin lifts them. Decision 0056 says so.

## What changed so it is caught next time

`SettlementTest` runs each answer that cannot be read, then a reconciliation that balances, and asserts that the payment settles without a lift.
