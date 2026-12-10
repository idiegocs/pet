package com.dc.pet.dto;

/**
 * Respuesta al aceptar un mensaje: el identificador con el que se ha publicado.
 *
 * @param id identificador del mensaje (también su message-id en el broker)
 */
public record MessageAcceptedResponse(String id) {
}
