package com.dc.pet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo para crear o actualizar una especie.
 */
public record SpeciesRequest(
        @NotBlank @Size(max = 50) String name
) {

    public SpeciesRequest {
        name = Text.strip(name);
    }
}
