# The smoke test failed when the settlement job ran before its history check

## What happened

`make smoke` failed once on 2026-11-29 with "the payments of the member lack the payment" while the fixes of [#271](https://github.com/chrysaor/JayPay/issues/271) were checked on the Compose stack. The runs before and after it passed. The history of the member did list the payment.

## Cause

The check that [#267](https://github.com/chrysaor/JayPay/pull/267) added looks for the payment of the run with the status `PAID`. settlement-service settles every paid payment each 30 seconds. In the failed run the job ran between the payment and the history check, and the row of the payment in the database said `SETTLED`.

## Why the checks missed it

The check passes whenever the job does not run in the seconds between the payment and the history check, which is most runs. It passed in every run until this one. `scripts/seed.py` had the same assumption and was fixed in [#260](https://github.com/chrysaor/JayPay/pull/260), and nobody looked for it in the smoke test then.

## Fix

The check takes the payment as `PAID` or `SETTLED`. The later step of the smoke test still waits for the settlement and checks it. [#271](https://github.com/chrysaor/JayPay/issues/271).

## What changed so it is caught next time

Nothing in the gate catches a check that depends on when a scheduled job runs. A check written after a payment has to name every status the settlement can leave. [#275](https://github.com/chrysaor/JayPay/issues/275) tracks the gaps of the gate.
