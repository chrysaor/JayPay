# 0048. Flyway changes the schema when a service starts, and Hibernate only checks it

## Release

0.8.0 (unreleased)

## Status

accepted

## Context

Hibernate `ddl-auto: update` adds columns and tables and nothing else, and leaves no record of what ran ([0022](0022-enum-columns-without-value-checks.md)). A change of the payment domain that renames or drops a column or moves data cannot be made that way. The owner said on 2026-11-28 that a migration tool is needed soon ([#243](https://github.com/chrysaor/JayPay/issues/243)). Whatever the tool, the rule of [0041](0041-schema-changes-only-go-forward.md) applies: the application goes back, the database only goes forward.

A trial in payment-service on 2026-11-28, with Flyway 12.11.0 and `spring-boot-starter-flyway` 4.2.0 from the Spring Boot 4.2.0 BOM, Java 25 and PostgreSQL 19.0, found that:

- An empty database gets the schema from `V1`, and the service starts with `ddl-auto: validate`.
- With `baseline-on-migrate` and `baseline-version: 1`, a database that 0.6.0 made gets one BASELINE row in the history, `V1` does not run and the rows stay.
- The previous release starts on a schema with a later migration, logs that the schema is at a newer version, and writes rows.
- The schema is more than the service's own tables. Hibernate also creates the Axon tables and sequences, so `V1` contains them.

## Options

[#243](https://github.com/chrysaor/JayPay/issues/243) names them:

- Tool: Flyway, Liquibase, Atlas, or keep Hibernate.
- When it runs: when the service starts, or in a Job before the rollout.
- Release: 0.8.0 as its first change, or earlier.

## Decision

The owner decided on 2026-11-28: Flyway, run when the service starts, in 0.8.0. Hibernate stays as the ORM and only checks the schema. The owner asked whether Flyway fits the rule of 0041. It does: Flyway Community only goes forward. The migrations travel in the service image, and Compose, the tests and the cluster run them the same way, so the deployment gets no extra step.

- The `jaypay.jpa-service` convention plugin gives every service that uses PostgreSQL `spring-boot-starter-flyway` and `flyway-database-postgresql`, at the versions of the Spring Boot BOM.
- Each of those services has `db/migration/V1__schema_of_0_7_0.sql`, the script Hibernate writes for the entities of 0.7.0, Axon tables and sequences included, without the checks on enum columns.
- `jaypay-common.yml` sets `ddl-auto: validate`, `baseline-on-migrate` and `baseline-version: 1` for every service. `SPRING_JPA_HIBERNATE_DDL_AUTO` is gone from Compose and the chart values.
- `EnumValueChecks` of 0022 is removed. `V1` has no check on an enum column, and Hibernate no longer creates or updates tables, so nothing is left for it to drop. `SchemaUpgradeContract` still fails when an enum column refuses a value added later.

The owner asked that the PR that adds Flyway also adds the controls that make a wrong PR fail. Four of the six planned come with it, each with a case in `make verify-selftest`:

1. A migration file that the last release tag contains is never changed or removed: `scripts/check-migrations.py`, the `migrations` step of `make verify`.
2. A new migration has a higher number than every released one of its service: the same step.
3. Hibernate runs with `validate`, so an entity without its migration fails the service tests.
4. The new version migrates the schema that the previous release left: `SchemaUpgradeTest` of each service starts it on the tables and rows of 0.7.0, from `schema-0.7.0.sql`.

`CONTRIBUTING.md` has the rules per stage under "Migrations".

## What we gave up

- Checks 5 and 6 of #243 are not built yet. A statement that breaks the previous release, such as a drop, a rename, a type change or NOT NULL on a column that exists, passes the gate, and the release workflow does not start the previous release on the schema of the new one.
- `validate` checks that each table and column exists with a matching type. A missing index, unique constraint or NOT NULL is not seen.
- Flyway warns that PostgreSQL 19.0 is newer than the latest version it is verified with, 18.
- An Axon upgrade that changes its tables needs a migration.
- `schema-0.7.0.sql` is the schema Hibernate creates for the entities of 0.7.0. A database that started at an older release and was brought to 0.7.0 by `update` can differ in column order, which `validate` does not look at, and was not tried.

## When to decide again

When a migration has to run before the rollout instead of at the start, the other option of #243, or when Flyway Community no longer supports the PostgreSQL version the stacks run.

## Links

- Issue [#243](https://github.com/chrysaor/JayPay/issues/243), [#242](https://github.com/chrysaor/JayPay/issues/242)
- [0041](0041-schema-changes-only-go-forward.md), the rule that the schema only goes forward
- [0022](0022-enum-columns-without-value-checks.md), superseded: enum columns kept without value checks by `EnumValueChecks`
