package dev.hugofaria.algafood.api.v1.controller;

import dev.hugofaria.algafood.api.v1.assembler.PermissaoModelAssembler;
import dev.hugofaria.algafood.api.v1.model.PermissaoModel;
import dev.hugofaria.algafood.api.v1.openapi.controller.PermissaoControllerOpenApi;
import dev.hugofaria.algafood.core.security.CheckSecurity;
import dev.hugofaria.algafood.domain.model.Permissao;
import dev.hugofaria.algafood.domain.repository.PermissaoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.hateoas.CollectionModel;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(path = "/v1/permissoes", produces = MediaType.APPLICATION_JSON_VALUE)
public class PermissaoController implements PermissaoControllerOpenApi {

	@Autowired
	private PermissaoRepository permissaoRepository;
	
	@Autowired
	private PermissaoModelAssembler permissaoModelAssembler;
	
	@CheckSecurity.UsuariosGruposPermissoes.PodeConsultar
	@Override
	@GetMapping
	public CollectionModel<PermissaoModel> listar() {
		List<Permissao> todasPermissoes = permissaoRepository.findAll();
		
		return permissaoModelAssembler.toCollectionModel(todasPermissoes);
	}
	
}
