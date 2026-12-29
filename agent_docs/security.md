# Security Considerations

Specific to this stack (Spring Boot 3.0 + Spring Authorization Server 1.0 +
JPA/MySQL + S3) and this domain (PII of clients, order history, photo
uploads). The project is production-bound, so the items under "Known issues"
are real debt, not hypotheticals.

## ⚠️ Known issues already in this repo — fix before any real deployment

These are committed to the repository today. Do not replicate the pattern,
and flag it whenever touching the surrounding code:

1. **Private JWT keystore is committed as base64 in
   `src/main/resources/application-development.properties`**, together with
   `algafood.jwt.keystore.password=123456`. Anyone with repo access can mint
   valid access tokens. Production must load the keystore from outside the
   artifact (env var / AWS Secrets Manager / Parameter Store) and use a new
   keypair — the committed one is permanently compromised.
2. **OAuth2 client secrets are hardcoded**: `backend123` in
   `application.properties` / `application-production.properties`,
   `web123` under `springdoc.swagger-ui.oauth.client-secret`. Rotate and
   externalize.
3. **Empty MySQL root password** in the development profile and in
   `docker-compose.yml` (`MYSQL_ALLOW_EMPTY_PASSWORD: "yes"`). Acceptable
   only for a throwaway local container; never for RDS.
4. **`application-production.properties` ships with the production auth
   host and introspection URI in plaintext** while credentials sit
   commented out — the intended model is env-var injection. Keep it that
   way: add no new secret to any `.properties` file.

Rule going forward: **no credential, key, keystore, or token ever enters a
`.properties` file or a Dockerfile.** Inject via environment variables
(Spring relaxed binding already maps `SPRING_DATASOURCE_PASSWORD`,
`ALGAFOOD_STORAGE_S3_CHAVE_ACESSO_SECRETA`, etc.) backed by AWS Secrets
Manager or SSM Parameter Store.

## Authentication & authorization

- Two Spring Security roles in one app: an **Authorization Server**
  (`core/security/authorizationserver/AuthorizationServerConfig.java`)
  issuing tokens, and a **Resource Server**
  (`core/security/ResourceServerConfig.java`) validating them. Changing
  either filter chain's order or matchers can silently open endpoints —
  always re-check with an integration test after touching them.
- Authorization is declarative via `@CheckSecurity.*`
  (`core/security/CheckSecurity.java`), which composes OAuth2 scopes
  (`SCOPE_READ` / `SCOPE_WRITE`) with domain permissions
  (`EDITAR_COZINHAS`, `CONSULTAR_PEDIDOS`, …) and ownership checks in
  `AlgaSecurity`. **Every new endpoint must carry a `@CheckSecurity`
  annotation.** An endpoint with no annotation is reachable by any
  authenticated token — that is the most likely way to introduce a hole here.
- Ownership-sensitive operations (a client reading their own order, a
  restaurant manager acting on their own restaurant) are enforced in
  `AlgaSecurity` (`podeGerenciarPedidos`, `podeGerenciarFuncionamentoRestaurantes`)
  and some via `@PostAuthorize`. Never replace a `@PostAuthorize` ownership
  check with a plain `@PreAuthorize` scope check — it would leak other
  users' data.
- Never widen a scope or grant a permission to make a test pass. Fix the
  test or the token, not the authorization rule.
- Passwords: BCrypt only (`CryptConfig`). Never add a second encoder, never
  log credentials, never return a password field in a DTO.

## Input validation & injection

- Every input DTO (`api/v1/model/input/`) must carry Bean Validation
  constraints; `spring.jackson.deserialization.fail-on-unknown-properties=true`
  is on, so unexpected fields are rejected — keep it enabled (it blocks
  mass-assignment).
- Repository queries use JPQL/Criteria/Specifications
  (`infrastructure/repository/`). Any native query must use bound
  parameters — never string-concatenate user input into SQL or JPQL.
- Dynamic sorting/filtering goes through `PageableTranslator`
  (`core/data/PageableTranslator.java`), which whitelists sortable fields.
  Never pass a raw client-supplied property name into a `Sort`.
- File uploads are constrained by the custom `@FileSize` and
  `@FileContentType` validators (`core/validation/`). Keep both on any
  upload endpoint, and never derive the stored filename from untrusted
  input without sanitizing (path traversal into the local storage
  directory).

## PII and data handling

- Personal data stored: user name, email, BCrypt password hash, and full
  delivery addresses on orders. Order addresses are snapshots and are part
  of the financial record — they are not freely deletable.
- Never write PII (emails, addresses, tokens) into logs. Logback ships
  errors to Loggly in production (`logback-spring.xml`), so a logged email
  leaves your infrastructure.
- API error responses use RFC 7807 Problem Details
  (`api/exceptionhandler/`). Never let a raw stack trace or SQL error
  message reach the client — map it to a Problem.

## Infrastructure (AWS target)

- S3 photo bucket must not be public; serve via pre-signed URLs or
  CloudFront with OAC, and give the app an IAM role (ECS task role / EC2
  instance profile) rather than static access keys.
- RDS must not be publicly accessible; the app reaches it inside the VPC,
  TLS enforced on the JDBC URL.
- Redis holds HTTP sessions in production
  (`spring.session.store-type=redis`) — it must require auth and stay
  private to the VPC; a reachable Redis means session takeover.
- `server.forward-headers-strategy=framework` is set because the app runs
  behind nginx/ALB. Only trust `X-Forwarded-*` when a proxy you control
  actually sets them, otherwise clients can spoof the origin in generated
  HATEOAS links.
- CORS is configured in `core/security/CorsConfig.java` — never set
  `allowedOrigins("*")` together with credentials.

## Dependencies

- Spring Boot 3.0.0 is **out of support since Nov 2023** and receives no
  security patches. Treat this as the single largest security item on the
  project; the upgrade path is in @agent_docs/architecture.md.
- `mysql-connector-java` is the retired artifact name (now
  `mysql-connector-j`) and `aws-java-sdk-s3` is SDK v1 (maintenance mode).
  Both are upgrade targets, not things to extend.
- Check new dependencies against the Spring Boot 3.0.0 managed BOM before
  adding them; mismatched versions here tend to break the security filter
  chains first.
