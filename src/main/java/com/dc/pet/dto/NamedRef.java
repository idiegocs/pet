package com.dc.pet.dto;

/**
 * Referencia corta {id, name} a otro recurso, para incrustarla en una
 * respuesta (por ejemplo, la especie de una raza o de una mascota).
 */
public record NamedRef(Long id, String name) {
}
