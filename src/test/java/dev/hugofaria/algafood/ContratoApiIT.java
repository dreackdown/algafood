package dev.hugofaria.algafood;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.notNullValue;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import tools.jackson.databind.json.JsonMapper;

import dev.hugofaria.algafood.util.CenarioPedido;
import dev.hugofaria.algafood.util.ResourceUtils;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

/** Pins the JSON shapes that API clients depend on. */
class ContratoApiIT extends AbstractApiIT {

	private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10 };

	@Autowired
	private CenarioPedido cenario;
	@Autowired
	private JsonMapper jsonMapper;

	private CenarioPedido.Dados dados;
	private RequestSpecification admin;

	@BeforeEach
	void prepararDados() {
		dados = cenario.criar();
		admin = comLeituraEEscrita(dados.cliente.getId(), "EDITAR_COZINHAS", "EDITAR_RESTAURANTES");
	}

	@Test
	void devePaginarComHal() {
		given().spec(admin).queryParam("size", 1).get("/v1/cozinhas")
			.then()
			.statusCode(200)
			.contentType(ContentType.JSON)
			.body("keySet()", containsInAnyOrder("_embedded", "_links", "page"))
			.body("_embedded.cozinhas[0].keySet()", containsInAnyOrder("id", "nome", "_links"))
			.body("_embedded.cozinhas[0]._links.self.href",
					equalTo(BASE_URL + "/v1/cozinhas/" + dados.cozinha.getId()))
			.body("page.keySet()", containsInAnyOrder("size", "totalElements", "totalPages", "number"));
	}

	@Test
	void deveMontarLinksComOEnderecoPublicoDoProxy() {
		given().spec(admin)
			.header("X-Forwarded-Proto", "https")
			.header("X-Forwarded-Host", "api.algafood.test")
			.get("/v1/cozinhas")
			.then()
			.statusCode(200)
			.body("_embedded.cozinhas[0]._links.self.href",
					equalTo("https://api.algafood.test/v1/cozinhas/" + dados.cozinha.getId()));
	}

	@Test
	void deveManterFormatoDoPageJsonSerializer() throws Exception {
		var pagina = new PageImpl<>(List.of("a", "b"), PageRequest.of(0, 2), 5);

		assertThat(jsonMapper.writeValueAsString(pagina)).isEqualTo(
				"{\"content\":[\"a\",\"b\"],\"size\":2,\"totalElements\":5,\"totalPages\":3,\"number\":0}");
	}

	@Test
	void deveListarFormasDePagamentoComETag() {
		String eTag = given().spec(admin).get("/v1/formas-pagamento")
			.then()
			.statusCode(200)
			.header("Cache-Control", "max-age=10, public")
			.header("ETag", notNullValue())
			.body("_embedded.formasPagamento", hasSize(2))
			.extract().header("ETag");

		given().spec(admin).header("If-None-Match", eTag).get("/v1/formas-pagamento")
			.then().statusCode(304);
	}

	@Test
	void deveDescreverErrosDeValidacao() {
		given().spec(admin).contentType(ContentType.JSON).body(Map.of("nome", ""))
			.post("/v1/cozinhas")
			.then()
			.statusCode(400)
			.body("keySet()", containsInAnyOrder(
					"status", "type", "title", "detail", "userMessage", "timestamp", "objects"))
			.body("status", equalTo(400))
			.body("type", equalTo("https://algafood.com.br/dados-invalidos"))
			.body("timestamp", matchesPattern("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z"))
			.body("objects.name", hasItem("nome"));
	}

	@Test
	void deveDescreverCorpoComTipoInvalido() {
		given().spec(admin).contentType(ContentType.JSON)
			.body("{\"nome\": \"X\", \"taxaFrete\": \"abc\", \"cozinha\": {\"id\": 1}}")
			.post("/v1/restaurantes")
			.then()
			.statusCode(400)
			.body("title", equalTo("Mensagem incompreensível"))
			.body("detail", equalTo("A propriedade 'taxaFrete' recebeu o valor 'abc', que é de um tipo "
					+ "inválido. Corrija e informe um valor compatível com o tipo BigDecimal."));
	}

	@Test
	void deveIndicarCaminhoDaPropriedadeAninhadaDesconhecida() {
		given().spec(admin).contentType(ContentType.JSON)
			.body("{\"nome\": \"X\", \"taxaFrete\": 1, \"cozinha\": {\"id\": 1, \"nome\": \"Y\"}}")
			.post("/v1/restaurantes")
			.then()
			.statusCode(400)
			.body("detail", equalTo("A propriedade 'cozinha.nome' não existe. "
					+ "Corrija ou remova essa propriedade e tente novamente."));
	}

	@Test
	void deveDescreverJsonMalFormadoEParametroInvalido() {
		given().spec(admin).contentType(ContentType.JSON).body("{\"nome\": ")
			.post("/v1/cozinhas")
			.then().statusCode(400).body("title", equalTo("Mensagem incompreensível"));
		given().spec(admin).get("/v1/cozinhas/abc")
			.then().statusCode(400).body("title", equalTo("Parâmetro inválido"));
	}

	@Test
	void deveDescreverUrlInexistente() {
		given().spec(admin).get("/v1/inexistente")
			.then().statusCode(404).body("title", equalTo("Recurso não encontrado"));
	}

	@Test
	void deveServirSwaggerUi() {
		given().get("/swagger-ui/index.html").then().statusCode(200);
	}

	@Test
	void deveRetornar409_QuandoExcluirCozinhaEmUso() {
		given().spec(admin).delete("/v1/cozinhas/{id}", dados.cozinha.getId())
			.then().statusCode(409).body("title", equalTo("Entidade em uso"));
	}

	@Test
	void deveEnviarServirEExcluirFoto() {
		String foto = "/v1/restaurantes/" + dados.restaurante.getId()
				+ "/produtos/" + dados.produto.getId() + "/foto";

		given().spec(admin).multiPart("arquivo", "nota.txt", new byte[] { 1 }, "text/plain")
			.multiPart("descricao", "Foto").put(foto)
			.then().statusCode(400);

		given().spec(admin).multiPart("arquivo", "foto.png", PNG, "image/png")
			.multiPart("descricao", "Foto").put(foto)
			.then().statusCode(200)
			.body("contentType", equalTo("image/png"))
			.body("tamanho", equalTo(PNG.length));

		// Public on purpose: no token
		byte[] conteudo = given().accept("image/png").get(foto)
			.then().statusCode(200).contentType("image/png").extract().asByteArray();
		assertThat(conteudo).isEqualTo(PNG);

		given().spec(admin).delete(foto).then().statusCode(204);
		given().accept("image/png").get(foto).then().statusCode(404);
	}

	@Test
	void deveDocumentarTodasAsOperacoes() {
		Map<String, Map<String, Object>> paths = given().get("/v3/api-docs")
			.then()
			.statusCode(200)
			.body("components.securitySchemes.security_auth.type", equalTo("oauth2"))
			.body("components.schemas.keySet()", hasItems("Problema", "ObjetoProblema"))
			.extract().path("paths");

		String operacoes = paths.entrySet().stream()
				.flatMap(path -> path.getValue().keySet().stream()
						.map(metodo -> path.getKey() + " " + metodo.toUpperCase()))
				.sorted()
				.collect(Collectors.joining("\n"));

		assertThat(operacoes).isEqualToNormalizingNewlines(
				ResourceUtils.getContentFromResource("/contrato/openapi-operacoes.txt").strip());
	}

}
