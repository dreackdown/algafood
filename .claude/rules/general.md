# General Conventions

- **Commits follow Conventional Commits**: `feat:`, `fix:`, `refactor:`,
  `test:`, `docs:`, `chore:`, `perf:`, `build:`, `ci:`. Subject in English,
  imperative, lowercase, no trailing period, ≤72 chars. Scope is optional
  and should name the domain area when useful: `feat(pedido):`,
  `fix(security):`.
- **Branches**: `feat/<short-slug>`, `fix/<short-slug>`,
  `chore/<short-slug>`.
- **Language split**: domain vocabulary stays in Portuguese (`Pedido`,
  `Restaurante`, `Cozinha`, `FormaPagamento`); technical/infrastructure
  names, commit messages and code comments stay in English. Never translate
  an existing domain name.
- **Java naming**: `PascalCase` types, `camelCase` members, `UPPER_SNAKE`
  constants. Suffixes already established in the codebase and expected on
  new classes: `*Controller`, `*Service`, `*Repository`, `*ModelAssembler`,
  `*InputDisassembler`, `*Input`, `*Model`, `*NaoEncontradoException`,
  `*IT` (integration tests).
- **Tabs for indentation** in `.java` files — match the surrounding file
  rather than reformatting it.
- Do not reformat or reorganize code you were not asked to change; keep
  diffs scoped to the task.
