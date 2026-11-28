# The sign-up form trimmed the password and marked the email as verified

## What happened

Two defects of the customer sign-in of 0.7.0 were found on 2026-11-29 by the review of the whole 0.7.0 change, before the release. Both were on `develop` since [#254](https://github.com/chrysaor/JayPay/pull/254), and no release shipped them.

- The sign-up form of the customer site cut the spaces from both ends of the password before it sent it. A member who typed a password with a space at an end got an account with another password, and the Keycloak sign-in page, which trims nothing, refused the password as typed. The realm offers no password reset.
- membership-service created the Keycloak account with the email address marked as verified, although nobody verifies it. The partner test site received `email_verified: true`, and the partner realm was set to trust the address.

## Cause

- `SignUp.tsx` read every field with `form.text()`, which trims. That is right for the name, the email and the address and wrong for a password.
- `KeycloakAccountAdapter` passed `true` for `emailVerified`, and `partner.json` set `trustEmail` to `true`.

## Why the checks missed it

- The sign-up tests typed a password without spaces at its ends, and so do the smoke test and the browser test, which make their passwords themselves.
- `KeycloakAccountAdapterTest` checked the fields of the account request it cared about and not `emailVerified`. Nothing read the claim until the partner test site showed the claims of the token, and its tests check the member id, the name and the email.
- `docs/services.md` already said that the email address is not verified. Nothing compared that sentence with the account request.

## Fix

The form sends the password as typed. The account is created with the email address not verified, and the partner realm does not trust it. [#271](https://github.com/chrysaor/JayPay/issues/271).

## What changed so it is caught next time

- `SignUp.test.tsx` types a password with a space at each end and checks the request body.
- `KeycloakAccountAdapterTest` checks `emailVerified` in the account request.
- The other findings of the review are in [#272](https://github.com/chrysaor/JayPay/issues/272), [#273](https://github.com/chrysaor/JayPay/issues/273), [#274](https://github.com/chrysaor/JayPay/issues/274) and [#275](https://github.com/chrysaor/JayPay/issues/275).
