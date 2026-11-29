# 0053. The rate limit lets a request through when its service fails, and Prometheus raises an alert when it does

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

The limits of decision [0042](0042-rate-limits-of-the-customer-api.md) run in the rate limit service of Envoy Gateway, which keeps its counts in Valkey, with `failClosed: false`. [#290](https://github.com/chrysaor/JayPay/issues/290): `make k8s-smoke` failed once because the gateway let 31 sign-ups through a limit of 30. The statistics of the proxy showed one failed call to the rate limit service, `ratelimit.error: 1`, and one request let through without being counted, `ratelimit.failure_mode_allowed: 1`. Nothing showed it while it happened: Prometheus scraped only the ten services.

## Options

- A: keep failing open. A request passes when the rate limit service or Valkey does not answer.
- B: fail closed. The gateway refuses the request instead.

For A, how the alert shows without a new component, since the stack has no Alertmanager:

- A Prometheus alert rule. Prometheus shows it under Alerts, and Grafana lists it with its state under Alerting, Alert rules, as a rule of the data source Prometheus. Anonymous viewers may read that list.
- A Grafana alert rule from a provisioning file. It needs a contact point to go anywhere, a third file to mount in both stacks, and its query format has no check in the gate.

And how Prometheus finds the proxies of the gateway, which run in the namespace `envoy-gateway-system`:

- A DNS lookup of a headless Service, `gateway-metrics`, that selects the proxies. Each proxy is scraped on its own.
- The Kubernetes API, which needs a ServiceAccount token and a Role for Prometheus.
- A port added to the Service that Envoy Gateway creates. Its name carries a hash, and with more than one proxy each scrape reaches one of them.

## Decision

A, by the owner on 2026-11-29, for these reasons:

- The rate limit service and Valkey run one replica each. Failing closed would turn an outage of either into an outage of sign-up and sign-in.
- Sign-in has a second defence: Keycloak locks an account after five wrong passwords.

The alert is a Prometheus rule, and Prometheus finds the proxies through the headless Service:

- `deploy/envoy-gateway/local/gateway-metrics.yaml` selects the proxies of the Gateway `jaypay/gateway` on port 19001, where Envoy Gateway serves `/stats/prometheus`. The job `gateway` of `infra/docker/prometheus/prometheus.yml` keeps only the series `envoy_cluster_ratelimit_*`.
- `infra/docker/prometheus/alerts.yml` raises `GatewayRateLimitFailedOpen` for each route whose `envoy_cluster_ratelimit_failure_mode_allowed` rose in the last 10 minutes. Envoy creates the counter at the first failed call, already at 1, so the rule also fires for a counter that did not exist 10 minutes before.
- `make verify` checks the configuration with `promtool` and runs `alerts.test.yml`, the tests of the rule.
- The smoke test of the cluster reads the counter of the sign-up route from every proxy before and after its sign-ups. It passes when the requests over the limit are no more than the calls that failed in between, says so, and fails when they are more or when it cannot read the counter.

## What we gave up

- While the rate limit service or Valkey is down, one address can sign up without a limit.
- The alert shows in Prometheus and Grafana only. Nobody is notified until an Alertmanager or a contact point is added.
- The alert does not fire when Prometheus cannot scrape the gateway. The smoke test of the cluster checks that it can.
- After a gap in the data of Prometheus longer than 10 minutes, a counter left from before the gap fires the alert once more.
- The Compose stack has no rate limit, and its Prometheus cannot resolve `gateway-metrics`. It logs the failed lookup every 30 seconds and has no target for the gateway.
- Why the call of #290 failed is not known. See the [retrospective](../retrospectives/2026-11-29-smoke-failed-on-one-uncounted-sign-up.md).

## When to decide again

When a limit becomes the only security control of something, such as the check of a one-time password or the attempts to approve a payment.

## Links

- Issue [#290](https://github.com/chrysaor/JayPay/issues/290)
- Decision [0042](0042-rate-limits-of-the-customer-api.md), the limits
- Decision [0040](0040-gateway-api-with-envoy-gateway.md), the gateway and where its rate limit runs
