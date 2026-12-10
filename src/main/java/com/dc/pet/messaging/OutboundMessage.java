package com.dc.pet.messaging;

import tools.jackson.databind.JsonNode;

/**
 * Mensaje tal como se publica: se serializa a JSON como
 * {@code {"id": ..., "description": ..., "detail": {...}}}.
 *
 * @param id          identificador único del mensaje; también es su message-id
 * @param description texto descriptivo
 * @param detail      objeto JSON libre con los datos del mensaje
 */
public record OutboundMessage(String id, String description, JsonNode detail) {
}
