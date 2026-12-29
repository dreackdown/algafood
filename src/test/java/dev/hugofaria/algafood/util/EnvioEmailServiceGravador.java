package dev.hugofaria.algafood.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import dev.hugofaria.algafood.domain.service.EnvioEmailService;

/**
 * Records the messages after handing them to the real (fake) implementation,
 * so that the FreeMarker template is rendered as well.
 */
@Primary
@Component
public class EnvioEmailServiceGravador implements EnvioEmailService {

	@Autowired
	@Qualifier("envioEmailService")
	private EnvioEmailService delegate;

	private final List<Mensagem> mensagens = Collections.synchronizedList(new ArrayList<>());

	@Override
	public void enviar(Mensagem mensagem) {
		delegate.enviar(mensagem);
		mensagens.add(mensagem);
	}

	public List<Mensagem> getMensagens() {
		return List.copyOf(mensagens);
	}

	public void limpar() {
		mensagens.clear();
	}

}
