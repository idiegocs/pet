package com.dc.pet.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.apache.logging.log4j.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Test unitario del filtro, sin Spring: petición y respuesta simuladas. */
class RequestIdFilterTest {

    @RegisterExtension
    final LogCapture logs = LogCapture.of(RequestIdFilter.class);

    private final RequestIdFilter filter = new RequestIdFilter();
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    /** requestId que había en el MDC mientras se ejecutaba la cadena. */
    private final AtomicReference<String> mdcInChain = new AtomicReference<>();

    private final FilterChain okChain = (req, res) -> {
        mdcInChain.set(MDC.get(RequestIds.MDC_KEY));
        ((MockHttpServletResponse) res).setStatus(200);
    };

    /** Petición sin context path: el contenedor pone en el servlet path la ruta normalizada. */
    private static MockHttpServletRequest get(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setServletPath(uri);
        return request;
    }

    @Test
    void sinCabeceraGeneraUnUuidYLoDevuelve() throws Exception {
        filter.doFilter(get("/api/v1/species"), response, okChain);

        String requestId = response.getHeader(RequestIds.HEADER);
        assertThat(UUID.fromString(requestId)).isNotNull();
        assertThat(mdcInChain.get()).isEqualTo(requestId);
    }

    @Test
    void reutilizaUnaCabeceraValida() throws Exception {
        MockHttpServletRequest request = get("/api/v1/species");
        request.addHeader(RequestIds.HEADER, "pedido-42");

        filter.doFilter(request, response, okChain);

        assertThat(response.getHeader(RequestIds.HEADER)).isEqualTo("pedido-42");
        assertThat(mdcInChain.get()).isEqualTo("pedido-42");
    }

    @Test
    void ignoraUnaCabeceraInvalida() throws Exception {
        MockHttpServletRequest request = get("/api/v1/species");
        request.addHeader(RequestIds.HEADER, "linea\nfalsa");

        filter.doFilter(request, response, okChain);

        assertThat(UUID.fromString(response.getHeader(RequestIds.HEADER))).isNotNull();
    }

    @Test
    void dejaElMdcLimpioAlTerminar() throws Exception {
        filter.doFilter(get("/api/v1/species"), response, okChain);

        assertThat(MDC.get(RequestIds.MDC_KEY)).isNull();
    }

    @Test
    void escribeUnaLineaDeAccesoSinQueryStringConElRequestId() throws Exception {
        MockHttpServletRequest request = get("/api/v1/species");
        request.setQueryString("page=0");
        request.addHeader(RequestIds.HEADER, "pedido-42");

        filter.doFilter(request, response, okChain);

        assertThat(logs.events()).singleElement().satisfies(event -> {
            assertThat(event.level()).isEqualTo(Level.INFO);
            assertThat(event.message()).matches("GET /api/v1/species -> 200 \\(\\d+ ms\\)");
            assertThat(event.mdc()).containsEntry(RequestIds.MDC_KEY, "pedido-42");
        });
    }

    @Test
    void laLineaDeAccesoLlevaElEstadoDeLaRespuesta() throws Exception {
        filter.doFilter(get("/api/v1/pets/999999"), response,
                (req, res) -> ((MockHttpServletResponse) res).setStatus(404));

        assertThat(logs.events()).singleElement()
                .satisfies(event -> assertThat(event.message()).startsWith("GET /api/v1/pets/999999 -> 404 "));
    }

    @Test
    void siLaCadenaLanzaUnaExcepcionRegistra500YLimpiaElMdc() {
        FilterChain failing = (req, res) -> {
            throw new ServletException("fallo");
        };

        assertThatThrownBy(() -> filter.doFilter(get("/api/v1/species"), response, failing))
                .isInstanceOf(ServletException.class);

        assertThat(logs.events()).singleElement()
                .satisfies(event -> assertThat(event.message()).startsWith("GET /api/v1/species -> 500 "));
        assertThat(MDC.get(RequestIds.MDC_KEY)).isNull();
    }

    @Test
    void actuatorLlevaRequestIdPeroNoLineaDeAcceso() throws Exception {
        filter.doFilter(get("/actuator/health"), response, okChain);

        assertThat(response.getHeader(RequestIds.HEADER)).isNotBlank();
        assertThat(logs.events()).isEmpty();
    }

    @Test
    void unaRutaQueSoloEmpiezaPorActuatorSiSeRegistra() throws Exception {
        filter.doFilter(get("/actuatorx"), response, okChain);

        assertThat(logs.events()).hasSize(1);
    }

    @Test
    void conContextPathTambienExcluyeActuator() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/pet/actuator/health");
        request.setContextPath("/pet");
        request.setServletPath("/actuator/health");

        filter.doFilter(request, response, okChain);

        assertThat(logs.events()).isEmpty();
    }

    @Test
    void unaRutaQueSaleDeActuatorConPuntosSiSeRegistra() throws Exception {
        // Tomcat normaliza la ruta: atiende /api/v1/species aunque la URI empiece por /actuator
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/../api/v1/species");
        request.setServletPath("/api/v1/species");

        filter.doFilter(request, response, okChain);

        assertThat(logs.events()).singleElement()
                .satisfies(event -> assertThat(event.message()).startsWith("GET /actuator/../api/v1/species -> 200 "));
    }
}
