package com.dc.pet.dto;

/**
 * Normalización de los textos de las peticiones. Se aplica en el constructor
 * de cada record, antes de validar, para que los límites de longitud se
 * comprueben sobre el valor que realmente se guarda.
 */
final class Text {

    /**
     * Máximo para columnas TEXT (65.535 bytes): en utf8mb4 un carácter ocupa
     * hasta 4 bytes, así que caben con seguridad 16.383 caracteres.
     */
    static final int TEXT_MAX_LENGTH = 16_000;

    private Text() {
    }

    /** Quita los espacios de los extremos; null sigue siendo null. */
    static String strip(String value) {
        return value == null ? null : value.strip();
    }

    /** Como {@link #strip}, pero un texto en blanco pasa a null (campos opcionales). */
    static String stripToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
