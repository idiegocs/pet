package com.dc.pet.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Comprueba las anotaciones de validación de PetRequest sin Spring.
 */
class PetRequestValidationTest {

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

    private static Set<String> invalidFields(PetRequest request) {
        return validator.validate(request).stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }

    private static PetRequest pet(String name, Long speciesId, LocalDate birthDate, String color,
                                  String weightKg, String microchip) {
        return new PetRequest(name, speciesId, null, null, birthDate, color,
                weightKg == null ? null : new BigDecimal(weightKg), microchip, null, null);
    }

    @Test
    void soloNombreYEspecieEsValido() {
        assertThat(invalidFields(pet("Kira", 1L, null, null, null, null))).isEmpty();
    }

    @Test
    void nombreYEspecieSonObligatorios() {
        assertThat(invalidFields(pet(null, null, null, null, null, null)))
                .containsExactlyInAnyOrder("name", "speciesId");
        assertThat(invalidFields(pet(" ", 1L, null, null, null, null))).containsExactly("name");
        assertThat(invalidFields(pet("x".repeat(101), 1L, null, null, null, null))).containsExactly("name");
    }

    @Test
    void fechaDeNacimientoNoPuedeSerFutura() {
        assertThat(invalidFields(pet("Kira", 1L, LocalDate.now(), null, null, null))).isEmpty();
        assertThat(invalidFields(pet("Kira", 1L, LocalDate.now().plusDays(1), null, null, null)))
                .containsExactly("birthDate");
    }

    @Test
    void pesoPositivoYHasta999_99() {
        assertThat(invalidFields(pet("Kira", 1L, null, null, "0.01", null))).isEmpty();
        assertThat(invalidFields(pet("Kira", 1L, null, null, "999.99", null))).isEmpty();
        assertThat(invalidFields(pet("Kira", 1L, null, null, "0", null))).containsExactly("weightKg");
        assertThat(invalidFields(pet("Kira", 1L, null, null, "-1", null))).containsExactly("weightKg");
        assertThat(invalidFields(pet("Kira", 1L, null, null, "1000", null))).containsExactly("weightKg");
    }

    @Test
    void colorYMicrochipTienenLongitudMaxima() {
        assertThat(invalidFields(pet("Kira", 1L, null, "x".repeat(51), null, "1".repeat(21))))
                .containsExactlyInAnyOrder("color", "microchip");
        assertThat(invalidFields(pet("Kira", 1L, null, "x".repeat(50), null, "1".repeat(20)))).isEmpty();
    }
}
