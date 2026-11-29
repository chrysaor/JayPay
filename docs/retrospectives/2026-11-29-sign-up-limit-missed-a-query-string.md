# The sign-up limit of the cluster did not count a sign-up with a query string

## What happened

The review of the 0.7.0 change found that the limit of 30 sign-ups a minute per address of decision [0042](../decisions/0042-rate-limits-of-the-customer-api.md) counted only a sign-up whose path had no query string. The route of the sign-up takes the request either way, so a query string let sign-ups past the 30, up to the limit of 300 requests a minute that covers every route. It was found by reading the Envoy Gateway 1.10.0 source and was not seen on a running cluster.

## Cause

The chart gave the rule of a named limit the regular expression of the route paths. An `HTTPRoute` matches its regular expression against the path without the query string. Envoy Gateway turns the path of a rate limit rule into a match on the `:path` header, which holds the query string, and a regular expression there has to match the whole value.

## Why the checks missed it

The smoke test of the cluster sent each sign-up of its limit step with the same path and no query string, and the gate validated the fields of the `BackendTrafficPolicy` but never compared what its rule counts with what the route takes. The documentation of the field in the CustomResourceDefinition calls it the request path and does not say that the query string is part of it.

## Fix

The rule matches the route paths followed by an optional query string, [#273](https://github.com/chrysaor/JayPay/issues/273).

## What changed so it is caught next time

- `scripts/check-deploy.py` takes a sample path of every route that a rate limit rule covers and fails when the rule counts it without a query string but not with one. `make verify-selftest` plants a rule without the query string and expects the step to fail.
- The limit step of `scripts/smoke.sh` on the cluster expects 429 for a sign-up with a query string once the limit is reached.
