# Productivity & Tooling

Solo developer, IntelliJ IDEA, CI in place. Only what applies to this
project.

## Maven wrapper — always `./mvnw`

Never call a global `mvn`. Useful shortcuts beyond the commands in CLAUDE.md:

```
# Run a single integration test
./mvnw verify -Dit.test=CadastroRestauranteIT

# Run a single unit test
./mvnw test -Dtest=ClassName#methodName

# Skip tests when you only need the jar
./mvnw clean package -DskipTests

# Show the effective dependency tree (version conflicts)
./mvnw dependency:tree

# Check for dependency/plugin updates
./mvnw versions:display-dependency-updates
```

Spring Boot DevTools is on the classpath: running via IntelliJ or
`spring-boot:run` gives automatic restart on recompile, so prefer that over
rebuilding the jar during development.

## Local infrastructure

```
# MySQL 8 (host port 13306) + Redis, without the app
docker compose up -d algafood-mysql algafood-redis

# Full stack including the app behind nginx (needs the image built first)
./mvnw clean package dockerfile:build -Pdocker -DskipTests
docker compose up -d

# Tail the app logs
docker compose logs -f algafood-api

# Reset the database completely (drops Flyway history and testdata)
docker compose down -v && docker compose up -d algafood-mysql
```

Note the port mismatch: `docker-compose.yml` exposes MySQL on **13306**,
while `application.properties` defaults to `localhost:3306`. When running
the app on the host against the composed MySQL, set
`DB_HOST=localhost:13306`.

## Integration tests wipe the database

`src/test/java/.../util/DatabaseCleaner.java` truncates all tables between
tests. Never point the test profile at a database you care about — check
which datasource is active before running `./mvnw verify`.

## Git — not initialized yet

The project root has a `.gitignore` but no `.git` directory. Before using
the `pr-writer` skill or any branch workflow, initialize the repository:

```
git init && git add . && git commit -m "chore: initial commit"
```

Once on GitHub, `gh` is the fastest path for PRs and issues
(`gh pr create`, `gh pr view --web`, `gh run watch` to follow CI).

Git worktrees are worth it here because `./mvnw clean verify` is slow:
`git worktree add ../algafood-hotfix <branch>` lets a long verify run in one
tree while you keep working in another, without stashing.

## Database & migrations

- Flyway config for standalone runs lives in `src/main/resources/flyway.properties`.
- Inspect migration state with `./mvnw flyway:info` (or
  `SELECT * FROM flyway_schema_history` in MySQL).
- Always add a new `V<N>__description.sql`; never edit an applied migration.

## API exploration

- Swagger UI: `http://localhost:8080/swagger-ui.html` (OAuth2 flow
  pre-configured with the `algafood-web` client and PKCE).
- Two Insomnia/Postman collections are committed at the project root:
  `open-api-collection.json` and `open-api-collection-hateoas.json` — faster
  than hand-writing requests when testing an endpoint change.

## Local secrets (`.env`)

Secrets are not in the repository. `application.properties` starts with
`spring.config.import=optional:file:./.env[.properties]`, so a gitignored
`.env` at the project root supplies them:

```
cp .env.example .env     # then fill in the values
```

Required for the `development` profile: `ALGAFOOD_JWT_KEYSTORE_JKS_LOCATION`,
`ALGAFOOD_JWT_KEYSTORE_PASSWORD`, `ALGAFOOD_BACKEND_CLIENT_SECRET`,
`ALGAFOOD_WEB_CLIENT_SECRET`. `JwtKeyStoreProperties` is `@Validated`, so a
missing value fails startup loudly instead of falling back to a default.

`docker-compose.yml` passes the same file into the container via
`env_file: .env` — inside the container there is no `./.env` for
`spring.config.import` to find. In production these are real environment
variables from Secrets Manager / SSM, never a file.

## Build toolchain gotcha

The machine runs JDK 25 while the project targets Java 17. Two `pom.xml`
settings make that work; if a clean checkout fails with `cannot find symbol`
on Lombok-generated getters, one of them is missing:

- `<lombok.version>1.18.42</lombok.version>` — the Boot 3.0.0 BOM pins
  1.18.24, which cannot run as a processor on JDK 21+.
- `maven-compiler-plugin` with explicit `annotationProcessorPaths` — JDK 23
  stopped auto-discovering annotation processors on the classpath, so
  Lombok silently does nothing without it.
