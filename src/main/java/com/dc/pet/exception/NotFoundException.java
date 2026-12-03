package com.dc.pet.exception;

/**
 * El recurso indicado en la ruta no existe. Se traduce a 404.
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String resource, Object id) {
        super("No existe %s con id %s".formatted(resource, id));
    }
}
