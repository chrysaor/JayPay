# The sign-up limit check of the cluster smoke could straddle the start of a minute

## What happened

The cluster smoke test sends 35 sign-ups in a row and expects the gateway to answer 429 after 30. A worker that read the test for #290 suspected that the check fails when the sign-ups straddle the start of a minute. Sent on purpose from second 58 of a minute to second 3 of the next, 35 sign-ups were all let through. Sent within one minute, the 31st was refused. No run of the smoke test is known to have failed this way. [#301](https://github.com/chrysaor/JayPay/issues/301).

## Cause

The rate limit counts in fixed windows of one minute that start with the minute of the clock. The check started wherever in the minute the smoke test had reached it, so about 3 starts in 60 put part of the sign-ups in the next window.

## Why the checks missed it

The check passes on 57 starts of 60, and each run of the cluster smoke starts it once. `make verify` does not start the cluster.

## Fix

[#301](https://github.com/chrysaor/JayPay/issues/301): in the cluster the check waits for the next minute when the current one has less than 25 seconds left. The check leaves sign-up limited for the rest of its minute, so a run started right after another had its first sign-up refused with 429. That sign-up now waits for the next minute and tries once more.

## What changed so it is caught next time

`scripts/test_rate_limit.py` tests how long the check waits for each second of the minute. A check against a limit of a fixed window names the window it runs in before it counts.
