# Project Context

AlgaFood is a food-delivery REST API: restaurants publish products, clients
place orders, and orders move through a controlled delivery lifecycle. It
exposes a versioned, HATEOAS-enabled HTTP API secured by OAuth2, and serves
both a web client and backend integrations. Originally built along the
AlgaWorks "Especialista Spring REST" course; it is now treated as a
production-bound codebase.

# Stack

- Java 25 (LTS) — **pinned** (`java.version=25`). `maven-compiler-plugin`
  declares `annotationProcessorPaths` explicitly in `pom.xml`, and that must
  not be reverted: JDK 23+ no longer auto-discovers annotation processors on
  the classpath
- Spring Boot 4.0.11 — **pinned**; see @agent_docs/architecture.md for the
  upgrade path. Starters are modular: each technology needs its own
  (`-webmvc`, `-flyway`, `-session-data-redis`, …)
- Jackson 3 (`tools.jackson.*`) with `spring.jackson.use-jackson2-defaults`,
  which keeps the v1 JSON format. Annotations stay in
  `com.fasterxml.jackson.annotation`
- Maven via wrapper (`./mvnw`) — never assume a global `mvn`
- MySQL 8 + Flyway, Redis (Spring Session; off unless
  `spring.autoconfigure.exclude` is cleared, as production does)
- Spring Security OAuth2 Authorization Server (part of Spring Security 7) + Resource Server
  (JWT and opaque-token introspection)
- Spring HATEOAS, SpringDoc OpenAPI 3.0.3, ModelMapper 3.2.8, Lombok
- JasperReports 6.21.5 (sales reports), FreeMarker + Thymeleaf (emails),
  AWS SDK v2 S3 2.61.8 (photo storage)
- Deploy target: AWS (EC2/ECS + RDS MySQL + S3), Docker image + nginx proxy

# Commands

```
# Install / resolve dependencies
./mvnw clean install -DskipTests

# Run dev (profile `development`; needs MySQL on localhost:3306)
./mvnw spring-boot:run -Dspring-boot.run.profiles=development

# Local infra (MySQL 8 + Redis + nginx)
docker compose up -d algafood-mysql algafood-redis

# Unit tests
./mvnw test

# Integration tests (*IT, Failsafe + RestAssured; wipes algafood_test).
# Needs MySQL on localhost:3306 (root, empty password), Redis on 6379
# and S3Mock on 9090 (docker run -d -p 9090:9090 adobe/s3mock:5.2.3)
./mvnw verify

# Full validation gate — run before considering any task done
./mvnw clean verify

# Build jar
./mvnw clean package

# Build Docker image
./mvnw clean package -DskipTests && docker compose build algafood-api
```

There is no linter or type-checker configured (Java is statically typed;
`./mvnw clean verify` compiles and runs the full test suite). If a linter is
ever added, wire it into the pre-commit hook in `.claude/settings.json`.

# File Structure

```
src/main/java/dev/hugofaria/algafood/
  api/v1/           REST layer, version 1 only — controller, model (output
                    DTOs), model/input (input DTOs), assembler
                    (entity<->DTO + HATEOAS links), openapi (doc interfaces)
  api/exceptionhandler/  Global @ControllerAdvice, RFC 7807 Problem responses
  core/             Cross-cutting config: security, storage, email, jackson,
                    modelmapper, validation, springdoc, web, data
  domain/           model (JPA entities), repository, service (business
                    services), event + listener (domain events),
                    exception (domain exceptions), filter (query filters)
  infrastructure/   Technical implementations of domain ports (storage,
                    email, repository queries/specs, reports)
src/main/resources/
  db/migration/     Flyway versioned migrations — never edit an applied one
  db/testdata/      Dev-only seed data (development profile)
  relatorios/       JasperReports .jasper/.jrxml templates
  templates/emails/ FreeMarker email templates
src/test/java/      Integration tests (*IT) + util (DatabaseCleaner)
nginx/              Reverse-proxy image used by docker-compose
```

# Workflow Rules

- Run `./mvnw clean verify` after code changes, before calling a task done.
- Reproduce every bug with a failing test before fixing it.
- Schema changes go in a **new** Flyway migration (`V<N>__description.sql`).
  Never modify a migration that has already been applied.
- New endpoints go under `api/v1/` and must have: an input DTO with Bean
  Validation, an output DTO, an assembler with HATEOAS links, a
  `@CheckSecurity` authorization annotation, and an OpenAPI doc interface.
- Business logic belongs in `domain/service` or in the entity itself — never
  in a controller.
- Never commit secrets, keystores, or credentials. See
  @agent_docs/security.md for the known issues already in this repo.
- Domain vocabulary stays in Portuguese (`Pedido`, `Restaurante`,
  `Cozinha`); infrastructure/technical names stay in English. Do not
  translate existing domain names.

# Deeper Context (read when relevant)

These files are not loaded automatically in full — Claude reads them when
the task requires that context. Import what's always needed with `@`;
leave the rest as pointers Claude reads on demand.

- Business rules and domain logic: @agent_docs/business-rules.md
  (always loaded — the order lifecycle and pricing invariants are too
  costly to get wrong)
- Security practices, and the known committed-secret issues:
  `agent_docs/security.md` — read before touching `core/security/`,
  auth, uploads, or anything handling PII
- Engineering standards and quality philosophy:
  `agent_docs/engineering-standards.md`
- Architecture decisions and the Spring Boot upgrade path:
  `agent_docs/architecture.md` — read before adding a new endpoint,
  a listener, or changing dependency versions
- Productivity tools and workflows: `agent_docs/productivity.md`
- Path-scoped conventions: see `.claude/rules/` (loaded automatically
  when you touch matching files)

# Keeping This File Current

This is a living system, not a one-time setup artifact. If you encounter
something during real work that should be a permanent rule — a business
rule, a security constraint, an architectural decision, a mistake worth
never repeating — don't just apply it silently. Ask whether it should be
added, and add it to the right file above (not dumped into this one). When
you get something wrong because a rule was missing, that's a signal the
docs need updating — say so.

# Response Language

Always respond in Brazilian Portuguese, regardless of the language used in the prompt.
