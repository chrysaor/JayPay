# 0063. The tools that observe the stack run once in the namespace platform, for every environment

## Release

0.9.0 (unreleased)

## Status

accepted

## Context

[#324](https://github.com/chrysaor/JayPay/issues/324) runs development, staging and production as three namespaces of the local cluster. The Compose stack used about 7.0 GiB on 2026-11-30, measured with `docker stats`, and the requests of one environment in `deploy/envs/local` add up to about 9.4 GiB. Three full copies do not fit in the 14 GiB node on the 16 GiB colima VM. ClickHouse, the Collector, Prometheus and Grafana used about 0.75 GiB of that and request 2 GiB.

## Options

- A. Run ClickHouse, the Collector, Prometheus and Grafana once in a namespace `platform` that every environment sends to, lower the requests and the JVM memory, and give colima 22 GiB.
- A'. Keep the four tools in each environment, and only lower the requests and the JVM memory.
- Share PostgreSQL, Kafka or Keycloak between the environments as well.

## Decision

The owner chose option A on 2026-11-30 as the final form, over A' first and A later, after the measurements above. The owner kept PostgreSQL, Kafka and Keycloak in each environment.

- `deploy/envs/platform` holds the four tools, with its own `gitops.yaml`, Secret and NetworkPolicies. Argo CD syncs it as the ApplicationSet `platform`.
- The services send their traces and logs to `http://otel-collector.platform:4318`.
- The chart renders the job `jaypay` of `prometheus.yml` once for each namespace in `scrapeNamespaces`, with the target `<service>.<namespace>.svc.cluster.local:9080` and the label `namespace`. Compose keeps the file as it is.
- `make network-policy` derives the calls across namespaces from the same sources as before. A caller in another namespace is `<namespace>/<workload>` in `calls.yaml`, and its rule selects both the namespace and the pod. `make k8s-policy-check` tests each namespace with the callers of the others.

This first step keeps one environment, `local` in the namespace `jaypay`. The three environments, the requests, the JVM memory and the `namespace` in the alerts and dashboards follow in #324.

## What we gave up

- The environments share one Prometheus, one ClickHouse and one Grafana. A query or an alert that does not split by `namespace` mixes them.
- A fault of the platform namespace takes the traces, logs, metrics and alerts of every environment at once.

## When to decide again

When a cloud environment exists, where production may need its own tools.
