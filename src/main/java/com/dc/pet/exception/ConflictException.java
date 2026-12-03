package com.dc.pet.exception;

/**
 * La operación choca con datos existentes (duplicados o registros
 * dependientes). Se traduce a 409.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
