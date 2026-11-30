# 0066. The dashboards pick one environment, and Compose metrics show under All

## Release

0.9.0 (unreleased)

## Status

accepted

## Context

[#357](https://github.com/chrysaor/JayPay/issues/357): since decision [0063](0063-observability-in-a-platform-namespace.md) one Grafana shows development, staging and production together, and no query of the three dashboards filtered by environment. Metrics carry the label `namespace` in the cluster and none in Compose. Logs and traces carry `deployment.environment.name` in both, `compose` in Compose.

## Options

The issue asks for a variable on every dashboard and leaves open how Compose shows up:

- Give the Compose scrape targets `namespace: compose`.
- Leave the Compose targets as they are. The variable offers only All there, and All matches a series without the label.

## Decision

The PR took the second. Compose runs one environment, so the variable has nothing to choose there, and the Prometheus configuration of Compose stays as it is. The owner was told on 2026-11-30 and did not ask for the first.

- Each dashboard has the single-select variable `env` with All as `.*`. Prometheus queries match `namespace=~"$env"`, ClickHouse queries match `deployment.environment.name` against `^($env)$`.
- The trace picker filters both its outer query and its `NOT IN` subquery. On one day of Compose data the subquery alone listed 4941 traces of other environments, and the outer query alone used 144 MB against 5 MB for both.
- The step `charts` of `make verify` fails when a dashboard query has no such filter.
- The panel of scrape targets counts the targets that are down. It counted the targets that are up against a fixed 10, which was red with 8 targets in one environment and green with 24 in All.

## What we gave up

- In Compose the metrics have no entry of their own in the variable, while the logs and traces have `compose`.
- A span or a log line without `deployment.environment.name` shows only under All.

## When to decide again

When Compose runs more than one environment, or a dashboard reads a datasource the rule of `charts` does not know.
