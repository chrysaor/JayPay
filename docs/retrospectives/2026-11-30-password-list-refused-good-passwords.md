# Keycloak refused about 1 in 1700 good passwords as listed

## What happened

`make smoke` failed once on 2026-11-29 at the first sign-up with 400 `PASSWORD_REFUSED`, `Invalid password: password is not allowed.`, and Keycloak logged `invalidPasswordBlacklistedMessage`. The password was the random one the smoke test makes, which is not in `infra/docker/keycloak/password-blacklists/common-passwords.txt`. A customer or a staff member with a good password was refused the same way. Found by the smoke run, tracked in [#332](https://github.com/chrysaor/JayPay/issues/332).

## Cause

The policy `passwordBlacklist(common-passwords.txt)` of the realms `customer` and `staff` does not compare a password with the lines of the file. Keycloak 26.8.2 builds a Guava Bloom filter for the file, with as many expected entries as the file has lines and the false positive probability `0.0001`. For 30 lines that is a filter of 576 bits with 13 hash functions. On so few bits the 13 positions that the filter derives from one hash often fall on the same few bits, and the filter answers "maybe listed" far more often than the probability it was built for.

Measured on a Keycloak 26.8.2 container with the realm policy and 300,000 random passwords of the shape the smoke test makes: 177 refused, about 1 in 1700. A Guava filter built the same way refused the same 177, and none other.

Lowering the false positive probability does not fix it. With `KC_SPI_PASSWORD_POLICY__PASSWORD_BLACKLIST__FALSE_POSITIVE_PROBABILITY`, which Keycloak applies, a filter of 30 lines refuses about 1 in 13,000 at `1e-12` and about 1 in 600,000 at `1e-75`, close to the lowest value Guava accepts, since `1e-80` asks for more than 255 hash functions and fails. The number of bits grows with the line count and only with the logarithm of the probability.

## Why the checks missed it

- Nothing tested the policy with passwords outside the list. The smoke test checks that a weak password is refused, and its own passwords passed 1699 times in 1700.
- The list and the policy looked right when read. That a Keycloak password list is a Bloom filter is in the Keycloak documentation, and how badly a filter of 30 entries guesses is not.

## Fix

The file ends in empty lines up to 10,000 lines. Keycloak counts them as entries, so the filter has 191,744 bits, and an empty line adds no bit of its own, so the filter holds the 30 passwords and the empty password, which the policy refuses anyway for its length. Keycloak 26.8.2 with the file refused none of the same 300,000 passwords and none of the 1,917 that the filters of 30 lines refuse, and still refused every listed password in lower, upper and mixed case. A Guava filter built the same way refused 2 of 2,000,000,000 random passwords. [#332](https://github.com/chrysaor/JayPay/issues/332).

## What changed so it is caught next time

- `make verify STEPS=charts` fails when a password list that a realm file names has fewer than 10,000 lines, and says why. `make verify-selftest` plants the list without its empty lines.
- A Keycloak upgrade that counts the entries of a list another way would bring the refusals back without failing that check. The cause above is how to measure it again.
