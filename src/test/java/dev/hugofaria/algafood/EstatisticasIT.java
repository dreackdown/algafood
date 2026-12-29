package dev.hugofaria.algafood;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import dev.hugofaria.algafood.util.CenarioPedido;
import io.restassured.specification.RequestSpecification;

class EstatisticasIT extends AbstractApiIT {

	private static final String VENDAS_DIARIAS = "/v1/estatisticas/vendas-diarias";

	@Autowired
	private CenarioPedido cenario;
	@Autowired
	private JdbcTemplate jdbcTemplate;

	private CenarioPedido.Dados dados;
	private RequestSpecification analista;

	@BeforeEach
	void prepararDados() {
		dados = cenario.criar();
		analista = comLeituraEEscrita(dados.gerente.getId(), "GERAR_RELATORIOS");

		inserirPedido("CONFIRMADO", "2022-10-10 01:30:00", "100.50");
		inserirPedido("ENTREGUE", "2022-10-10 12:00:00", "50.00");
		inserirPedido("CRIADO", "2022-10-10 12:00:00", "999.00");
		inserirPedido("CANCELADO", "2022-10-10 12:00:00", "999.00");
	}

	@Test
	void deveSomarApenasPedidosConfirmadosEEntregues() {
		given().spec(analista).get(VENDAS_DIARIAS)
			.then()
			.statusCode(200)
			.body("$", hasSize(1))
			.body("[0].data", equalTo("2022-10-10T00:00:00.000+00:00"))
			.body("[0].totalVendas", equalTo(2))
			.body("[0].totalFaturado", equalTo(150.5f));
	}

	@Test
	void deveAgruparConformeTimeOffset() {
		given().spec(analista).queryParam("timeOffset", "-03:00").get(VENDAS_DIARIAS)
			.then()
			.statusCode(200)
			.body("$", hasSize(2));
	}

	@Test
	void deveFiltrarPorRestauranteEPeriodo() {
		given().spec(analista).queryParam("restauranteId", dados.outroRestaurante.getId()).get(VENDAS_DIARIAS)
			.then().statusCode(200).body("$", hasSize(0));
		given().spec(analista).queryParam("dataCriacaoInicio", "2022-10-10T10:00:00Z").get(VENDAS_DIARIAS)
			.then().statusCode(200).body("[0].totalVendas", equalTo(1));
	}

	@Test
	void deveEmitirRelatorioEmPdf() {
		byte[] pdf = given().spec(analista).accept("application/pdf").get(VENDAS_DIARIAS)
			.then()
			.statusCode(200)
			.contentType("application/pdf")
			.header("Content-Disposition", "attachment; filename=vendas-diarias.pdf")
			.extract().asByteArray();

		assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
		assertThat(pdf.length).isGreaterThan(1000);
	}

	@Test
	void deveNegarSemPermissao() {
		given().spec(comLeituraEEscrita(dados.gerente.getId())).get(VENDAS_DIARIAS)
			.then().statusCode(403);
	}

	private void inserirPedido(String status, String dataCriacao, String valor) {
		jdbcTemplate.update("insert into pedido (codigo, subtotal, taxa_frete, valor_total, restaurante_id, "
				+ "usuario_cliente_id, forma_pagamento_id, endereco_cidade_id, endereco_cep, endereco_logradouro, "
				+ "endereco_numero, endereco_bairro, status, data_criacao) "
				+ "values (uuid(), ?, 0, ?, ?, ?, ?, ?, '38400-000', 'Rua A', '1', 'Centro', ?, ?)",
				new BigDecimal(valor), new BigDecimal(valor), dados.restaurante.getId(), dados.cliente.getId(),
				dados.formaPagamentoAceita.getId(), dados.cidade.getId(), status, dataCriacao);
	}

}
