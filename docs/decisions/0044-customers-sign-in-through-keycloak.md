# 0044. Customers sign in through Keycloak, and the gateway names the member of a request

## Release

0.7.0

## Status

accepted

## Context

The customer site called membership, banking, money, payment and remittance without any authentication. A member id was enough to sign in, and a top-up, a remittance and a payment took the member from the request body, so anyone could read and change any member. [#91](https://github.com/chrysaor/JayPay/issues/91) asks for a sign-in after which a request can only touch that customer's own data, with the gate where the admin gate sits, so the services do not each grow their own check.

Keycloak already holds the staff accounts ([0010](0010-staff-sign-in-through-keycloak.md)), and the gateway already checks the staff token ([0040](0040-gateway-api-with-envoy-gateway.md)). Three things were open, and the owner got a report with the options of each.

## Options

Who creates the Keycloak account of a new member:

- A: membership-service. The sign-up form gains a password, and membership-service creates the member and, through the Admin API, the account with the member id as an attribute. The sign-up is one step and a member and an account are one to one. membership-service depends on Keycloak for a sign-up, and the password passes through it once.
- B: the registration page of Keycloak. The password never passes through JayPay code. An account can exist without a member, the member id still has to be written through the Admin API, and the sign-up fields are split over two pages.
- C: no member id in the token. Every customer request costs one more call to membership-service.

How the browser signs in:

- A: the sign-in page of Keycloak, the Authorization Code flow with PKCE, as the admin console does. The password does not pass through the site, Keycloak limits the attempts, and both sites share one piece of code. The page looks like Keycloak unless a theme is written.
- B: a form on the site that sends the password to the token endpoint. The page stays on the site. The grant is not part of OAuth 2.1, and a second factor cannot be added later.

Where "only my own data" is enforced:

- A: the gateway checks the token and passes the member id on in a header. The check sits where the admin check sits, and no security library returns to the services. A caller that reaches a service port directly can make the header up, which [#100](https://github.com/chrysaor/JayPay/issues/100) covers.
- B: each of the five services checks the token itself. A direct call is refused too. Two libraries return to five services, and the calls between services need a token of their own.

## Decision

A, A and A. The owner picked the recommended option of each and asked for a theme so that the sign-in page looks good.

- The realm `customer` holds the customer accounts, with the password policy and the brute force protection of the staff realm. Its `frontendUrl` is the address of the customer site, so its sign-in page and the issuer of its tokens are on port 8090 while the staff realm stays on 8091.
- `POST /memberships` takes a password. membership-service stores the member and creates the account in one transaction, so a sign-up that Keycloak refuses or cannot answer leaves no member. The realm refuses an account without `membership_id`. Since decision [0050](0050-member-stored-before-its-account.md) the member is stored first in a transaction of its own and removed when no account was made.
- The customer site sends a visitor to the sign-in page of Keycloak. The flow lives in `frontend/packages/api/src/oidc.ts`, which the admin console uses too.
- The gateway checks the token on every customer route except the sign-up, admits only an access token of the client `jaypay-customer-site`, and writes the claim `membership_id` into the header `X-JayPay-Member-Id`. Since decision [0045](0045-customer-requests-marked-by-the-gateway.md) it removes a value the client sent before the check, on every route of the site.
- A service compares the header with the member ids of the request and answers 403 `NOT_YOUR_MEMBERSHIP` when one differs. A request without the header is a call from another service and passes as before. Decision [0045](0045-customer-requests-marked-by-the-gateway.md) replaces the header with a mark that the gateway sets as the sign of a customer request.
- The sign-in, token refresh, token check and member-of-a-token endpoints of membership-service, its signing key `JWT_SECRET` and the jjwt library are gone.
- The login theme `jaypay` gives the Keycloak pages of both realms the colours, the font and the card of the sites.

One point differs from the report. The report had the services read the member id from the header in place of the body. The services compare instead, so the calls between services and the internal API keep their shape. What a customer can reach is the same.

## What we gave up

- A sign-up needs Keycloak. While it does not answer, a sign-up gets 503 and nobody is signed up.
- The password passes through membership-service once. It is not stored or logged there.
- When the account was created and the commit of the member then fails, the account stays without a member. It cannot sign in to anything, because no member has its id. [#272](https://github.com/chrysaor/JayPay/issues/272) found that this was not so: its email answered `EMAIL_TAKEN` for good and its sign-in led to a member that does not exist. Decision [0050](0050-member-stored-before-its-account.md) stores the member before the account.
- A service port that is reached directly still trusts the header, or its absence. [#100](https://github.com/chrysaor/JayPay/issues/100) covers trust between services.
- The limit of 30 a minute from decision [0042](0042-rate-limits-of-the-customer-api.md) now covers the sign-up only. The sign-in is a Keycloak page, and the realm locks an account after five wrong passwords.
- The gateway does not check that a token carries `membership_id`, because a `SecurityPolicy` cannot ask for a claim with any value. Decision [0045](0045-customer-requests-marked-by-the-gateway.md) has the services refuse such a token, turns off the password grant of the default client `admin-cli` of the realm, and puts the Keycloak route of the customer site under a limit of 300 a minute per address of its own ([#255](https://github.com/chrysaor/JayPay/issues/255)).
- The column `refresh_token` of the member table stays and is no longer written. Removing it is a change for a later release, as decision [0041](0041-schema-changes-only-go-forward.md) asks.
- A Keycloak that already holds the staff realm does not import a changed `staff.json`, so its sign-in page keeps the default theme until the realm's login theme is set to `jaypay` in the admin console or the Keycloak database is recreated.

## When to decide again

When services stop trusting the network ([#100](https://github.com/chrysaor/JayPay/issues/100)), which is when a service would check the token itself. When a customer has to prove the email address or reset a password, which the registration and the email settings of Keycloak are for.

## Links

- Issue [#91](https://github.com/chrysaor/JayPay/issues/91)
- Decisions [0010](0010-staff-sign-in-through-keycloak.md), [0040](0040-gateway-api-with-envoy-gateway.md), [0041](0041-schema-changes-only-go-forward.md), [0042](0042-rate-limits-of-the-customer-api.md)
