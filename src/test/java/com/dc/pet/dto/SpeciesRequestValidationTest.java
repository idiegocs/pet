package com.dc.pet.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Comprueba las anotaciones de validación de SpeciesRequest sin Spring.
 */
class SpeciesRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    void elNombreSeRecortaAntesDeComprobarLaLongitud() {
        SpeciesRequest request = new SpeciesRequest("  " + "x".repeat(50) + "  ");

        assertThat(validator.validate(request)).isEmpty();
        assertThat(request.name()).hasSize(50);
    }

    @Test
    void nombreVacioOLargoEsInvalido() {
        assertThat(validator.validate(new SpeciesRequest("   "))).hasSize(1);
        assertThat(validator.validate(new SpeciesRequest(null))).hasSize(1);
        assertThat(validator.validate(new SpeciesRequest("x".repeat(51)))).hasSize(1);
    }
}
