# Two recharge saga tests failed on a loaded machine

## What happened

One `make verify` on a loaded machine failed two tests of `RechargeSagaTest` in money-service, and the next run passed. `aRechargeOfAMemberWithoutAWalletOpensAWalletWithItsAggregate` found the recharge `FAILED` where it expected `SUCCEEDED`. `aRechargeWhoseDeadlineIsLostIsRolledBackOnceWhileSeveralInstancesSweepAtOnce` counted two rollbacks at the fake banking-service where it expected one, which read as a recharge refunded twice. [#320](https://github.com/chrysaor/JayPay/issues/320).

## Cause

- The class runs the saga with a deadline of 3 seconds, so that the tests that wait for the deadline stay short. A recharge that took longer on the loaded machine was failed by its deadline before the saga handled the confirmed charge. With the deadline set to 150 ms the test fails the same way. Ten tests whose outcome comes from an answer of the fakes, a confirmed charge, a refused charge or a refused member, depended on the same 3 seconds.
- The sweep test swept from two threads every 100 ms from the start of the recharge. The saga ignores a sweep until the lost deadline is one sweep period past due, about four seconds later, but the saga event processor loads and saves the saga for each of the about 20 sweeps a second. When it handled them more slowly than they came, they queued. The sweep that ran the deadline sent the rollback, and the confirmation of the fake banking-service was stored behind the queue. The rollback deadline of 2 seconds fired before the processor reached the confirmation, and the saga sent the rollback again, as it does when banking-service has not confirmed a rollback in time.
- Reproduced by making the saga event processor take 100 ms for each `RechargeSweptEvent`: 5 of 5 runs counted two rollbacks, and in each the second came from the rollback deadline, logged as "is not confirmed, so it is sent again", 2 seconds after the first. Without the delay 5 of 5 runs passed.
- The service did not roll the recharge back twice. The second send repeats the first rollback with the same rollback id, and banking-service refunds a charge once for each recharge, under the refund id `recharge-<rechargingRequestId>-refund` (`BankTransferTest.aRollbackReturnsALandedChargeToTheMemberOnce`). The deadline and the sweep did not both run, since the test had cancelled the deadline. If both run, the saga still sends its first rollback once.

## Why the checks missed it

Both failures depend on how fast the machine handles events, and a run on an idle machine is fast enough. The five runs that a new saga test gets before its push were all on an idle machine. The sweep test made its own load: its sweeps were the queue that delayed the confirmation.

## Fix

[#320](https://github.com/chrysaor/JayPay/issues/320): the ten tests whose outcome an answer decides moved to `RechargeSagaAnswersTest`, which runs with the deadline of `application.yml`. Both classes share their fakes through `RechargeSagaFixture`. The test of a charge confirmed after the deadline no longer waits for a later recharge to succeed within 3 seconds. It waits until the saga processor has started the later recharge and the wallet recharge listener has seen an event published after that. The sweep test waits until the lost deadline is due for the sweep and then sweeps once from each of two threads at once, the way each instance sweeps once a period. With the saga event processor slowed by 100 ms for each sweep the new test passed 10 of 10 runs, and by 300 ms 5 of 5, and it fails when a sent rollback does not move the time the sweep waits for. Both classes passed 10 of 10 runs, and 3 of 3 with 14 busy loops on a machine with 14 cores.

## What changed so it is caught next time

- A saga test that expects an outcome an answer decides runs with a deadline that the answer cannot miss. The tests that need a short deadline, a lost deadline or a rollback retry stay in `RechargeSagaTest`.
- A test that counts the sends of a step that is retried after a timeout keeps the events it puts in front of the answer to a few, so the answer is handled long before the timeout.
- A test that fails under load is reproduced by slowing the part it waits on, here a handler interceptor on the saga event processor, before a cause is named.
