package dev.hugofaria.algafood;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import dev.hugofaria.algafood.util.CenarioPedido;
import io.restassured.RestAssured;

/** Uses the same switch as production to keep HTTP sessions in Redis (localhost:6379). */
class SessaoRedisIT extends AbstractApiIT {

	private static final String SESSOES = "spring:session:sessions:*";

	@Autowired
	private CenarioPedido cenario;
	@Autowired
	private StringRedisTemplate redis;

	@LocalServerPort
	private int port;

	@DynamicPropertySource
	static void ativarSessaoNoRedis(DynamicPropertyRegistry registry) {
		registry.add("server.port", () -> 0);
		registry.add("spring.autoconfigure.exclude", () -> "");
		registry.add("spring.data.redis.database", () -> 15);
	}

	@BeforeEach
	void limparSessoes() {
		RestAssured.port = port;
		redis.delete(redis.keys(SESSOES));
	}

	@Test
	void deveManterLoginNaSessaoDoRedis() {
		var cliente = cenario.criar().cliente;

		String sessao = given().redirects().follow(false)
			.formParam("username", cliente.getEmail())
			.formParam("password", CenarioPedido.SENHA)
			.post("/login")
			.then().statusCode(302)
			.extract().cookie("SESSION");

		assertThat(redis.keys(SESSOES)).hasSize(1);
		consultarClientesAutorizados(sessao, 200);

		redis.delete(redis.keys(SESSOES));
		assertThat(given().cookie("SESSION", sessao).redirects().follow(false)
				.get("/oauth2/authorized-clients").statusCode()).isNotEqualTo(200);
	}

	private void consultarClientesAutorizados(String sessao, int statusEsperado) {
		given().cookie("SESSION", sessao).redirects().follow(false)
			.get("/oauth2/authorized-clients")
			.then().statusCode(statusEsperado);
	}

}
