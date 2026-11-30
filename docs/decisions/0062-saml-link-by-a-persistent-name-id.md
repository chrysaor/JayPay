# 0062. The partner realm links a SAML account by a persistent name id

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

The SAML client of the realm `customer` sent the username, which is the email address, as the name id, and the identity provider of the realm `partner` linked its account by that value. A member account that was deleted, and one created again with the same email address, signed in to the old partner account. The review of 0.7.0 found it ([#273](https://github.com/chrysaor/JayPay/issues/273)).

## Decision

The owner chose a persistent id on 2026-11-30.

- The SAML client of the realm `customer` sends the name id format `persistent`. Keycloak makes a `G-` id for each member on the first SAML sign-in and keeps it on the member as the attribute `saml.persistent.name.id.for.<partner realm>`. An account created again has no such attribute and gets a new id.
- The identity provider `jaypay` of the realm `partner` asks for that format and links by it.
- The mapper `saml-username-idp-mapper` keeps the email address as the username of a new partner account.

## What we gave up

- A partner account linked by the email address before this release no longer matches. The next SAML sign-in of that member finds an account with the same email address and asks to confirm the link, which the partner realm cannot complete because it holds no passwords. Deleting those partner accounts lets the next sign-in create them again.
- The id lives only in the realm `customer`. An export of that realm without its user attributes loses every link.

## When to decide again

When the Rust version moves the realms, or when a partner needs to know the same member across realms.
