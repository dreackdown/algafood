package dev.hugofaria.algafood;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.TimeZone;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.TestSocketUtils;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

import dev.hugofaria.algafood.util.DatabaseCleaner;
import dev.hugofaria.algafood.util.EnvioEmailServiceGravador;
import dev.hugofaria.algafood.util.TestKeyStore;
import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.specification.RequestSpecification;

/**
 * Base for the integration tests. All of them share one context and one real
 * HTTP server. The port is picked before the context starts because the
 * resource server fetches its keys from this same application (jwk-set-uri).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@TestPropertySource("/application-test.properties")
public abstract class AbstractApiIT {

	protected static final int PORT = TestSocketUtils.findAvailableTcpPort();
	protected static final String BASE_URL = "http://localhost:" + PORT;

	private static final Path KEY_STORE = TestKeyStore.generate();

	static {
		// Same default that AlgafoodApiApplication.main() sets; @SpringBootTest never calls it.
		TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
	}

	@Autowired
	protected DatabaseCleaner databaseCleaner;

	@Autowired
	protected EnvioEmailServiceGravador emails;

	@Autowired
	private JWKSource<SecurityContext> jwkSource;

	@DynamicPropertySource
	static void configurar(DynamicPropertyRegistry registry) throws IOException {
		Path fotos = Files.createTempDirectory("algafood-it-fotos");

		registry.add("algafood.test.port", () -> PORT);
		registry.add("algafood.auth.provider-url", () -> BASE_URL);
		registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", () -> BASE_URL + "/oauth2/jwks");
		registry.add("algafood.jwt.keystore.jks-location", () -> KEY_STORE.toUri().toString());
		registry.add("algafood.jwt.keystore.password", () -> TestKeyStore.PASSWORD);
		registry.add("algafood.jwt.keystore.keypair-alias", () -> TestKeyStore.ALIAS);
		registry.add("algafood.storage.local.diretorio-fotos", fotos::toString);
	}

	@BeforeEach
	void prepararAmbiente() {
		RestAssured.reset();
		RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
		RestAssured.port = PORT;

		databaseCleaner.clearTables();
		emails.limpar();
	}

	/** Signs a token with the same claims that the authorization server issues. */
	protected String token(Long usuarioId, List<String> escopos, String... permissoes) {
		Instant agora = Instant.now();

		JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
				.issuer(BASE_URL)
				.subject("usuario@test.local")
				.issuedAt(agora)
				.expiresAt(agora.plusSeconds(300))
				.claim("scope", escopos)
				.claim("authorities", List.of(permissoes));

		if (usuarioId != null) {
			claims.claim("usuario_id", usuarioId.toString());
		}

		return new NimbusJwtEncoder(jwkSource)
				.encode(JwtEncoderParameters.from(claims.build()))
				.getTokenValue();
	}

	protected RequestSpecification comToken(String token) {
		return new RequestSpecBuilder()
				.addHeader("Authorization", "Bearer " + token)
				.build();
	}

	protected RequestSpecification comLeituraEEscrita(Long usuarioId, String... permissoes) {
		return comToken(token(usuarioId, List.of("READ", "WRITE"), permissoes));
	}

}
