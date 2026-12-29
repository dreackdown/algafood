# Engineering Standards

These principles are stack-agnostic. The concrete tool or command that
implements each one for THIS project's stack lives in CLAUDE.md's Commands
section or in `.claude/rules/` — this file explains the "why," not the
"which linter."

- **Correctness over speed.** Prefer a solution that's verifiably correct
  over one that's merely fast to write.
- **Type safety where the language supports it.** Use the strictest
  practical type-checking configuration for the chosen language.
- **Readability and maintainability are not optional.** Code is read far
  more often than written. Favor clear naming and small, single-purpose
  functions/modules over clever compression.
- **Performance matters only where it's measured to matter.** Don't
  micro-optimize blindly. Apply the performance practices standard for
  this specific language/runtime — these vary significantly by stack, so
  the concrete guidance lives in `.claude/rules/` scoped to the relevant
  paths, not duplicated here as generic advice.
- **Automated validation before every push.** Linting, type-checking, and
  tests should run automatically — not rely on a human or the AI
  remembering to run them manually. See `.claude/hooks/` for how this is
  enforced for real, not just requested in prose.
- **Test-driven bug fixes.** When fixing a bug, first write a failing test
  that reproduces it, then fix the code until the test passes. This
  prevents regressions and documents the bug for future readers.
- **Follow current, real documentation — not memorized patterns.** When
  implementing anything non-trivial with a library or framework, check
  that library's current official docs rather than relying on
  potentially outdated training knowledge; APIs and recommended patterns
  change between versions.
- **No unexplained magic.** Anything non-obvious (a workaround, a
  performance trick, an unusual dependency) gets a short comment
  explaining why, not just what.
- **Don't write in prose what a linter can enforce.** Formatting, import
  order, and other deterministic style rules belong in the linter/formatter
  config, not as instructions here. Prose rules are for judgment calls a
  linter can't make (e.g. "prefer composition over inheritance here
  because—").

## How these apply to this project

- **Be honest about how weak the current gate is.** CI
  (`.github/workflows/ci.yml`, every push and PR to `main`, JDK 17 and 25)
  runs `./mvnw clean verify -DskipITs`, and the pre-commit hook in
  `.claude/settings.json` runs `./mvnw -q clean test`. Since there are no
  unit tests and the `*IT` tests are skipped, **both amount to "it compiles
  and packages"** — nothing verifies behaviour anywhere. Treat a green build
  as "not obviously broken", never as "tested". There is no separate
  lint/typecheck step; the compiler is the gate.
- **The `*IT` tests are currently broken, and not for a subtle reason.** They
  were written before the API was secured and send no bearer token, so every
  secured endpoint answers 403. Fixing them means minting a JWT signed with
  the project's keystore, carrying the right `authorities` and
  `SCOPE_READ`/`SCOPE_WRITE`, and sending it as a bearer token. Until that
  happens `-DskipITs` stays, and the header comment in the workflow lists
  exactly what to restore to widen the gate.
- **The test context needs configuration the `development` profile normally
  supplies.** The `*IT` tests use
  `@TestPropertySource("/application-test.properties")` and activate no
  profile, so the three `@Validated` `@ConfigurationProperties` beans —
  `algafood.jwt.keystore.*` (`JwtKeyStoreProperties`),
  `algafood.email.remetente` (`EmailProperties`) and
  `algafood.auth.provider-url` (`AlgaFoodSecurityProperties`) — must come from
  the environment: none is in that file and all are set only per profile.
  Miss one and the context fails to start before a single assertion runs.
  Anything new that is `@Validated` and configured only in a profile has to be
  added wherever the tests get their environment too.
- **Type safety:** Java 17 with no additional static-analysis tooling today.
  If one is added, prefer it over prose rules and reference its command in
  CLAUDE.md.
- **Test-driven bug fixes:** write the failing test as a `*IT` integration
  test under `src/test/java` using RestAssured when the bug is reachable
  through the API, or as a plain unit test when it is pure domain logic
  (`Pedido`, `StatusPedido`, pricing). Current coverage is thin — two ITs —
  so adding a test with a fix is high-value here, not ceremony.
- **Current documentation over memory:** this project is pinned to Spring
  Boot 3.0.0, which is several major versions behind current. Memorized
  "modern Spring" patterns are frequently wrong here — check the 3.0.x
  reference docs, and when in doubt check what the code already does.
- **Performance:** the realistic hotspots are N+1 queries from lazy JPA
  associations and unbounded result sets. Use fetch joins or
  `@EntityGraph` and keep endpoints paginated; verify with
  `spring.jpa.show-sql=true` (already on in the `development` profile)
  before optimizing anything else.
