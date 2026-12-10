package com.dc.pet.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Comprueba las anotaciones de validación de MessageRequest sin Spring.
 */
class MessageRequestValidationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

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

    private static JsonNode json(String text) {
        return JSON.readTree(text);
    }

    private static List<String> invalidFields(MessageRequest request) {
        return validator.validate(request).stream()
                .map(v -> v.getPropertyPath().toString())
                .toList();
    }

    @Test
    void unMensajeCompletoEsValido() {
        assertThat(invalidFields(new MessageRequest("Vacuna pendiente", json("{\"mascota\":\"Toby\"}")))).isEmpty();
    }

    @Test
    void laDescripcionSeRecortaAntesDeValidar() {
        MessageRequest request = new MessageRequest("  hola  ", json("{\"a\":1}"));

        assertThat(request.description()).isEqualTo("hola");
        assertThat(invalidFields(request)).isEmpty();
    }

    @Test
    void laDescripcionEsObligatoria() {
        assertThat(invalidFields(new MessageRequest(null, json("{\"a\":1}")))).containsExactly("description");
        assertThat(invalidFields(new MessageRequest("   ", json("{\"a\":1}")))).containsExactly("description");
    }

    @Test
    void laDescripcionAdmiteHasta255Caracteres() {
        assertThat(invalidFields(new MessageRequest("x".repeat(255), json("{\"a\":1}")))).isEmpty();
        assertThat(invalidFields(new MessageRequest("x".repeat(256), json("{\"a\":1}")))).containsExactly("description");
    }

    @Test
    void elDetalleEsObligatorio() {
        assertThat(invalidFields(new MessageRequest("hola", null))).containsExactly("detail");
    }

    @ParameterizedTest
    @ValueSource(strings = {"[\"a\",\"b\"]", "\"hola\"", "42", "true", "null", "{}"})
    void elDetalleTieneQueSerUnObjetoConContenido(String detail) {
        var violations = validator.validate(new MessageRequest("hola", json(detail)));

        assertThat(violations).singleElement().satisfies(v -> {
            assertThat(v.getPropertyPath()).hasToString("detail");
            assertThat(v.getMessage()).isEqualTo("debe ser un objeto JSON con al menos una propiedad");
        });
    }

    @Test
    void elDetallePuedeTenerObjetosYListasAnidados() {
        JsonNode detail = json("{\"mascota\":{\"nombre\":\"Canela\"},\"etiquetas\":[\"perro\",\"pequeño\"]}");

        assertThat(invalidFields(new MessageRequest("hola", detail))).isEmpty();
    }
}
