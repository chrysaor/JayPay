# A sign-up without a name or an email answered 500

## What happened

`POST /memberships` answered 500 when the request had no `name` or no `email`, while a request without `address` or `password` answered 400 with a code. It was found on 2026-11-29 while checking the Compose stack on `develop` after [#254](https://github.com/chrysaor/JayPay/pull/254), and 0.6.0 shipped with it. The sign-up form of the customer site requires every field, so a browser never sent such a request. A direct call did, through the gateway too, because the sign-up is the one route without a token. `PUT /memberships/{membershipId}` answered 500 the same way without a membership id, a name or an email.

A blank name or email was not refused at all. With the account service of the tests standing in for Keycloak, such a sign-up answered 200.

## Cause

The constructors of `RegisterMembershipCommand` and `ModifyMembershipCommand` checked `name` and `email`, and the second also `membershipId`, with `Objects.requireNonNull`. The `NullPointerException` it throws has no handler in `MembershipErrors`, so it became a 500. Neither constructor looked at a blank value or at the form of the email.

## Why the checks missed it

- [#221](https://github.com/chrysaor/JayPay/pull/221) made membership-service answer 400 for a refused request. It turned the `IllegalArgumentException` of the address and the valid flag into `MembershipRequestRejected` and left the `requireNonNull` lines above them as they were. Its tests covered the two checks it changed.
- Every request of `RegisterMembershipControllerTest` carried a name and an email. Its refusals were a blank address and, after [#91](https://github.com/chrysaor/JayPay/issues/91), a missing password. `ModifyMembershipControllerTest` checked `valid: false` and a blank address only.
- `docs/test-audit.md` listed the refusals that had a test. A field that no test left out had no entry, so it did not show as "none".
- The refused sign-ups of `scripts/smoke.sh` are an email that has an account, a weak password and a missing password. The e2e flow goes through the form, which requires every field.

## Fix

Both commands refuse a missing or blank membership id, name or email with `MembershipRequestRejected`, which answers 400 with `error` and `message` like the other refusals. The sign-up also refuses an email that is not of the form `name@domain.tld`, so it no longer reaches Keycloak. [#257](https://github.com/chrysaor/JayPay/issues/257).

## What changed so it is caught next time

- `RegisterMembershipControllerTest` and `ModifyMembershipControllerTest` send the request once for each field left out, blank and, for the sign-up email, malformed. Each case checks the 400, the code, that the body has only `error` and `message`, and for the sign-up that no account and no member were created. The checks that already answered 400 run through the same test.
- The Register a member row of `docs/test-audit.md` names each field the refusals cover.
