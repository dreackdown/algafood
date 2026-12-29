package dev.hugofaria.algafood.core.jackson;

import org.springframework.boot.jackson.JacksonComponent;
import org.springframework.data.domain.Page;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

@JacksonComponent
public class PageJsonSerializer extends ValueSerializer<Page<?>> {

	@Override
	public void serialize(Page<?> page, JsonGenerator gen, 
			SerializationContext context) {
		
		gen.writeStartObject();
		
		gen.writePOJOProperty("content", page.getContent());
		gen.writeNumberProperty("size", page.getSize());
		gen.writeNumberProperty("totalElements", page.getTotalElements());
		gen.writeNumberProperty("totalPages", page.getTotalPages());
		gen.writeNumberProperty("number", page.getNumber());
		
		gen.writeEndObject();
	}

}
