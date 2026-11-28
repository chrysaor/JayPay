# 0046. Another member is shown only the name

## Release

0.7.0 (unreleased)

## Status

accepted

## Context

[#258](https://github.com/chrysaor/JayPay/issues/258) asks the customer site to show whom money goes to: the name of a member id before a remittance, the names in the history, and a list of merchants to pay. Decision [0044](0044-customers-sign-in-through-keycloak.md) made `GET /memberships/{membershipId}` answer only the member it names, so a member could no longer read anything about another member. That answer also carries the email and the address.

## Options

Only one option was recorded: two reads that any signed-in member may call and that carry the name and nothing more.

## Decision

- `GET /memberships/{membershipId}/name` answers `membershipId`, `name` and `corp` of a valid member, and 404 `MEMBERSHIP_NOT_FOUND` for a member that does not exist or is not valid.
- `GET /memberships/merchants` lists the valid corporate members with the same three fields.
- Neither answer carries the email, the address or the valid flag, and neither decrypts the email. `GET /memberships/{membershipId}` still answers only the member itself.
- The reasons the owner gave: confirming a recipient needs the name, and the email and the address are only for the member themselves.

## What we gave up

- Any signed-in member learns whether a member id exists, its name and whether it is a corporate member. Member ids are numbers, so they can be tried one after another, up to the rate limit of decision [0042](0042-rate-limits-of-the-customer-api.md) in the cluster and without a limit on Compose.
- A member who is no longer valid has no name to show, and the history names them by the member id.

## When to decide again

When a member must be able to hide their name from other members, or when a recipient is found by something other than the member id.

## Links

- Issue [#258](https://github.com/chrysaor/JayPay/issues/258)
- Decision [0044](0044-customers-sign-in-through-keycloak.md), the member of a request and the 403 for another member
