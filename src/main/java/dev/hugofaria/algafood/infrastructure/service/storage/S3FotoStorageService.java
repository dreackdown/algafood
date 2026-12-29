package dev.hugofaria.algafood.infrastructure.service.storage;

import org.springframework.beans.factory.annotation.Autowired;

import dev.hugofaria.algafood.core.storage.StorageProperties;
import dev.hugofaria.algafood.domain.service.FotoStorageService;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ObjectCannedACL;

public class S3FotoStorageService implements FotoStorageService {

	@Autowired
	private S3Client s3Client;
	
	@Autowired
	private StorageProperties storageProperties;
	
	@Override
	public FotoRecuperada recuperar(String nomeArquivo) {
		String caminhoArquivo = getCaminhoArquivo(nomeArquivo);
		
		var url = s3Client.utilities().getUrl(request -> request
				.bucket(storageProperties.getS3().getBucket())
				.key(caminhoArquivo));
		
		return FotoRecuperada.builder()
				.url(url.toString()).build();
	}

	@Override
	public void armazenar(NovaFoto novaFoto) {
		try {
			String caminhoArquivo = getCaminhoArquivo(novaFoto.getNomeAquivo());
			
			// The SDK needs the length up front. @FileSize keeps photos small enough to buffer.
			var conteudo = RequestBody.fromBytes(novaFoto.getInputStream().readAllBytes());
			
			s3Client.putObject(request -> request
					.bucket(storageProperties.getS3().getBucket())
					.key(caminhoArquivo)
					.contentType(novaFoto.getContentType())
					.acl(ObjectCannedACL.PUBLIC_READ), conteudo);
		} catch (Exception e) {
			throw new StorageException("Não foi possível enviar arquivo para Amazon S3.", e);
		}
	}

	@Override
	public void remover(String nomeArquivo) {
		try {
			String caminhoArquivo = getCaminhoArquivo(nomeArquivo);

			s3Client.deleteObject(request -> request
					.bucket(storageProperties.getS3().getBucket())
					.key(caminhoArquivo));
		} catch (Exception e) {
			throw new StorageException("Não foi possível excluir arquivo na Amazon S3.", e);
		}
	}
	
	private String getCaminhoArquivo(String nomeArquivo) {
		return String.format("%s/%s", storageProperties.getS3().getDiretorioFotos(), nomeArquivo);
	}

}
