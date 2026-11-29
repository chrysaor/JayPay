# The smoke test failed when the settlement job ran before its repeated payment

## What happened

`make k8s-smoke` failed once with `the repeated payment answered ... instead of ...`. The two answers were the same payment and differed in `paymentStatus` only: the first said `PAID` and the repeated one `SETTLED`. [#307](https://github.com/chrysaor/JayPay/issues/307).

## Cause

The check compared the answer of the repeated request byte for byte with the first. settlement-service settles every paid payment each 30 seconds, and in the failed run the job ran between the two requests.

## Why the checks missed it

This is the failure of [the history check](2026-11-29-smoke-expected-a-payment-not-yet-settled.md) again. That retrospective fixed the one check that failed and left a rule for checks written later, and nobody read the checks that were already there. The check passes whenever the job does not run in the seconds between the two requests.

## Fix

[#307](https://github.com/chrysaor/JayPay/issues/307): the check takes the repeated answer as the first result when only the status went from `PAID` to `SETTLED`. With 45 seconds put between the two requests on purpose, the smoke test passed.

## What changed so it is caught next time

Every line of `scripts/smoke.sh` that reads `PAID`, `SETTLED` or `paymentStatus` was read for the same assumption. The others read the answer of the request that makes the payment, or already take both statuses. When a check fails on a job that ran in between, the fix reads every check on the same data, not the one that failed.
