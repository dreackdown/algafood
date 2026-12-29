package dev.hugofaria.algafood;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import dev.hugofaria.algafood.domain.repository.ProdutoRepository;
import dev.hugofaria.algafood.domain.repository.RestauranteRepository;
import dev.hugofaria.algafood.util.CenarioPedido;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;

class PedidoIT extends AbstractApiIT {

	@Autowired
	private CenarioPedido cenario;
	@Autowired
	private ProdutoRepository produtoRepository;
	@Autowired
	private RestauranteRepository restauranteRepository;

	private CenarioPedido.Dados dados;
	private RequestSpecification cliente;
	private RequestSpecification gerente;

	@BeforeEach
	void prepararDados() {
		dados = cenario.criar();
		cliente = comLeituraEEscrita(dados.cliente.getId());
		gerente = comLeituraEEscrita(dados.gerente.getId());
	}

	@Test
	void deveCalcularValoresNoServidor_QuandoEmitirPedido() {
		emitir(dados.formaPagamentoAceita.getId(), dados.produto.getId())
			.statusCode(201)
			.body("codigo", notNullValue())
			.body("status", equalTo("CRIADO"))
			.body("subtotal", equalTo(157.8f))
			.body("taxaFrete", equalTo(10.0f))
			.body("valorTotal", equalTo(167.8f))
			.body("cliente.id", equalTo(dados.cliente.getId().intValue()))
			.body("$", not(hasKey("id")));
	}

	@Test
	void deveManterValores_QuandoPrecoEFreteMudaremDepois() {
		String codigo = emitirPedido();

		dados.produto.setPreco(new BigDecimal("999.00"));
		produtoRepository.save(dados.produto);
		dados.restaurante.setTaxaFrete(new BigDecimal("99.00"));
		restauranteRepository.save(dados.restaurante);

		given().spec(cliente).get("/v1/pedidos/{codigo}", codigo)
			.then()
			.statusCode(200)
			.body("itens[0].precoUnitario", equalTo(78.9f))
			.body("taxaFrete", equalTo(10.0f))
			.body("valorTotal", equalTo(167.8f));
	}

	@Test
	void deveRetornar400_QuandoFormaPagamentoNaoForAceita() {
		emitir(dados.formaPagamentoNaoAceita.getId(), dados.produto.getId())
			.statusCode(400)
			.body("title", equalTo("Violação de regra de negócio"));
	}

	@Test
	void deveRetornar400_QuandoProdutoForDeOutroRestaurante() {
		emitir(dados.formaPagamentoAceita.getId(), dados.produtoDeOutroRestaurante.getId())
			.statusCode(400)
			.body("title", equalTo("Violação de regra de negócio"));
	}

	@Test
	void deveValidarCadaItemDoPedido() {
		given().spec(cliente).contentType(ContentType.JSON)
			.body(Map.of("itens", List.of(Map.of("produtoId", dados.produto.getId(), "quantidade", 0))))
			.post("/v1/pedidos")
			.then()
			.statusCode(400)
			.body("objects.name", hasItem("itens[0].quantidade"));
	}

	@Test
	void deveRejeitarValorTotalEnviadoPeloCliente() {
		given().spec(cliente).contentType(ContentType.JSON)
			.body(Map.of("valorTotal", 1))
			.post("/v1/pedidos")
			.then()
			.statusCode(400)
			.body("title", equalTo("Mensagem incompreensível"))
			.body("detail", equalTo("A propriedade 'valorTotal' não existe. "
					+ "Corrija ou remova essa propriedade e tente novamente."));
	}

	@Test
	void deveConfirmarEEntregar_ENotificarClienteUmaUnicaVez() {
		String codigo = emitirPedido();

		transicao(gerente, codigo, "confirmacao").statusCode(204);

		assertThat(emails.getMensagens()).hasSize(1);
		assertThat(emails.getMensagens().get(0).getAssunto()).isEqualTo("Thai Gourmet - Pedido confirmado");
		assertThat(emails.getMensagens().get(0).getDestinatarios()).containsExactly("cliente@test.local");

		transicao(gerente, codigo, "cancelamento").statusCode(400);
		transicao(gerente, codigo, "entrega").statusCode(204);
		transicao(gerente, codigo, "confirmacao").statusCode(400);

		assertThat(emails.getMensagens()).hasSize(1);
		given().spec(cliente).get("/v1/pedidos/{codigo}", codigo)
			.then()
			.body("status", equalTo("ENTREGUE"))
			.body("dataConfirmacao", notNullValue())
			.body("dataEntrega", notNullValue());
	}

