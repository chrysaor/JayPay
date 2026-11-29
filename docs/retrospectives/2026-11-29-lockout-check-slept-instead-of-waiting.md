# The lockout check of the smoke test failed when Keycloak locked the account early

## What happened

`make k8s-smoke` failed twice in about six runs on fresh clusters with `Keycloak counted fewer than five failures`. Keycloak reported the account as locked with 4 failures in one run and 2 in the other. The Compose stack never showed it. [#303](https://github.com/chrysaor/JayPay/issues/303).

## Cause

The staff realm locks an account for 60 seconds when two failures are recorded less than `quickLoginCheckMilliSeconds` (1000) apart, whatever their count, and a sign-in on a locked account is refused without being counted. Two wrong passwords sent at the same moment on the Compose stack gave the same answer as the failed runs: locked with 2 failures, and the later wrong passwords left the count at 2.

The check slept two seconds between its wrong passwords and took that as two seconds between the records. Why two records came within a second on the cluster was not found. Either Keycloak recorded a failure late, or a wrong password reached it twice.

## Why the checks missed it

The check passes whenever Keycloak records each failure within a second of the request, which is every run on the Compose stack and most on the cluster. `make verify` does not start a stack.

## Fix

[#303](https://github.com/chrysaor/JayPay/issues/303): after each wrong password the check waits until Keycloak reports that many failures, then waits two seconds and sends the next.

## What changed so it is caught next time

The check fails with the counts when Keycloak reports more failures than wrong passwords were sent, which is what a request that arrived twice would look like. A check of something another system records waits for the record, not for a time.
