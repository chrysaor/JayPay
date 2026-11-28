# 0047. The partner site signs in over SAML through a Keycloak realm of its own

## Release

0.7.0 (unreleased)

## Status

accepted

## Context

[#252](https://github.com/chrysaor/JayPay/issues/252) asks for a test site of an outside channel that signs a visitor in with their JayPay account, once over OIDC and once over SAML. OIDC needs a React app and a Keycloak client. A SAML service provider has to verify a signed response, which a browser app cannot do, so something on the partner's side has to do it.

## Options

- A: the partner is a Keycloak realm of its own. It holds no passwords and signs in at the realm `customer` over SAML, and the partner site signs in at the partner realm.
- B: a Spring Security SAML service, a new workload and a new library.
- C: a ready-made service provider image, a new workload and a new image.

## Decision

- A. The owner picked it on 2026-11-29 from a report of the three options, because it adds no workload, library or image. A was run end to end on the local Keycloak before the report.
- The realm `partner` has the identity provider `jaypay`, which sends SAML requests to the realm `customer` and checks the signature of the answer against the keys that realm publishes in its SAML descriptor. No key is committed.
- The realm `customer` has two more clients: `jaypay-partner-site`, a public OIDC client with PKCE, and a SAML client named after the partner realm. Both release the member id, the name and the email address and no role.
- The gateway has a third listener, port 8094, which serves the partner site and the partner realm and reaches no JayPay service.

## What we gave up

- The SAML side is Keycloak on both ends, so the test shows that the realm `customer` works as a SAML identity provider and not how a service provider of another vendor behaves.
- The partner realm lives in the same Keycloak as the customer and staff realms. A real partner would run its own.
- The partner realm keeps a copy of the name, the email address and the member id of each member who signed in over SAML.

## When to decide again

When a partner with its own SAML software has to be tried, or when the partner realm must not share a Keycloak with the customer realm.

## Links

- Issue [#252](https://github.com/chrysaor/JayPay/issues/252)
- Decision [0044](0044-customers-sign-in-through-keycloak.md), the customer realm
