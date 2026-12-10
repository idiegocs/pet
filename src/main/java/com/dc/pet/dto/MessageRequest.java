package com.dc.pet.dto;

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
        @NotBlank @Size(max = 255) String description,
        @NotNull @JsonObjectNotEmpty JsonNode detail
) {

    public MessageRequest {
        description = Text.strip(description);
    }
}
