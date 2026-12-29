---
paths:
  - "src/main/resources/db/**"
---

# Database & Migration Rules

- Flyway owns the schema. Hibernate never generates it
  (`ddl-auto` stays off).
- New schema changes go in a **new** file: `db/migration/V<N>__description.sql`,
  where `<N>` is the next integer after the highest existing version.
  Never edit, rename or delete a migration that has already been applied —
  Flyway validates checksums and the application will refuse to start.
- Migrations must be forward-only and safe to run against existing data: add
  nullable columns or add with a default, backfill in a separate statement,
  then tighten the constraint in a later migration.
- `db/testdata/` is seed data loaded **only** under the `development`
  profile (`spring.flyway.locations` in `application-development.properties`).
  Never put production-required data there, and never reference testdata IDs
  from application code or from integration tests that must pass on a clean
  database.
- Integration tests truncate every table via `DatabaseCleaner`. Confirm
  which datasource is active before running `./mvnw verify`.
- MySQL 8 with `MySQL57Dialect` (pinned — see @agent_docs/architecture.md).
  Avoid syntax that only works on newer dialect settings.
