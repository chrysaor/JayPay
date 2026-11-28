# Compose reported Keycloak healthy before it had started

## What happened

The smoke run of the release workflow for `release/0.7.0` failed on 2026-11-29. The sign-up of the smoke test answered 503 `ACCOUNTS_NOT_AVAILABLE`. The Keycloak log of the run shows the realm `customer` imported half a second after the sign-up and the start completed three seconds after it.

## Cause

The health check of the Compose service `keycloak` read `/health/ready` and looked for the text `UP` anywhere in the answer. A Keycloak that is not ready answers `{"status":"DOWN","checks":[{"name":"Graceful Shutdown","status":"UP"},{"name":"Keycloak Initialized","status":"DOWN"}]}`, which contains `UP`. The container was healthy from its first answer, and `docker compose up --wait` did not wait for Keycloak.

## Why the checks missed it

`make up` returns when every container is healthy, and the smoke test starts after that. A wrong Keycloak check shows only when Keycloak is the last to finish. In the failed run its start took 129 seconds and membership-service was up before it.

## Fix

The health check asks Keycloak for the OpenID configuration of the realms `staff`, `customer` and `partner` and passes when each answer has the status 200. Keycloak answers 503 on that port until its start is complete. On a recreated container the check failed four seconds before the log line `Bootstrap completed` and passed one second after it. [#278](https://github.com/chrysaor/JayPay/issues/278).

With that fix the next run failed one step earlier: the first request of the smoke test got a connection reset from port 8090. The gateway starts after Keycloak is healthy and has no health check, because its image has no shell and no HTTP client, so `make up` returned while its listeners were not open. Until then the wrong Keycloak check had let the gateway start minutes before the last service. `make up` and `make seed` now run `scripts/wait-for-gateway.sh`, which waits until the three sites answer. After each of five recreations of the gateway the three sites answered 200 right after the script returned.

## What changed so it is caught next time

Nothing in the gate tests a health check against a service that is not ready. A health check reads the status of the answer, not a word in its body. [#275](https://github.com/chrysaor/JayPay/issues/275) tracks the gaps of the gate.
