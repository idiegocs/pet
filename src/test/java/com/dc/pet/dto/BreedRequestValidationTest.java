package com.dc.pet.dto;

import com.dc.pet.entity.BreedSize;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.groups.Default;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Comprueba las anotaciones de validación de BreedRequest sin Spring.
 */
class BreedRequestValidationTest {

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

    private static BreedRequest withLife(Integer min, Integer max) {
        return new BreedRequest(1L, "Beagle", BreedSize.MEDIUM, "Reino Unido", min, max, null);
    }

    private static Set<String> invalidFields(BreedRequest request, Class<?>... groups) {
        return validator.validate(request, groups).stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());
    }

    @Test
    void unaRazaCompletaEsValida() {
        assertThat(invalidFields(withLife(12, 15), Default.class, OnCreate.class)).isEmpty();
    }

    @Test
    void minimoMayorQueMaximoEsInvalidoConSuMensaje() {
        Set<ConstraintViolation<BreedRequest>> violations = validator.validate(withLife(15, 10));

        assertThat(violations).singleElement().satisfies(v -> {
            assertThat(v.getPropertyPath()).hasToString("lifeExpectancyRangeValid");
            assertThat(v.getMessage()).isEqualTo("la esperanza de vida mínima no puede superar a la máxima");
        });
    }

    @Test
    void minimoIgualAlMaximoOUnoSoloEsValido() {
        assertThat(invalidFields(withLife(12, 12))).isEmpty();
        assertThat(invalidFields(withLife(12, null))).isEmpty();
        assertThat(invalidFields(withLife(null, 12))).isEmpty();
    }

    @Test
    void esperanzaDeVidaFueraDe1A50EsInvalida() {
        assertThat(invalidFields(withLife(0, 51)))
                .containsExactlyInAnyOrder("lifeExpectancyMin", "lifeExpectancyMax");
    }

    @Test
    void nombreYPaisSeValidan() {
        BreedRequest request = new BreedRequest(1L, " ", null, "x".repeat(101), null, null, null);

        assertThat(invalidFields(request)).containsExactlyInAnyOrder("name", "originCountry");
        assertThat(invalidFields(new BreedRequest(1L, "x".repeat(101), null, null, null, null, null)))
                .containsExactly("name");
    }

    @Test
    void descripcionTieneLongitudMaxima() {
        assertThat(invalidFields(new BreedRequest(1L, "X", null, null, null, null, "x".repeat(16_001))))
                .containsExactly("description");
        assertThat(invalidFields(new BreedRequest(1L, "X", null, null, null, null, "x".repeat(16_000))))
                .isEmpty();
    }

    @Test
    void losTextosSeRecortanAntesDeValidar() {
        BreedRequest request = new BreedRequest(1L, " " + "x".repeat(100) + " ", null, "  ", null, null, " Curioso. ");

        assertThat(invalidFields(request)).isEmpty();
        assertThat(request.name()).hasSize(100);
        assertThat(request.originCountry()).isNull();
        assertThat(request.description()).isEqualTo("Curioso.");
    }

    @Test
    void laEspecieSoloEsObligatoriaAlCrear() {
        BreedRequest sinEspecie = new BreedRequest(null, "Beagle", null, null, null, null, null);

        assertThat(invalidFields(sinEspecie, Default.class)).isEmpty();
        assertThat(invalidFields(sinEspecie, Default.class, OnCreate.class)).containsExactly("speciesId");
    }
}
