package dev.hugofaria.algafood;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import dev.hugofaria.algafood.util.CenarioPedido;
import io.restassured.http.ContentType;

class AutorizacaoIT extends AbstractApiIT {

	private static final Map<String, String> COZINHA = Map.of("nome", "Chinesa");

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping handlerMapping;

	@Autowired
	private CenarioPedido cenario;

	private CenarioPedido.Dados dados;

	@BeforeEach
	void prepararDados() {
		dados = cenario.criar();
	}

	/**
	 * The resource server filter chain has no authorizeHttpRequests rule, so an
	 * endpoint without @CheckSecurity is open to anonymous callers. Adding one
	 * to this list must be a deliberate decision.
	 */
	@Test
	void apenasEndpointsConhecidosPodemFicarSemCheckSecurity() {
		Set<String> desprotegidos = handlerMapping.getHandlerMethods().entrySet().stream()
				.filter(entry -> entry.getKey().getPatternValues().stream().anyMatch(p -> p.startsWith("/v1")))
				.filter(entry -> !AnnotatedElementUtils.hasAnnotation(
						entry.getValue().getMethod(), PreAuthorize.class))
				.map(entry -> entry.getKey().getMethodsCondition().getMethods()
						+ " " + entry.getKey().getPatternValues())
				.collect(Collectors.toSet());

		assertThat(desprotegidos).containsExactlyInAnyOrder(
				"[GET] [/v1]",
				"[POST] [/v1/usuarios]",
				"[GET] [/v1/restaurantes/{restauranteId}/produtos/{produtoId}/foto]");
	}

	@Test
	void deveNegarAcessoAnonimo() {
		given().get("/v1/cozinhas")
			.then().statusCode(403).body("title", equalTo("Acesso negado"));
		given().contentType(ContentType.JSON).body(COZINHA).post("/v1/cozinhas")
			.then().statusCode(403);
	}

	@Test
	void deveRetornar401_QuandoTokenForInvalido() {
		String token = token(1L, List.of("READ"));
		String adulterado = token.substring(0, token.lastIndexOf('.') + 1) + "YXNzaW5hdHVyYQ";

		given().header("Authorization", "Bearer " + adulterado).get("/v1/cozinhas")
			.then().statusCode(401);
	}

	@Test
	void deveExigirEscopoEPermissaoJuntos() {
		criarCozinha(token(1L, List.of("READ", "WRITE")), 403);
		criarCozinha(token(1L, List.of("READ"), "EDITAR_COZINHAS"), 403);
		criarCozinha(token(1L, List.of("WRITE"), "EDITAR_COZINHAS"), 201);

		given().spec(comToken(token(1L, List.of("WRITE")))).get("/v1/cozinhas")
			.then().statusCode(403);
	}

	@Test
	void responsavelDeveAbrirApenasOProprioRestaurante() {
		var gerente = comLeituraEEscrita(dados.gerente.getId());

		given().spec(gerente).put("/v1/restaurantes/{id}/abertura", dados.restaurante.getId())
			.then().statusCode(204);
		given().spec(gerente).put("/v1/restaurantes/{id}/abertura", dados.outroRestaurante.getId())
			.then().statusCode(403);
		given().spec(gerente).delete("/v1/restaurantes/{id}/ativo", dados.restaurante.getId())
			.then().statusCode(403);
	}

	@Test
	void usuarioDeveAlterarApenasAPropriaSenha() {
		var corpo = Map.of("senhaAtual", CenarioPedido.SENHA, "novaSenha", "nova-senha");
		var cliente = comLeituraEEscrita(dados.cliente.getId());

		given().spec(cliente).contentType(ContentType.JSON).body(corpo)
			.put("/v1/usuarios/{id}/senha", dados.outroCliente.getId()).then().statusCode(403);
		given().spec(cliente).contentType(ContentType.JSON).body(corpo)
			.put("/v1/usuarios/{id}/senha", dados.cliente.getId()).then().statusCode(204);
		given().spec(cliente).contentType(ContentType.JSON).body(corpo)
			.put("/v1/usuarios/{id}/senha", dados.cliente.getId()).then().statusCode(400);
	}

	@Test
	void deveCadastrarUsuarioSemAutenticacao_SemDevolverSenha() {
		given().contentType(ContentType.JSON)
			.body(Map.of("nome", "Novo", "email", "novo@test.local", "senha", "123"))
			.post("/v1/usuarios")
			.then()
			.statusCode(201)
			.body("email", equalTo("novo@test.local"))
			.body("$", not(hasKey("senha")));
	}

	private void criarCozinha(String token, int statusEsperado) {
		given().spec(comToken(token)).contentType(ContentType.JSON).body(COZINHA)
			.post("/v1/cozinhas")
			.then().statusCode(statusEsperado);
	}

}
