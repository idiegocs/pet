package com.dc.pet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * Cuerpo para enviar un mensaje. El {@code id} no se acepta: lo genera la
 * aplicación, y Jackson descarta las propiedades que el record no tiene.
 *
 * @param description texto descriptivo del mensaje
 * @param detail      objeto JSON libre con los datos del mensaje
 */
public record MessageRequest(
        @Schema(example = "Vacuna pendiente")
        @NotBlank @Size(max = 255) String description,
        // Sin esto, springdoc describe JsonNode por sus métodos internos (array, empty...)
        @Schema(implementation = Object.class, types = "object", description = "Objeto JSON libre con al menos una propiedad",
                example = "{\"mascota\": \"Toby\", \"fecha\": \"2026-12-20\"}")
        @NotNull @JsonObjectNotEmpty JsonNode detail
) {

    public MessageRequest {
        description = Text.strip(description);
    }
}
