# Business Rules & Domain Knowledge

Rules this codebase must never violate. Code shows what the system does
today; this file states what it must always guarantee. Domain vocabulary is
Portuguese on purpose — do not rename or translate it.

## Order lifecycle (`Pedido`) — the highest-risk area

- An order's status may only move along the transitions declared in
  `StatusPedido` (`domain/model/StatusPedido.java`):
  `CRIADO → CONFIRMADO → ENTREGUE`, and `CRIADO → CANCELADO`.
  Every other transition must throw `NegocioException`.
- Consequences that follow from that enum and must stay true:
  - A `CONFIRMADO` order can no longer be cancelled.
  - An `ENTREGUE` order is terminal — it can never be cancelled or reopened.
  - A `CANCELADO` order is terminal — it can never be confirmed or delivered.
- Status may only be changed through `Pedido.confirmar()`, `entregar()`, and
  `cancelar()` (`domain/model/Pedido.java:87-116`). Never assign
  `pedido.setStatus(...)` from a service or controller: the private
  `setStatus` is what enforces the transition guard, and bypassing it
  silently corrupts the lifecycle.
- Each transition must stamp its timestamp (`dataConfirmacao`,
  `dataEntrega`, `dataCancelamento`) — these are the audit trail.
- `confirmar()` and `cancelar()` register domain events
  (`PedidoConfirmadoEvent`, `PedidoCanceladoEvent`) via
  `AbstractAggregateRoot`. Those events trigger customer email
  notifications, so they must only fire after the transition is accepted and
  only once per transition.

## Order pricing — financial integrity

- Item unit price is **copied from the product at order time**
  (`EmissaoPedidoService.validarItens`). A later price change on the
  `Produto` must never alter an existing order's value.
- Delivery fee is copied from the restaurant at order time
  (`pedido.setTaxaFrete(restaurante.getTaxaFrete())`), with the same
  immutability guarantee.
- `valorTotal = subtotal + taxaFrete`, where `subtotal` is the sum of item
  totals (`Pedido.calcularValorTotal()`). Totals are always recalculated
  from the items — never accepted from the client request payload.
- All money is `BigDecimal`. Never use `double`/`float` for prices, fees, or
  totals, and never compare `BigDecimal` with `equals` where `compareTo` is
  meant.

## Order placement (`EmissaoPedidoService.emitir`)

- Every referenced entity (city, client, restaurant, payment method,
  products) must be re-fetched and validated server-side via
  `buscarOuFalhar`. Client-supplied payloads carry IDs only — never trust
  nested data from the request.
- The chosen payment method must be one the restaurant accepts
  (`restaurante.naoAceitaFormaPagamento`) — otherwise `NegocioException`.
- Each product must belong to the restaurant on the order
  (`cadastroProduto.buscarOuFalhar(restauranteId, produtoId)`). A product
  from another restaurant is never valid on the order.
- `Pedido.codigo` is a UUID generated in `@PrePersist`. It — not the numeric
  `id` — is the public identifier used in API paths and in authorization
  checks. Never expose the numeric id as the order's public handle.

## Restaurants

- `ativo` and `aberto` are independent flags with different meanings:
  `ativo` = registered/available in the catalog; `aberto` = currently
  accepting orders. Changing one must never implicitly change the other.
- They are toggled through `ativar()/inativar()` and `abrir()/fechar()`
  (`domain/model/Restaurante.java:78-92`), not by direct field assignment.
- A restaurant's payment methods and responsible users are managed as
  collections through dedicated endpoints; associating a payment method
  the restaurant does not offer breaks order placement (see above).

## Users, groups and permissions

- Authorization is permission-based, not role-string-based: a `Usuario`
  belongs to `Grupo`s, and each `Grupo` grants `Permissao`s. Never hardcode
  a user or group name in an authorization check — check the permission.
- Password changes must verify the current password before applying the new
  one, and passwords are only ever stored BCrypt-hashed
  (`core/security/CryptConfig.java`). Never log, return, or echo a password
  or its hash in any DTO.
- Email must be unique per user — enforced at the service layer on both
  create and update.

## Data integrity

- Deleting a referenced entity (a `Cozinha` used by restaurants, a `Cidade`
  used by addresses, etc.) must fail with
  `EntidadeEmUsoException` → HTTP 409, never cascade-delete silently.
- A missing entity must surface as the specific domain exception
  (`RestauranteNaoEncontradoException`, `PedidoNaoEncontradoException`, …)
  so the exception handler maps it to the right Problem response — never a
  bare `null` or a generic 500.
