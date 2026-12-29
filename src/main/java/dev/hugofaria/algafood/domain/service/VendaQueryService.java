package dev.hugofaria.algafood.domain.service;

import java.util.List;

import dev.hugofaria.algafood.domain.filter.VendaDiariaFilter;
import dev.hugofaria.algafood.domain.model.dto.VendaDiaria;

public interface VendaQueryService {

	List<VendaDiaria> consultarVendasDiarias(VendaDiariaFilter filtro, String timeOffset);
	
}