	@Test
	void deveCancelar_ENotificarCliente() {
		String codigo = emitirPedido();

		transicao(gerente, codigo, "cancelamento").statusCode(204);
		transicao(gerente, codigo, "confirmacao").statusCode(400);

		assertThat(emails.getMensagens()).hasSize(1);
		assertThat(emails.getMensagens().get(0).getAssunto()).isEqualTo("Thai Gourmet - Pedido cancelado");
	}

	@Test
	void deveRestringirTransicoesAoResponsavelOuPermissao() {
		String codigo = emitirPedido();

		transicao(cliente, codigo, "confirmacao").statusCode(403);
		transicao(comToken(token(dados.gerente.getId(), List.of("READ"))), codigo, "confirmacao")
			.statusCode(403);
		transicao(comLeituraEEscrita(dados.outroCliente.getId(), "GERENCIAR_PEDIDOS"), codigo, "confirmacao")
			.statusCode(204);
	}

	@Test
	void deveMostrarPedidoApenasParaDonoResponsavelOuPermissao() {
		String codigo = emitirPedido();

		buscar(cliente, codigo).statusCode(200);
		buscar(gerente, codigo).statusCode(200);
		buscar(comLeituraEEscrita(dados.outroCliente.getId(), "CONSULTAR_PEDIDOS"), codigo).statusCode(200);
		buscar(comLeituraEEscrita(dados.outroCliente.getId()), codigo)
			.statusCode(403)
			.body("$", not(hasKey("cliente")));
	}

	@Test
	void deveListarPedidosApenasComFiltroProprioOuPermissao() {
		emitirPedido();

		given().spec(cliente).get("/v1/pedidos").then().statusCode(403);
		given().spec(cliente).queryParam("clienteId", dados.outroCliente.getId())
			.get("/v1/pedidos").then().statusCode(403);
		given().spec(cliente).queryParam("clienteId", dados.cliente.getId())
			.queryParam("sort", "valorTotal,desc")
			.get("/v1/pedidos")
			.then()
			.statusCode(200)
			.body("_embedded.pedidos", hasSize(1))
			.body("page.totalElements", equalTo(1));
		given().spec(gerente).queryParam("restauranteId", dados.restaurante.getId())
			.get("/v1/pedidos").then().statusCode(200);
	}

	@Test
	void deveExporLinksConformeStatusEPermissao() {
		String codigo = emitirPedido();

		buscar(gerente, codigo)
			.body("_links.keySet()", containsInAnyOrder("self", "pedidos", "confirmar", "cancelar"))
			.body("_links.confirmar.href", endsWith("/v1/pedidos/" + codigo + "/confirmacao"));
		buscar(cliente, codigo)
			.body("_links.keySet()", containsInAnyOrder("self", "pedidos"));

		transicao(gerente, codigo, "confirmacao").statusCode(204);
		buscar(gerente, codigo)
			.body("_links.keySet()", containsInAnyOrder("self", "pedidos", "entregar"));
	}

	private ValidatableResponse buscar(RequestSpecification usuario, String codigo) {
		return given().spec(usuario).get("/v1/pedidos/{codigo}", codigo).then();
	}

	private ValidatableResponse transicao(RequestSpecification usuario, String codigo, String acao) {
		return given().spec(usuario).put("/v1/pedidos/{codigo}/{acao}", codigo, acao).then();
	}

	private String emitirPedido() {
		return emitir(dados.formaPagamentoAceita.getId(), dados.produto.getId())
				.statusCode(201).extract().path("codigo");
	}

	private ValidatableResponse emitir(Long formaPagamentoId, Long produtoId) {
		var corpo = Map.of(
				"restaurante", Map.of("id", dados.restaurante.getId()),
				"formaPagamento", Map.of("id", formaPagamentoId),
				"enderecoEntrega", Map.of(
						"cep", "38400-000",
						"logradouro", "Rua Floriano Peixoto",
						"numero", "500",
						"bairro", "Brasil",
						"cidade", Map.of("id", dados.cidade.getId())),
				"itens", List.of(Map.of("produtoId", produtoId, "quantidade", 2)));

		return given().spec(cliente).contentType(ContentType.JSON).body(corpo)
				.post("/v1/pedidos").then();
	}

}
