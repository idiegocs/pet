package com.dc.pet.controller;

import com.dc.pet.dto.MessageAcceptedResponse;
import com.dc.pet.dto.MessageRequest;
import com.dc.pet.messaging.MessagePublishException;
import com.dc.pet.service.MessageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test unitario de la capa HTTP: el servicio está mockeado, no hay broker.
 */
@WebMvcTest(MessageController.class)
class MessageControllerTest {

    private static final String ID = "3f1c2b4e-0000-4000-8000-000000000001";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    MessageService service;

    private ResultActions postMessage(String json) throws Exception {
        return mvc.perform(post("/api/v1/messages")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void aceptaElMensajeCon202YDevuelveSuId() throws Exception {
        when(service.send(any())).thenReturn(new MessageAcceptedResponse(ID));

        postMessage("{\"description\": \"  Vacuna pendiente  \", \"detail\": {\"mascota\": \"Toby\", \"etiquetas\": [\"pequeño\"]}}")
                .andExpect(status().isAccepted())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(ID));

        ArgumentCaptor<MessageRequest> request = ArgumentCaptor.forClass(MessageRequest.class);
        verify(service).send(request.capture());
        assertThat(request.getValue().description()).isEqualTo("Vacuna pendiente");
        assertThat(request.getValue().detail().get("mascota").asString()).isEqualTo("Toby");
        assertThat(request.getValue().detail().get("etiquetas").get(0).asString()).isEqualTo("pequeño");
    }

    /** Que el id lo genera la aplicación lo comprueba MessageApiTest; aquí, que no es un error. */
    @Test
    void unIdEnviadoPorElClienteNoDa400() throws Exception {
        when(service.send(any())).thenReturn(new MessageAcceptedResponse(ID));

        postMessage("{\"id\": \"mio\", \"description\": \"hola\", \"detail\": {\"a\": 1}}")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value(ID));
    }

    @Test
    void descripcionEnBlancoDa400ConElCampo() throws Exception {
        postMessage("{\"description\": \"   \", \"detail\": {\"a\": 1}}")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value("description"));

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"[\"a\", \"b\"]", "\"hola\"", "{}", "null"})
    void detalleQueNoEsUnObjetoDa400ConElCampo(String detail) throws Exception {
        postMessage("{\"description\": \"hola\", \"detail\": " + detail + "}")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value("detail"))
                .andExpect(jsonPath("$.errors[0].message").value("debe ser un objeto JSON con al menos una propiedad"));

        verifyNoInteractions(service);
    }

    @Test
    void cuerpoVacioDa400ConLosDosCampos() throws Exception {
        postMessage("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("description", "detail")));

        verifyNoInteractions(service);
    }

    @Test
    void jsonMalFormadoDa400ProblemDetails() throws Exception {
        postMessage("{\"description\": ")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(service);
    }

    @Test
    void siElBrokerFallaDa503SinDetallesInternos() throws Exception {
        when(service.send(any())).thenThrow(new MessagePublishException(
                "RabbitMQ no ha podido enrutar el mensaje: NO_ROUTE (exchange notify.exchange)"));

        postMessage("{\"description\": \"hola\", \"detail\": {\"a\": 1}}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.detail").value("No se ha podido enviar el mensaje; inténtelo más tarde"))
                .andExpect(content().string(not(containsString("NO_ROUTE"))))
                .andExpect(content().string(not(containsString("notify.exchange"))))
                .andExpect(jsonPath("$.id").doesNotExist());
    }
}
