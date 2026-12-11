package com.dc.pet.logging;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RequestIdsTest {

    @AfterEach
    void limpiarMdc() {
        MDC.clear();
    }

    @ParameterizedTest
    @ValueSource(strings = {"pedido-42", "a", "3f1c2b4e-0000-4000-8000-000000000001", "svc.v1:abc_9"})
    void reutilizaUnValorValido(String value) {
        assertThat(RequestIds.resolve(value)).isEqualTo(value);
    }

    @Test
    void aceptaHasta64Caracteres() {
        String max = "a".repeat(64);
        assertThat(RequestIds.resolve(max)).isEqualTo(max);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"con espacio", "linea\nfalsa", "a;b", "ñandú", "x\t"})
    void generaUnUuidSiElValorNoEsValido(String value) {
        assertThat(UUID.fromString(RequestIds.resolve(value))).isNotNull();
    }

    @Test
    void generaUnUuidSiPasaDe64Caracteres() {
        String tooLong = "a".repeat(65);
        assertThat(RequestIds.resolve(tooLong)).isNotEqualTo(tooLong);
        assertThat(UUID.fromString(RequestIds.resolve(tooLong))).isNotNull();
    }

    @Test
    void currentEstaVacioFueraDeUnaPeticion() {
        assertThat(RequestIds.current()).isEmpty();
    }

    @Test
    void currentDevuelveElValorDelMdc() {
        MDC.put(RequestIds.MDC_KEY, "pedido-42");
        assertThat(RequestIds.current()).contains("pedido-42");
    }
}
