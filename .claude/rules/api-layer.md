---
paths:
  - "src/main/java/dev/hugofaria/algafood/api/**/*.java"
---

# API Layer Rules (`api/v1`)

- Controllers orchestrate only: fetch via a domain service, convert via an
  assembler/disassembler, return a DTO. No business logic, no repository
  calls, no `@Transactional` in a controller.
- Never accept or return a JPA entity. Request bodies bind to
  `model/input/*Input`; responses are `model/*Model` extending
  `RepresentationModel`.
- Every endpoint carries a `@CheckSecurity.*` annotation. An endpoint with
  no authorization annotation is a security bug, not a TODO.
- Every controller implements its `openapi/controller/*ControllerOpenApi`
  interface; SpringDoc annotations live on the interface, not the
  controller.
- Collection responses are paginated (`Pageable` + `PagedModel` via the
  assembler). Allowed sort fields must be whitelisted through
  `PageableTranslator` — never pass a raw client property name into `Sort`.
- HATEOAS links are added in the assembler using `AlgaLinks`, never built
  ad hoc in a controller.
- Errors are raised as domain exceptions and translated centrally in
  `api/exceptionhandler/ApiExceptionHandler`. Do not catch and build a
  `ResponseEntity` with an error body inside a controller, and do not add a
  new HTTP status mapping without adding the matching `ProblemType`.
- Breaking changes require a new version package (`api/v2/...`); `api/v1`
  stays backwards-compatible.
