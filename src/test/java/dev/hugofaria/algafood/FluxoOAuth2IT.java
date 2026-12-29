package dev.hugofaria.algafood;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.util.StreamUtils;
import org.springframework.web.util.UriComponentsBuilder;

import dev.hugofaria.algafood.util.CenarioPedido;
import io.restassured.filter.cookie.CookieFilter;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;

/** Walks the authorization server the way a browser and a client would. */
class FluxoOAuth2IT extends AbstractApiIT {

	private static final String REDIRECT_URI = "http://127.0.0.1:8080/authorized";
	private static final String SEGREDO = "test-secret";

	@Autowired
	private CenarioPedido cenario;
	@Autowired
	private JdbcTemplate jdbcTemplate;
	@Autowired
	private PasswordEncoder passwordEncoder;

	private CenarioPedido.Dados dados;
	private CookieFilter navegador;

	@BeforeEach
	void prepararDados() throws Exception {
		dados = cenario.criar();
		navegador = new CookieFilter();
		inserirClientesDoSeedDeDesenvolvimento();
	}

	@Test
	void deveEmitirTokenComClientCredentials() {
		String token = given().auth().preemptive().basic("algafood-backend", SEGREDO)
			.formParam("grant_type", "client_credentials")
			.formParam("scope", "READ")
			.post("/oauth2/token")
			.then()
			.statusCode(200)
			.body("token_type", equalTo("Bearer"))
			.extract().path("access_token");

		given().spec(comToken(token)).get("/v1/cozinhas").then().statusCode(200);
	}

	@Test
	void deveRejeitarClienteComSegredoErrado() {
		given().auth().preemptive().basic("algafood-backend", "errado")
			.formParam("grant_type", "client_credentials")
			.post("/oauth2/token")
			.then().statusCode(401);
	}

	@Test
	void deveRejeitarLoginComSenhaErrada() {
		login("errada").then().statusCode(302)
			.header("Location", containsString("/login?error"));
	}

	@Test
	void devePercorrerLoginConsentimentoTokenRefreshERevogacao() {
		String authorize = UriComponentsBuilder.fromPath("/oauth2/authorize")
				.queryParam("response_type", "code")
				.queryParam("client_id", "algafood-web")
				.queryParam("redirect_uri", REDIRECT_URI)
				.queryParam("scope", "READ%20WRITE")
				.queryParam("state", "abc")
				.build().toUriString();

		// Login
		navegar(authorize).then().statusCode(302).header("Location", containsString("/login"));
		navegar("/login").then().statusCode(200).body(containsString("password"));
		login(CenarioPedido.SENHA).then().statusCode(302)
			.header("Location", containsString("/oauth2/authorize"));

		// Consent
		Response redirecionamento = navegar(authorize);
		redirecionamento.then().statusCode(302).header("Location", containsString("/oauth2/consent"));
		String pagina = navegar(redirecionamento.header("Location")).then()
			.statusCode(200)
			.body(containsString("algafood-web"))
			.body(containsString("cliente@test.local"))
			.extract().asString();

		String location = given().filter(navegador).redirects().follow(false)
			.formParam("client_id", "algafood-web")
			.formParam("state", extrair(pagina, "name=\"state\" value=\"([^\"]+)\""))
			.formParam("scope", "READ", "WRITE")
			.post("/oauth2/authorize")
			.then().statusCode(302)
			.extract().header("Location");
		assertThat(location).startsWith(REDIRECT_URI).contains("state=abc");

		// Token
		JsonPath tokens = given().auth().preemptive().basic("algafood-web", SEGREDO)
			.formParam("grant_type", "authorization_code")
			.formParam("redirect_uri", REDIRECT_URI)
			.formParam("code", extrair(location, "code=([^&]+)"))
			.post("/oauth2/token")
			.then().statusCode(200)
			.body("refresh_token", notNullValue())
			.extract().jsonPath();
		String accessToken = tokens.getString("access_token");

		introspectar(accessToken, true);
		JsonPath claims = given().auth().preemptive().basic("algafood-web", SEGREDO)
			.formParam("token", accessToken).post("/oauth2/introspect").jsonPath();
		assertThat(claims.getString("usuario_id")).isEqualTo(dados.cliente.getId().toString());
		assertThat(claims.getList("authorities")).asString().contains("EDITAR_COZINHAS");
		given().spec(comToken(accessToken)).contentType(ContentType.JSON).body("{\"nome\": \"Chinesa\"}")
			.post("/v1/cozinhas").then().statusCode(201);

		// Refresh rotates the token
		String novoRefreshToken = refresh(tokens.getString("refresh_token")).then()
			.statusCode(200)
			.extract().path("refresh_token");
		assertThat(novoRefreshToken).isNotEqualTo(tokens.getString("refresh_token"));

		// Revocation
		navegar("/oauth2/authorized-clients").then().statusCode(200)
			.body(containsString("AlgaFood Web"));
		given().filter(navegador).redirects().follow(false)
			.formParam("client_id", "algafood-web")
			.post("/oauth2/authorized-clients/revoke")
			.then().statusCode(302);
		navegar("/oauth2/authorized-clients").then().statusCode(200)
			.body(not(containsString("AlgaFood Web")));
		refresh(novoRefreshToken).then().statusCode(400).body("error", equalTo("invalid_grant"));
		introspectar(accessToken, false);
	}

	private Response navegar(String url) {
		return given().filter(navegador).redirects().follow(false).urlEncodingEnabled(false)
				.accept(ContentType.HTML).get(url);
	}

	private Response login(String senha) {
		return given().filter(navegador).redirects().follow(false)
				.formParam("username", dados.cliente.getEmail())
				.formParam("password", senha)
				.post("/login");
	}

	private Response refresh(String refreshToken) {
		return given().auth().preemptive().basic("algafood-web", SEGREDO)
				.formParam("grant_type", "refresh_token")
				.formParam("refresh_token", refreshToken)
				.post("/oauth2/token");
	}

	private void introspectar(String token, boolean ativo) {
		given().auth().preemptive().basic("algafood-web", SEGREDO)
			.formParam("token", token)
			.post("/oauth2/introspect")
			.then().statusCode(200).body("active", equalTo(ativo));
	}

	private String extrair(String texto, String regex) {
		Matcher matcher = Pattern.compile(regex).matcher(texto);
		assertThat(matcher.find()).as("%s em %s", regex, texto).isTrue();
		return matcher.group(1);
	}

	/**
	 * Uses the rows of the development seed on purpose: their settings columns
	 * hold serialized JSON that must stay readable across Spring Security upgrades.
	 */
	private void inserirClientesDoSeedDeDesenvolvimento() throws Exception {
		String seed = StreamUtils.copyToString(
				new ClassPathResource("db/testdata/afterMigrate.sql").getInputStream(), StandardCharsets.UTF_8);
		Matcher inserts = Pattern.compile("INSERT INTO oauth2_registered_client.*?\\);",
				Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(seed);

		while (inserts.find()) {
			jdbcTemplate.execute(inserts.group());
		}

		jdbcTemplate.update("update oauth2_registered_client set client_secret = ?",
				passwordEncoder.encode(SEGREDO));
	}

}
