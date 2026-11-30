# 0069. The Java version is frozen at 0.9.0, and the backend is written again in Rust in jaypay-rs

## Release

0.10.0 (unreleased)

0.10.0 is the milestone of [#325](https://github.com/chrysaor/JayPay/issues/325). No release of the Java version is planned after 0.9.0, so this record stays on `develop` unless a release is cut.

## Status

accepted

## Context

0.9.0 is the last release of the Java version. Its backend is eight Spring Boot services that use Axon Framework for event sourcing, the top-up saga and the saga's deadline. [docs/api-contract.md](../api-contract.md) records the fields and types of every request and response of these services. [#325](https://github.com/chrysaor/JayPay/issues/325) made that file part of 0.9.0, because it is the specification that the Rust services follow.

The owner decided on 2026-11-30 to write the backend again in Rust after 0.9.0. The owner gave two reasons. The owner is learning Rust. The owner also wants to publish parts of the backend as libraries.

## Options

The issue recorded one plan and no alternative to it. Two points stayed open in the issue, and the owner settled them on 2026-11-30:

- The events in Axon Server and the rows of the Java version are moved to the Rust version, or the Rust version starts with empty stores. The owner chose empty stores.
- The event sourcing, the saga and the deadline are written by us, or existing Rust libraries are used. The owner chose to try existing libraries first and to write our own code only where no library fits.

## Decision

- The Rust code is in its own repository, [chrysaor/jaypay-rs](https://github.com/chrysaor/jaypay-rs). Only the backend is written again. The frontend, the Keycloak realm files, the Compose stack, the Helm charts, Terraform, the smoke test and the end to end tests are copied there and used as they are.
- Axon is not carried over. The event sourcing, the saga and its deadline run on PostgreSQL.
- A part that is worth it gets a library repository of its own and is published. The first candidate is the saga with a deadline that is not lost. The second candidate is the double entry ledger.
- The Java version in this repository is frozen at 0.9.0 while the work moves.
- The Rust version starts with empty stores. The events in Axon Server and the rows of the Java version are not moved.
- The issues that are still open after 0.9.0 are taken over by jaypay-rs. [docs/handover.md](../handover.md) lists each open issue with where it goes.
- CI stays on GitHub Actions.
- The Rust services check their caller from the start. The Java version answers a request without a marker ([#273](https://github.com/chrysaor/JayPay/issues/273), [#100](https://github.com/chrysaor/JayPay/issues/100)) by closing the service ports of Compose only.
- The Rust services write logs and traces as [#358](https://github.com/chrysaor/JayPay/issues/358) describes.
- jaypay-rs keeps the rule that a branch is deleted once its PR is merged ([#347](https://github.com/chrysaor/JayPay/issues/347)). It chooses its Excel library again, because the Java version uses FastExcel ([#317](https://github.com/chrysaor/JayPay/issues/317)).
- The parts that the owner writes by hand are not decided yet.

## What we gave up

- A Java deployment of 0.9.0 cannot be upgraded to the Rust version with its data. The balances, the ledger and the history start again from nothing.
- The contract records fields and types only. It does not record status codes, error bodies and codes, which fields may be null or absent, validation rules, the allowed values of strings that are not enums, or the headers that the gateway adds. On these points, the Rust services can match the Java ones only by reading the code at `v0.9.0`.
- The Java version does not change while the work moves, so a bug found in it after 0.9.0 stays in it.

## When to decide again

When the owner decides which parts to write by hand, or when the Java version needs a release again.

## Links

- Issue [#325](https://github.com/chrysaor/JayPay/issues/325)
- Issue [#358](https://github.com/chrysaor/JayPay/issues/358)
- Repository [chrysaor/jaypay-rs](https://github.com/chrysaor/jaypay-rs)
- [docs/handover.md](../handover.md)
