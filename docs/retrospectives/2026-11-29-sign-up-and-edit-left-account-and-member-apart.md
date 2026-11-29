# A failed sign-up or an edit left the Keycloak account and the member apart

## What happened

The review of the 0.7.0 change found on 2026-11-29 that the customer sign-in of 0.7.0 could leave a Keycloak account and its member apart ([#272](https://github.com/chrysaor/JayPay/issues/272)). It was read from the code. 0.7.0 shipped it.

- A sign-up with an address over 255 characters, or with an email whose encrypted form passes 255 characters, created the account and then answered 500. The email answered `EMAIL_TAKEN` from then on, and the sign-in led to a member that did not exist.
- A sign-up whose request for the account timed out answered 503 "nobody was signed up, send the same request again", and the second request answered 409.
- A Keycloak that refused membership-service with 401 or 403 answered 503 with the advice to retry.
- A sign-up held a database connection of a pool of 3 during two Keycloak calls of up to 10 seconds each.
- An edit in the admin console changed the email of the member and not of the account, so the member still signed in with the old address, and another person could sign up with the new one.

## Cause

- `RegisterMembershipService` ran in one transaction and created the account before the commit, where Hibernate inserted the member. A failure of the insert came after the account. Decision [0044](../decisions/0044-customers-sign-in-through-keycloak.md) had judged such a failure rare and harmless.
- `KeycloakAccountAdapter` read every missing answer and every status but 400 and 409 as an outage, whether Keycloak had taken the request or refused membership-service.
- The transaction of the sign-up held its connection, and open-in-view kept it until the request ended.
- `ModifyMembershipService` changed the member and nothing else. The account was written once, at the sign-up.

## Why the checks missed it

- The sign-up tests replaced the account port with a mock that did nothing, and none sent a field that the column could not hold. "Leaves no member" was checked only for a refusal that came before the commit.
- `KeycloakAccountAdapterTest` stated that a 401 from Keycloak was "not a refusal of the account" and expected an outage, which pinned the retry advice as intended.
- The edit tests checked the refusals of the form only. The smoke test edits a member with its own values, so a change that missed the account could not show.
- No test looked at the pool while the account was created.

## Fix

The member is stored first and removed when no account was made. A request for the account that got no answer is settled by looking for an account that names the member. A refusal of membership-service answers 500 `ACCOUNTS_REFUSE_THE_SERVICE`. The edit changes the account before the member. No database connection is held during the Keycloak calls. Decision [0050](../decisions/0050-member-stored-before-its-account.md), [#272](https://github.com/chrysaor/JayPay/issues/272).

## What changed so it is caught next time

- `RegisterMembershipControllerTest` checks that the member is stored when the account is created, that no connection of the pool is in use at that moment, that an email whose encrypted form passes 255 characters is stored, and each outcome of a request for the account that got no answer.
- `ModifyMembershipControllerTest` checks that an edit changes the account, that a refusal or an outage of Keycloak changes no member, and that no connection is in use while the account is changed.
- `KeycloakAccountAdapterTest` checks the lookup by `membership_id`, the change of the account, a request that times out, and that 401 and 403 are a refusal of the service.
