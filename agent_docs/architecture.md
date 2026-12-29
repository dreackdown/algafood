# Architecture

What a new session needs to avoid working against the grain of this system.

## Layering — DDD-flavoured, not classic MVC

Four top-level packages under `dev.hugofaria.algafood`, with a one-way
dependency rule: `api → domain ← infrastructure`, `core` is cross-cutting.

- `domain/` is the center: JPA entities with behaviour (`Pedido.confirmar()`),
  repository **interfaces**, business services, domain events and domain
  exceptions. It must not import anything from `api/`.
- `infrastructure/` implements what `domain` declares — custom repository
  implementations (Criteria/Specifications), storage (local / S3), email
  (fake / SMTP / sandbox), JasperReports. Swapping an implementation is a
  config change (`algafood.storage.tipo`, `algafood.email.impl`), not a code
  change — see `core/storage/StorageConfig.java` and
  `core/email/EmailConfig.java`.
- `api/` is a thin HTTP layer. Controllers orchestrate; they contain no
  business logic.
- `core/` holds framework configuration only (security, jackson,
  modelmapper, springdoc, validation, web, data helpers).

This is the conventional layered-plus-DDD structure for a Spring Boot REST
service of this size, and the project follows it consistently. Keep new code
in the matching layer rather than introducing a parallel structure.

## The API layer pipeline — follow it exactly for new endpoints

Every resource under `api/v1/` has four collaborating pieces:

1. `model/input/XxxInput` — request DTO, Bean Validation annotations.
2. `model/XxxModel` — response DTO, extends `RepresentationModel`.
3. `assembler/XxxModelAssembler` + `XxxInputDisassembler` — ModelMapper
   conversions, and the place where HATEOAS links are attached (via
   `AlgaLinks`).
4. `openapi/controller/XxxControllerOpenApi` — the interface the controller
   implements, carrying all the SpringDoc annotations so the controller
   stays readable.

Entities are **never** serialized directly to the client, and request bodies
are **never** bound straight onto entities. Skipping the DTO/assembler step
is the most common way to break both HATEOAS and the mass-assignment
protection.

## API versioning

Only `/v1/**` exists today, and `springdoc.paths-to-match=/v1/**` reflects
that. The package layout (`api/v1/...`) exists so a future `v2` lives
side-by-side rather than mutating `v1`. **Breaking changes go to a new
version package — never to `v1`.**

## Domain events, not direct calls

`Pedido` extends `AbstractAggregateRoot` and registers
`PedidoConfirmadoEvent` / `PedidoCanceladoEvent` inside the state-transition
methods. Spring Data publishes them on save, and
`domain/listener/NotificacaoClientePedido*Listener` sends the email
transactionally (`@TransactionalEventListener`).

This indirection is deliberate: email delivery must not run if the
transaction rolls back, and order code must not depend on the mail service.
Do not "simplify" a listener into a direct `envioEmail.enviar(...)` call
from the service.

## Persistence & migrations

- Flyway owns the schema. `db/migration/` is versioned and immutable once
  applied; `db/testdata/` is seed data loaded **only** in the `development`
  profile (`spring.flyway.locations` in `application-development.properties`).
- Pagination is wrapped by `PageWrapper` and serialized by
  `PageJsonSerializer` to keep a stable JSON page shape — don't return a raw
  `Page` from a controller.
- Dynamic queries use Specifications / Criteria in
  `infrastructure/repository/`, not string-built JPQL.

## Topology

Single deployable Spring Boot jar that is **both** the OAuth2 Authorization
Server and the Resource Server, fronted by nginx, with MySQL and Redis
alongside (`docker-compose.yml`). Deploy target is AWS (EC2/ECS + RDS + S3).

Trade-off to be aware of: auth server and resource server in one process is
fine at this scale, but it makes the two filter chains order-sensitive.
If they are ever split, `algafood.auth.provider-url` and the
introspection/JWKS URIs are the seams.

## Version pinning and the upgrade path

Java 17 and Spring Boot **3.0.0** are pinned (see CLAUDE.md). Spring Boot
3.0.x left OSS support in Nov 2023; current stable is 4.2.x (Dec 2026). Do
not generate code against newer APIs, and do not bump versions as a side
effect of another task.

When the upgrade is taken on deliberately, do it in steps — each one is a
separate piece of work:

1. **3.0 → 3.1**: `spring-boot-starter-oauth2-authorization-server`
   replaces the standalone `spring-security-oauth2-authorization-server`
   dependency; Authorization Server 1.1 renames parts of the config DSL.
2. **3.1 → 3.2 → 3.4**: `MySQL57Dialect` is removed — switch to
   `org.hibernate.dialect.MySQLDialect` (or drop the explicit dialect).
   Replace `mysql-connector-java` with `mysql-connector-j`. Note
   `spring.redis.*` became `spring.data.redis.*` in 3.1.
3. **3.4 → 3.5**: last 3.x step; clear all deprecation warnings here.
4. **3.5 → 4.x**: largest jump — Spring Framework 7 / Security 7 /
   Hibernate 7, minimum Java 17 (Java 25 LTS recommended), and the
   `spring-boot-starter-web` / HATEOAS / SpringDoc stack all shift. Expect
   the security configuration and the ModelMapper setup to need rework;
   consider replacing ModelMapper (effectively unmaintained) with
   MapStruct as part of this step.
5. Also replace AWS SDK v1 (`aws-java-sdk-s3`) with SDK v2, independently of
   the Boot upgrade.

Keep the integration suite green, without loosening its assertions, through
each of these steps. It covers the order lifecycle and pricing
(`PedidoTest`, `PedidoIT`), authorization (`AutorizacaoIT`), the OAuth2 flow
(`FluxoOAuth2IT`), the JSON contract (`ContratoApiIT`) and the sales report
(`EstatisticasIT`). S3 storage and Redis sessions are not covered.

## `base64:` keystores do not work under `@SpringBootTest`

`Base64ProtocolResolver` (`core/io/`) is registered in
`AlgafoodApiApplication.main()` with `app.addListeners(...)`. `@SpringBootTest`
builds the context itself and never calls `main()`, so inside integration
tests the `base64:` prefix has no resolver and Spring tries to load it as a
plain resource path — the failure reads
`FileNotFoundException: Could not open ServletContext resource [/base64:...]`.

Anything running under `@SpringBootTest` therefore has to point
`algafood.jwt.keystore.jks-location` at a `file:` URL instead, which is what
CI does. If the `base64:` form is ever needed in tests, the resolver has to
be registered somewhere the test context also sees — an
`ApplicationContextInitializer` registered through
`META-INF/spring.factories` rather than in `main()`.
