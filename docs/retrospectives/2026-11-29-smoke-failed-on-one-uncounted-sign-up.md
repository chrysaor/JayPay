# The smoke test of the cluster failed when one call to the rate limit service failed

## What happened

`make k8s-smoke` failed once with `the gateway let 31 sign-ups through, more than 30`. The 31 sign-ups went out within three seconds of one minute, so the window of the limit did not roll over. The statistics of the proxy for the route `web-open-membership` showed `ratelimit.error: 1` and `ratelimit.failure_mode_allowed: 1` afterwards. The machine was under the load of a cluster that had just started. The next run passed. [#290](https://github.com/chrysaor/JayPay/issues/290).

## Cause

One call from the proxy to the rate limit service failed, and with `failClosed: false` the proxy let that sign-up through without counting it, as decision [0053](../decisions/0053-rate-limit-fails-open-in-sight.md) keeps it. Why the call failed was not found in #290. The log of the rate limit service showed no error in that minute. The source and the settings left these paths, and [#302](https://github.com/chrysaor/JayPay/issues/302) observed the first: on a fresh cluster 2 of 105 calls to the rate limit service timed out, with no failed connection and no reset, and both requests were let through uncounted. With a timeout of 250 ms the same 105 calls left no timeout.

- The timeout of the call. `deploy/envoy-gateway/local/envoy-gateway-config.yaml` sets no `rateLimit.timeout`. Envoy Gateway 1.10.0 then sets no timeout on the filter, and the rate limit filter of Envoy gives up after its default of 20 ms. A call that takes longer on a busy node fails on the side of the proxy only, which fits a log without an error.
- A restart of the rate limit service. Its container has a memory limit of 64 MiB and a CPU request of 20m, and a call that reaches it while it starts or after it was killed fails.
- The connection to Valkey. Valkey runs one replica with a memory limit of 64 MiB, and a call fails while the rate limit service cannot reach it. The rate limit service would log that error, which the log did not show.

## Why the checks missed it

The limit step of `scripts/smoke.sh` took every sign-up as counted, while the gateway is set to let a request through uncounted. Prometheus did not scrape the gateway, so the failed call left no trace outside the statistics of the proxy, which the run of #290 read by hand. `make verify` does not start the cluster.

## Fix

[#290](https://github.com/chrysaor/JayPay/issues/290): Prometheus scrapes the rate limit counters of every proxy and raises `GatewayRateLimitFailedOpen` when a failed call lets a request through, and the smoke test tells a request let through by a failed call from a limit that did not hold. [#302](https://github.com/chrysaor/JayPay/issues/302): the call has a timeout of 250 ms.

## What changed so it is caught next time

- The smoke test of the cluster reads `envoy_cluster_ratelimit_failure_mode_allowed` of the sign-up route from every proxy before and after its sign-ups. It passes when the failed calls explain the sign-ups over the limit and says how many there were, and fails when they do not or when it cannot read the counter. `scripts/test_rate_limit.py` tests that decision.
- The smoke test checks that Prometheus scrapes every proxy of the gateway in the cluster and that Grafana lists the alert in both stacks.
- `make verify` checks the configuration of Prometheus with `promtool` and runs the tests of the alert, among them the first failed call, which creates the counter at 1.
