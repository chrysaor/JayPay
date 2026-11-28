# 0045. The gateway marks every request of the customer site, and a service refuses a marked request without a member

## Release

0.7.0 (unreleased)

## Status

accepted

## Context

An independent review of [#254](https://github.com/chrysaor/JayPay/pull/254) found three places where the safety of the customer API rests on a single setting ([#255](https://github.com/chrysaor/JayPay/issues/255)):

- The gateway admits a customer access token without checking that it carries `membership_id`, and a service takes a request without `X-JayPay-Member-Id` as a call from another service, which may name any member. The realm refuses an account without the attribute, so no such token exists today. A change of the user profile, an import of users or an identity provider added to the realm would open it.
- The realm `customer` keeps the default client `admin-cli`, which trades a username and a password for a token without the sign-in page and PKCE.
- The route to Keycloak on the customer site, `/realms/customer/` and `/resources/`, is outside the rate limit and the connect timeout of the customer API.

Two facts shaped the choice. The authorization rules of a `SecurityPolicy` in Envoy Gateway 1.10.0 match a claim against a list of values, and the schema has no test for a claim that is present with any value. And the JWT filter of Envoy adds the header of `claimToHeaders` without removing one the client sent, and adds nothing when the claim is missing. With a token without the claim, a member header that the client made up would reach the service.

## Options

For the claim, the issue names two:

- A: refuse a token without the claim at the gateway. Envoy Gateway 1.10.0 cannot express it.
- B: let a service tell a customer request from a service call by something the gateway always sets. It overlaps with [#100](https://github.com/chrysaor/JayPay/issues/100).

For the Keycloak route, the issue asks for the limit of 300 a minute per address, or a record of why not:

- One policy for the API routes and the Keycloak route, with one count. That policy turns every 401 into the JSON error of the API, and would replace a 401 that Keycloak answers.
- A policy of its own for the Keycloak route, with the same limit counted apart.

## Decision

B, and a policy of its own for the Keycloak route.

- A `ClientTrafficPolicy` on the listener `web` removes `X-JayPay-Member-Id` and sets `X-JayPay-Customer-Site`, on every request of the listener, before routing and before the token check. A client cannot send the member id, and cannot drop the mark. The removal on the sign-up route is gone, because this one covers it.
- The token check writes `membership_id` into `X-JayPay-Member-Id` as before.
- `SignedInCustomer` reads the headers of the request. A request with `X-JayPay-Customer-Site` passes only with exactly one member id, equal to every member the request names, and gets 403 `NOT_YOUR_MEMBERSHIP` otherwise. A request without the mark is a call from another service or from the admin console, and passes as before.
- The import of the realm `customer` holds the client `admin-cli` with the direct access grant and every other flow off. `make smoke` expects 400 `unauthorized_client` for a password grant of that client.
- The Keycloak route of the customer site has the connect timeout and, in the cluster, a limit of 300 a minute per address of its own. The Keycloak route of the admin console gets the connect timeout. The staff API has no rate limit, and neither does its Keycloak route.

## What we gave up

- A token without the claim still passes the gateway. The check in the services is the only thing that refuses it.
- One address may send 300 requests a minute to the API and 300 more to Keycloak.
- The names of the two headers are written in the chart values and in `SignedInCustomer`, and nothing checks that they agree.
- A Keycloak that already holds the realm `customer` does not import the changed `customer.json`. Its `admin-cli` keeps the password grant until it is turned off in the admin console or the Keycloak database is recreated.
- A caller that reaches a service port directly can still send both headers. [#100](https://github.com/chrysaor/JayPay/issues/100) covers trust between services.

## When to decide again

When Envoy Gateway can require a claim with any value, which would move the refusal to the gateway. When services stop trusting the network ([#100](https://github.com/chrysaor/JayPay/issues/100)).

## Links

- Issue [#255](https://github.com/chrysaor/JayPay/issues/255), found in the review of [#254](https://github.com/chrysaor/JayPay/pull/254)
- Decisions [0042](0042-rate-limits-of-the-customer-api.md), [0044](0044-customers-sign-in-through-keycloak.md)
