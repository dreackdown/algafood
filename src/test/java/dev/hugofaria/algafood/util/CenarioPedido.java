package dev.hugofaria.algafood.util;

import java.math.BigDecimal;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import dev.hugofaria.algafood.domain.model.Cidade;
import dev.hugofaria.algafood.domain.model.Cozinha;
import dev.hugofaria.algafood.domain.model.Estado;
import dev.hugofaria.algafood.domain.model.FormaPagamento;
import dev.hugofaria.algafood.domain.model.Grupo;
import dev.hugofaria.algafood.domain.model.Permissao;
import dev.hugofaria.algafood.domain.model.Produto;
import dev.hugofaria.algafood.domain.model.Restaurante;
import dev.hugofaria.algafood.domain.model.Usuario;
import dev.hugofaria.algafood.domain.repository.CidadeRepository;
import dev.hugofaria.algafood.domain.repository.CozinhaRepository;
import dev.hugofaria.algafood.domain.repository.EstadoRepository;
import dev.hugofaria.algafood.domain.repository.FormaPagamentoRepository;
import dev.hugofaria.algafood.domain.repository.GrupoRepository;
import dev.hugofaria.algafood.domain.repository.PermissaoRepository;
import dev.hugofaria.algafood.domain.repository.ProdutoRepository;
import dev.hugofaria.algafood.domain.repository.RestauranteRepository;
import dev.hugofaria.algafood.domain.repository.UsuarioRepository;

/** Creates everything an order depends on: two restaurants, users and payment methods. */
@Component
public class CenarioPedido {

	public static final String SENHA = "123";

	@Autowired
	private EstadoRepository estadoRepository;
	@Autowired
	private CidadeRepository cidadeRepository;
	@Autowired
	private CozinhaRepository cozinhaRepository;
	@Autowired
	private FormaPagamentoRepository formaPagamentoRepository;
	@Autowired
	private PermissaoRepository permissaoRepository;
	@Autowired
	private GrupoRepository grupoRepository;
	@Autowired
	private UsuarioRepository usuarioRepository;
	@Autowired
	private RestauranteRepository restauranteRepository;
	@Autowired
	private ProdutoRepository produtoRepository;
	@Autowired
	private PasswordEncoder passwordEncoder;

	public Dados criar() {
		var dados = new Dados();

		var estado = new Estado();
		estado.setNome("Minas Gerais");
		estado = estadoRepository.save(estado);

		var cidade = new Cidade();
		cidade.setNome("Uberlândia");
		cidade.setEstado(estado);
		dados.cidade = cidadeRepository.save(cidade);

		var cozinha = new Cozinha();
		cozinha.setNome("Tailandesa");
		dados.cozinha = cozinhaRepository.save(cozinha);

		dados.formaPagamentoAceita = criarFormaPagamento("Cartão de crédito");
		dados.formaPagamentoNaoAceita = criarFormaPagamento("Dinheiro");

		var permissao = new Permissao();
		permissao.setNome("EDITAR_COZINHAS");
		permissao.setDescricao("Permite editar cozinhas");
		permissao = permissaoRepository.save(permissao);

		var grupo = new Grupo();
		grupo.setNome("Gerente");
		grupo.adicionarPermissao(permissao);
		grupo = grupoRepository.save(grupo);

		dados.cliente = criarUsuario("Maria Cliente", "cliente@test.local", grupo);
		dados.outroCliente = criarUsuario("José Outro", "outro@test.local", null);
		dados.gerente = criarUsuario("João Gerente", "gerente@test.local", null);

		dados.restaurante = criarRestaurante("Thai Gourmet", "10.00", dados, dados.gerente);
		dados.outroRestaurante = criarRestaurante("Thai Delivery", "9.50", dados, null);

		dados.produto = criarProduto("Porco agridoce", "78.90", dados.restaurante);
		dados.outroProduto = criarProduto("Camarão tailandês", "110.00", dados.restaurante);
		dados.produtoDeOutroRestaurante = criarProduto("Salada picante", "87.20", dados.outroRestaurante);

		return dados;
	}

	private FormaPagamento criarFormaPagamento(String descricao) {
		var formaPagamento = new FormaPagamento();
		formaPagamento.setDescricao(descricao);
		return formaPagamentoRepository.save(formaPagamento);
	}

	private Usuario criarUsuario(String nome, String email, Grupo grupo) {
		var usuario = new Usuario();
		usuario.setNome(nome);
		usuario.setEmail(email);
		usuario.setSenha(passwordEncoder.encode(SENHA));
		if (grupo != null) {
			usuario.adicionarGrupo(grupo);
		}
		return usuarioRepository.save(usuario);
	}

	private Restaurante criarRestaurante(String nome, String taxaFrete, Dados dados, Usuario responsavel) {
		var restaurante = new Restaurante();
		restaurante.setNome(nome);
		restaurante.setTaxaFrete(new BigDecimal(taxaFrete));
		restaurante.setCozinha(dados.cozinha);
		restaurante.adicionarFormaPagamento(dados.formaPagamentoAceita);
		if (responsavel != null) {
			restaurante.adicionarResponsavel(responsavel);
		}
		return restauranteRepository.save(restaurante);
	}

	private Produto criarProduto(String nome, String preco, Restaurante restaurante) {
		var produto = new Produto();
		produto.setNome(nome);
		produto.setDescricao("Descrição de " + nome);
		produto.setPreco(new BigDecimal(preco));
		produto.setAtivo(true);
		produto.setRestaurante(restaurante);
		return produtoRepository.save(produto);
	}

	public static class Dados {
		public Cidade cidade;
		public Cozinha cozinha;
		public FormaPagamento formaPagamentoAceita;
		public FormaPagamento formaPagamentoNaoAceita;
		public Usuario cliente;
		public Usuario outroCliente;
		public Usuario gerente;
		public Restaurante restaurante;
		public Restaurante outroRestaurante;
		public Produto produto;
		public Produto outroProduto;
		public Produto produtoDeOutroRestaurante;
	}

}
