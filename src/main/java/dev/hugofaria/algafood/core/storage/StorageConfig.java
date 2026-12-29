package dev.hugofaria.algafood.core.storage;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.hugofaria.algafood.core.storage.StorageProperties.TipoStorage;
import dev.hugofaria.algafood.domain.service.FotoStorageService;
import dev.hugofaria.algafood.infrastructure.service.storage.LocalFotoStorageService;
import dev.hugofaria.algafood.infrastructure.service.storage.S3FotoStorageService;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.services.s3.S3Client;

@Configuration
public class StorageConfig {

	@Autowired
	private StorageProperties storageProperties;
	
	@Bean
	@ConditionalOnProperty(name = "algafood.storage.tipo", havingValue = "s3")
	public S3Client s3Client() {
		var credentials = AwsBasicCredentials.create(
				storageProperties.getS3().getIdChaveAcesso(), 
				storageProperties.getS3().getChaveAcessoSecreta());
		
		return S3Client.builder()
				.credentialsProvider(StaticCredentialsProvider.create(credentials))
				.region(storageProperties.getS3().getRegiao())
				.build();
	}
	
	@Bean
	public FotoStorageService fotoStorageService() {
		if (TipoStorage.S3.equals(storageProperties.getTipo())) {
			return new S3FotoStorageService();
		} else {
			return new LocalFotoStorageService();
		}
	}
	
}
