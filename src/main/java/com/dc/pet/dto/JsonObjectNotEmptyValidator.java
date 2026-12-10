package com.dc.pet.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import tools.jackson.databind.JsonNode;

/**
 * Valida {@link JsonObjectNotEmpty}. Un {@code null} JSON llega como
 * {@code NullNode} (no como {@code null} de Java) y se rechaza aquí.
 */
public class JsonObjectNotEmptyValidator implements ConstraintValidator<JsonObjectNotEmpty, JsonNode> {

    @Override
    public boolean isValid(JsonNode value, ConstraintValidatorContext context) {
        return value == null || (value.isObject() && !value.isEmpty());
    }
}
