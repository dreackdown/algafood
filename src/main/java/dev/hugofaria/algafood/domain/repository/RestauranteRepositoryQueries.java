package dev.hugofaria.algafood.domain.repository;

import java.math.BigDecimal;
import java.util.List;

import dev.hugofaria.algafood.domain.model.Restaurante;

public interface RestauranteRepositoryQueries {

	List<Restaurante> find(String nome, 
			BigDecimal taxaFreteInicial, BigDecimal taxaFreteFinal);
	
	List<Restaurante> findComFreteGratis(String nome);

}