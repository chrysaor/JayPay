# 0050. A sign-up stores the member before its account, and an edit changes the account before the member

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

Decision [0044](0044-customers-sign-in-through-keycloak.md) had membership-service store the member and create its Keycloak account in one transaction, so that a sign-up Keycloak refused or did not answer left no member. The review of 0.7.0 found five ways in which the account and the member still came apart ([#272](https://github.com/chrysaor/JayPay/issues/272)):

- The insert of the member ran at the commit, after the account call. An address over 255 characters, or an email whose encrypted form passes 255 characters, failed the insert and left an account without a member. Its email then answered `EMAIL_TAKEN` for good, and its sign-in led to a member that does not exist. 0044 said such an account signs in to nothing, which is not so.
- A Keycloak answer that timed out gave 503 with "nobody was signed up, send the same request again", although Keycloak may have created the account. The second request then answered 409.
- A 401 or 403 from Keycloak, which a retry cannot fix, also answered 503 with the advice to retry.
- The transaction held one of the 3 database connections of the pool ([0033](0033-three-postgres-connections-per-service.md)) during two Keycloak calls of up to 10 seconds each.
- An edit in the admin console changed the name and the email of the member and not of the account, so the member still signed in with the old address and another person could sign up with the new one. The edit did not check the form of the email.

The target of #272: a failed sign-up leaves neither an account nor a member, the answers say what happened, and the member and the account agree after an edit.

## Options

#272 names no options. This PR weighed these:

- Order of a sign-up. A: store the member in its own transaction, create the account, and remove the member when no account was made. B: keep one transaction and flush the insert before the account call, which still holds the connection during the calls and still leaves the account when the commit fails. C: create the account first and the member after it, and delete the account when the insert fails, which needs the member id before the insert and a delete that can fail too.
- A request for the account that got no answer. A: ask Keycloak for an account that names the member. B: delete any such account and answer 503. C: send the request again, which answers 409 when the first one went through.
- The edit. A: change the account with the member. B: the console stops changing the email and the name.

## Decision

A, A and A.

- A sign-up stores the member in a transaction of its own and then creates the account, with no transaction and no database connection held during the Keycloak calls. `spring.jpa.open-in-view` is off in membership-service, because with it the request kept the connection after the insert had committed.
- When Keycloak refuses the account or cannot be reached, the member is removed and the answer is as before: 409 `EMAIL_TAKEN`, 400 `PASSWORD_REFUSED` or `ACCOUNT_REFUSED`, or 503 `ACCOUNTS_NOT_AVAILABLE`.
- When the request for the account got no answer, membership-service looks for an account whose `membership_id` is the new member. Found, the sign-up went through. Not found, the member is removed and the answer is 503 `ACCOUNTS_NOT_AVAILABLE`. When the lookup gets no answer either, the member stays, because the account may name it, and the answer is 503 `ACCOUNT_NOT_CONFIRMED`. Sending the same sign-up again then answers 409 when the account exists.
- A 400, 401 or 403 for the service token and a 401 or 403 from the Admin API answer 500 `ACCOUNTS_REFUSE_THE_SERVICE`, which says an operator has to fix the client of membership-service.
- An edit changes the email, the username and the first name of the account that names the member, and then the member. When Keycloak refuses the change, cannot be reached or does not answer, the member is not changed: 409 `EMAIL_TAKEN`, 503 `ACCOUNTS_NOT_AVAILABLE` or 503 `ACCOUNT_NOT_CONFIRMED`. The change of the account replaces the same fields each time, so the same edit sent again settles both. A member without an account, from before 0.7.0, is changed alone.
- The edit checks the form of the email as the sign-up does. Both refuse a name or an address over 255 characters with 400 `NAME_TOO_LONG` or `ADDRESS_TOO_LONG`, and the column `email` holds text of any length, so the encrypted form of any address fits.

## What we gave up

- When the request for the account and the lookup after it both get no answer, the member stays and may have no account. Nothing removes it later.
- A lookup that finds no account while Keycloak still works on the request that timed out leaves that account without a member once Keycloak finishes it.
- When the account of an edit was changed and the member then cannot be stored, the two differ until the same edit is sent again.
- A sign-up that is undone leaves a gap in the member ids, and the member exists for the time of the Keycloak call.

## When to decide again

When a member without an account or an account without a member shows up in a running stack, which would ask for a sweep that compares the two. When a customer can change their own email, which would go through Keycloak first.

## Links

- Issue [#272](https://github.com/chrysaor/JayPay/issues/272)
- Decisions [0044](0044-customers-sign-in-through-keycloak.md), [0033](0033-three-postgres-connections-per-service.md), [0041](0041-schema-changes-only-go-forward.md)
