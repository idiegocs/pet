package com.dc.pet.api;

import com.dc.pet.TestcontainersConfiguration;
import com.dc.pet.logging.RequestIds;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * requestId de extremo a extremo: cabecera de respuesta y línea de acceso
 * con la configuración de log real.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class RequestIdApiTest {

    @Autowired
    MockMvc mvc;

    @Test
    void sinCabeceraDevuelveUnUuid() throws Exception {
        String requestId = mvc.perform(get("/api/v1/species"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader(RequestIds.HEADER);

        assertThat(UUID.fromString(requestId)).isNotNull();
    }

    @Test
    void devuelveElRequestIdDelCliente() throws Exception {
        mvc.perform(get("/api/v1/species").header(RequestIds.HEADER, "pedido-42"))
                .andExpect(status().isOk())
                .andExpect(header().string(RequestIds.HEADER, "pedido-42"));
    }

    @Test
    void unErrorTambienLlevaLaCabecera() throws Exception {
        mvc.perform(get("/api/v1/pets/999999").header(RequestIds.HEADER, "pedido-404"))
                .andExpect(status().isNotFound())
                .andExpect(header().string(RequestIds.HEADER, "pedido-404"));
    }

    @Test
    void escribeLaLineaDeAccesoConElRequestId(CapturedOutput output) throws Exception {
        String requestId = "acceso-" + UUID.randomUUID();

        mvc.perform(get("/api/v1/species").queryParam("page", "0").header(RequestIds.HEADER, requestId))
                .andExpect(status().isOk());

        assertThat(output.getOut()).containsPattern("\\[" + requestId
                + "] c\\.d\\.p\\.l\\.RequestIdFilter:\\d+ - GET /api/v1/species -> 200 \\(\\d+ ms\\)");
    }
}
