# The ledger reconciliation read the ledger and the wallets at different moments

## What happened

The worker of [#309](https://github.com/chrysaor/JayPay/issues/309), which makes the settlement of payment-service stop the payouts when `GET /ledger/reconciliation` of money-service shows a `difference`, read in the code that the reconciliation builds its answer from several queries, and opened [#328](https://github.com/chrysaor/JayPay/issues/328). Four smoke runs had not hit it. The reconciliation is on `develop` since [#162](https://github.com/chrysaor/JayPay/issues/162) and in no release.

## Cause

- `LedgerService` runs in a transaction, but at the default isolation of PostgreSQL, `READ COMMITTED`, where each statement takes its own snapshot. `LedgerPersistenceAdapter.reconcile` reads the totals of the ledger with one statement, the mismatched wallets with a second, the sum of the `wallet` table with a third and the unbalanced entries with a fourth.
- A wallet change writes its wallet and its ledger entry in one transaction. When it commits after the first statement and before the third, the answer has the ledger totals from before it and the wallet balances from after it, and `difference` is off by the amount. A payout changes only the ledger, inside the first statement, so it never shows. `mismatchedWalletCount` and `unbalancedEntries` each come from a single statement and stayed right.
- Reproduced by locking the `wallet` table in a transaction, starting the reconciliation, waiting until its read of the wallets waits for the lock, and then topping up a wallet by 10000 in the same transaction and committing. The reconciliation answered a `difference` of -10000 in 5 of 5 runs. A payment of 3000 committed the same way answered a `difference` of 3000, with `mismatchedWalletCount` and `unbalancedEntries` unchanged.

## Why the checks missed it

Every test of `LedgerTest` and the reconciliation check of `make smoke` read the reconciliation while nothing else wrote, and the window between two statements is under a millisecond. The `@Transactional` on the service read as one consistent read, which it is not at `READ COMMITTED`.

## Fix

[#328](https://github.com/chrysaor/JayPay/issues/328): `LedgerService.reconcile` runs in a read-only `REPEATABLE READ` transaction, so all four statements read the snapshot of the first. The test of the reproduction passed 25 of 25 runs, the payment answered a `difference` of 0, and the writers did not change, since each already writes the wallet and the ledger in one transaction.

## What changed so it is caught next time

- `LedgerTest.aTopUpThatCommitsWhileTheReconciliationIsReadShowsNoDifference` commits a top-up between the statements of the reconciliation, without relying on timing.
- A read that builds one answer from several statements, and that something acts on, runs in a `REPEATABLE READ` transaction or as one statement.
- A test of a race between statements holds a lock on the table that the later statement reads, waits in `pg_locks` until the reader waits for it, and commits the write in the transaction that holds it.
