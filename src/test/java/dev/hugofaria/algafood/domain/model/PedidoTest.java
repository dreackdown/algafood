package dev.hugofaria.algafood.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import dev.hugofaria.algafood.domain.event.PedidoCanceladoEvent;
import dev.hugofaria.algafood.domain.event.PedidoConfirmadoEvent;
import dev.hugofaria.algafood.domain.exception.NegocioException;

class PedidoTest {

	private static final Map<StatusPedido, Consumer<Pedido>> TRANSICOES = Map.of(
			StatusPedido.CONFIRMADO, Pedido::confirmar,
			StatusPedido.ENTREGUE, Pedido::entregar,
			StatusPedido.CANCELADO, Pedido::cancelar);

	@ParameterizedTest
	@CsvSource({ "CRIADO,CONFIRMADO", "CRIADO,CANCELADO", "CONFIRMADO,ENTREGUE" })
	void devePermitirTransicao(StatusPedido origem, StatusPedido destino) {
		Pedido pedido = pedidoCom(origem);

		TRANSICOES.get(destino).accept(pedido);

		assertThat(pedido.getStatus()).isEqualTo(destino);
	}

	@ParameterizedTest
	@CsvSource({
			"CRIADO,ENTREGUE",
			"CONFIRMADO,CONFIRMADO", "CONFIRMADO,CANCELADO",
			"ENTREGUE,CONFIRMADO", "ENTREGUE,ENTREGUE", "ENTREGUE,CANCELADO",
			"CANCELADO,CONFIRMADO", "CANCELADO,ENTREGUE", "CANCELADO,CANCELADO" })
	void deveRejeitarTransicaoSemEfeitosColaterais(StatusPedido origem, StatusPedido destino) {
		Pedido pedido = pedidoCom(origem);

		assertThatThrownBy(() -> TRANSICOES.get(destino).accept(pedido))
				.isInstanceOf(NegocioException.class);

		assertThat(pedido.getStatus()).isEqualTo(origem);
		assertThat(pedido.getDataConfirmacao()).isNull();
		assertThat(pedido.getDataEntrega()).isNull();
		assertThat(pedido.getDataCancelamento()).isNull();
		assertThat(eventos(pedido)).isEmpty();
	}

	@Test
	void deveRegistrarDataEEvento_QuandoConfirmar() {
		Pedido pedido = pedidoCom(StatusPedido.CRIADO);

		pedido.confirmar();

		assertThat(pedido.getDataConfirmacao()).isNotNull();
		assertThat(eventos(pedido)).hasSize(1).first().isInstanceOf(PedidoConfirmadoEvent.class);
	}

	@Test
	void deveRegistrarDataEEvento_QuandoCancelar() {
		Pedido pedido = pedidoCom(StatusPedido.CRIADO);

		pedido.cancelar();

		assertThat(pedido.getDataCancelamento()).isNotNull();
		assertThat(eventos(pedido)).hasSize(1).first().isInstanceOf(PedidoCanceladoEvent.class);
	}

	@Test
	void deveRegistrarDataSemEvento_QuandoEntregar() {
		Pedido pedido = pedidoCom(StatusPedido.CONFIRMADO);

		pedido.entregar();

		assertThat(pedido.getDataEntrega()).isNotNull();
		assertThat(eventos(pedido)).isEmpty();
	}

	@Test
	void deveSomarItensETaxaFrete_QuandoCalcularValorTotal() {
		Pedido pedido = new Pedido();
		pedido.setTaxaFrete(new BigDecimal("10.00"));
		pedido.getItens().add(item("78.90", 2));
		pedido.getItens().add(item("0.10", 3));

		pedido.calcularValorTotal();

		assertThat(pedido.getSubtotal()).isEqualByComparingTo("158.10");
		assertThat(pedido.getValorTotal()).isEqualByComparingTo("168.10");
	}

	private Pedido pedidoCom(StatusPedido status) {
		Pedido pedido = new Pedido();
		ReflectionTestUtils.setField(pedido, "status", status);
		return pedido;
	}

	private ItemPedido item(String precoUnitario, int quantidade) {
		ItemPedido item = new ItemPedido();
		item.setPrecoUnitario(new BigDecimal(precoUnitario));
		item.setQuantidade(quantidade);
		return item;
	}

	private Collection<Object> eventos(Pedido pedido) {
		return ReflectionTestUtils.invokeMethod(pedido, "domainEvents");
	}

}
