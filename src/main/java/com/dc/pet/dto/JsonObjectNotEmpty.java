package com.dc.pet.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * El valor debe ser un objeto JSON con al menos una propiedad: no un array,
 * un texto, un número, {@code null} ni {@code {}}. Un valor ausente se da por
 * válido; para exigirlo se combina con {@code @NotNull}.
 */
@Documented
@Constraint(validatedBy = JsonObjectNotEmptyValidator.class)
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface JsonObjectNotEmpty {

    String message() default "debe ser un objeto JSON con al menos una propiedad";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
