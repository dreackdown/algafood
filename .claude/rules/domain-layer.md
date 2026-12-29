---
paths:
  - "src/main/java/com/algaworks/algafood/domain/**/*.java"
  - "src/main/java/com/algaworks/algafood/infrastructure/**/*.java"
---

# Domain & Infrastructure Rules

- `domain/` must not import from `api/`. If a domain service needs
  request-shaped data, the API layer converts first.
- Business invariants live in the entity when they concern one aggregate
  (`Pedido.confirmar()`, `Restaurante.abrir()`), and in a
  `domain/service/*Service` when they span several. Never put them in a
  controller or an assembler.
- State transitions on `Pedido` go only through its public transition
  methods — the private `setStatus` guard is what enforces the lifecycle.
  See @agent_docs/business-rules.md.
- Money is `BigDecimal`, always. Compare with `compareTo`, never `equals`.
  Never use `double`/`float` for prices, fees or totals.
- Lookups use `buscarOuFalhar(...)`, which throws the specific
  `*NaoEncontradoException`. Do not return `Optional` or `null` from a
  service to signal "not found".
- Write operations are `@Transactional` on the service method, not on the
  repository or the controller.
- Side effects that must not run on rollback (emails, notifications) are
  published as domain events via `registerEvent(...)` and handled by a
  `@TransactionalEventListener` in `domain/listener/`. Do not call the email
  service directly from a domain service.
- New repository query methods: prefer Spring Data derived queries or
  `@Query` JPQL; dynamic filtering goes through Specifications in
  `infrastructure/repository/spec/`. Any native query must use bound
  parameters.
- Guard against N+1: use fetch joins or `@EntityGraph` for associations a
  query will definitely read. `spring.jpa.show-sql=true` is on in the
  `development` profile — check the generated SQL.
- `infrastructure/` implements interfaces declared in `domain/`. Keep
  swappable implementations selectable by configuration property
  (`algafood.storage.tipo`, `algafood.email.impl`) rather than by code edit.
