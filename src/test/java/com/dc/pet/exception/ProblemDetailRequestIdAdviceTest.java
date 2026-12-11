package com.dc.pet.exception;

import com.dc.pet.logging.RequestIds;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Test unitario del advice, sin Spring: solo depende del MDC. */
class ProblemDetailRequestIdAdviceTest {

    private final ProblemDetailRequestIdAdvice advice = new ProblemDetailRequestIdAdvice();

    @AfterEach
    void limpiarMdc() {
        MDC.clear();
    }

    private Object write(Object body) {
        return advice.beforeBodyWrite(body, null, null, null, null, null);
    }

    @Test
    void soportaCualquierRespuesta() {
        assertThat(advice.supports(null, null)).isTrue();
    }

    @Test
    void anadeElRequestIdAUnProblemDetail() {
        MDC.put(RequestIds.MDC_KEY, "pedido-42");
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);

        assertThat(write(problem)).isSameAs(problem);
        assertThat(problem.getProperties()).containsEntry("requestId", "pedido-42");
    }

    @Test
    void sinRequestIdNoAnadeNada() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);

        write(problem);

        assertThat(problem.getProperties()).isNull();
    }

    @Test
    void noTocaOtrosCuerpos() {
        MDC.put(RequestIds.MDC_KEY, "pedido-42");
        Map<String, Object> body = Map.of("id", 1);

        assertThat(write(body)).isSameAs(body);
    }
}
