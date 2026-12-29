package dev.hugofaria.algafood.infrastructure.service.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import dev.hugofaria.algafood.core.storage.StorageConfig;
import dev.hugofaria.algafood.core.storage.StorageProperties;
import dev.hugofaria.algafood.domain.service.FotoStorageService;
import dev.hugofaria.algafood.domain.service.FotoStorageService.NovaFoto;
import software.amazon.awssdk.services.s3.S3Client;

/** Runs the production S3 configuration against S3Mock on port 9090. */
class S3FotoStorageServiceIT {

	private static final byte[] CONTEUDO = "conteúdo".getBytes(StandardCharsets.UTF_8);

	private final String bucket = "fotos-" + UUID.randomUUID();

	private final ApplicationContextRunner aplicacao = new ApplicationContextRunner()
			.withUserConfiguration(PropriedadesConfig.class, StorageConfig.class, StorageProperties.class)
			.withPropertyValues(
					"algafood.storage.tipo=s3",
					"algafood.storage.s3.id-chave-acesso=test",
					"algafood.storage.s3.chave-acesso-secreta=test",
					"algafood.storage.s3.bucket=" + bucket,
					"algafood.storage.s3.regiao=sa-east-1",
					"algafood.storage.s3.diretorio-fotos=catalogo");

	// Read by the SDK itself. An IP address makes it use path-style URLs.
	private final ApplicationContextRunner comS3Mock = aplicacao
			.withSystemProperties("aws.endpointUrlS3=http://127.0.0.1:9090");

	@Test
	void deveEnviarAbrirEExcluirFoto() {
		comS3Mock.run(contexto -> {
			FotoStorageService storage = contexto.getBean(FotoStorageService.class);
			criarBucket(contexto.getBean(S3Client.class));

			storage.armazenar(novaFoto("açaí grande.png"));

			String url = storage.recuperar("açaí grande.png").getUrl();
			HttpResponse<byte[]> resposta = baixar(url);
			assertThat(url).contains("/" + bucket + "/catalogo/");
			assertThat(resposta.statusCode()).isEqualTo(200);
			assertThat(resposta.headers().firstValue("Content-Type")).hasValue("image/png");
			assertThat(resposta.body()).isEqualTo(CONTEUDO);

			storage.substituir("açaí grande.png", novaFoto("nova.png"));

			assertThat(baixar(url).statusCode()).isEqualTo(404);
			assertThat(baixar(storage.recuperar("nova.png").getUrl()).statusCode()).isEqualTo(200);
		});
	}

	@Test
	void deveLancarStorageException_QuandoBucketNaoExistir() {
		comS3Mock.run(contexto -> assertThatThrownBy(
				() -> contexto.getBean(FotoStorageService.class).armazenar(novaFoto("foto.png")))
				.isInstanceOf(StorageException.class));
	}

	@Test
	void deveMontarUrlDaAws() {
		aplicacao.run(contexto -> assertThat(
				contexto.getBean(FotoStorageService.class).recuperar("foto.png").getUrl())
				.isEqualTo("https://" + bucket + ".s3.sa-east-1.amazonaws.com/catalogo/foto.png"));
	}

	private NovaFoto novaFoto(String nome) {
		return NovaFoto.builder().nomeAquivo(nome).contentType("image/png")
				.inputStream(new ByteArrayInputStream(CONTEUDO)).build();
	}

	/** Retries while the mock server is still starting. */
	private void criarBucket(S3Client s3Client) throws InterruptedException {
		for (int tentativa = 1;; tentativa++) {
			try {
				s3Client.createBucket(request -> request.bucket(bucket));
				return;
			} catch (Exception e) {
				if (tentativa == 30) {
					throw e;
				}
				Thread.sleep(Duration.ofSeconds(1));
			}
		}
	}

	private HttpResponse<byte[]> baixar(String url) throws Exception {
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(HttpRequest.newBuilder(URI.create(url)).build(),
					HttpResponse.BodyHandlers.ofByteArray());
		}
	}

	@Configuration
	@EnableConfigurationProperties
	static class PropriedadesConfig {
	}

}
