package com.dc.pet.exception;

/**
 * El cuerpo de la petición referencia datos que no existen o no encajan
 * (especie inexistente, raza de otra especie, cambio de especie de una raza...).
 * Se traduce a 400.
 */
public class InvalidReferenceException extends RuntimeException {

    public InvalidReferenceException(String message) {
        super(message);
    }

    /** La petición referencia una especie o raza que no existe ({@code resource} en femenino). */
    public static InvalidReferenceException missing(String resource, Long id) {
        return new InvalidReferenceException("No existe la %s con id %d".formatted(resource, id));
    }
}
