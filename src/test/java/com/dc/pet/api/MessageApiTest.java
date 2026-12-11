package com.dc.pet.api;

import com.dc.pet.TestcontainersConfiguration;
import com.dc.pet.logging.RequestIds;
import com.dc.pet.messaging.MessagingProperties;
import com.dc.pet.messaging.rabbit.RabbitMessagePublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Extremo a extremo: HTTP → controller → servicio → RabbitMQ (Testcontainers).
 * Cada test lee de la cola lo que ha llegado. Los mensajes no se deshacen
 * como las transacciones, así que la cola se vacía antes de cada test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class MessageApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    RabbitTemplate rabbitTemplate;

    @Autowired
    RabbitAdmin rabbitAdmin;

    @Autowired
    Binding messagingBinding;

    @Autowired
    MessagingProperties messaging;

    @Autowired
    JsonMapper jsonMapper;

    @BeforeEach
    void emptyQueue() {
        rabbitAdmin.purgeQueue(messaging.queue(), false);
    }

    private ResultActions postMessage(String json) throws Exception {
        return mvc.perform(post("/api/v1/messages")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.getBytes(StandardCharsets.UTF_8)));
    }

    /** Envía un mensaje válido y devuelve el id de la respuesta 202. */
    private String sendAccepted(String json) throws Exception {
        String response = postMessage(json)
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return jsonMapper.readTree(response).get("id").asString();
    }

    /** El broker ya ha confirmado el mensaje antes del 202: tiene que estar en la cola. */
    private Message receive() {
        Message message = rabbitTemplate.receive(messaging.queue(), 5_000);
        assertThat(message).as("mensaje en la cola %s", messaging.queue()).isNotNull();
        return message;
    }

    private JsonNode body(Message message) {
        return jsonMapper.readTree(new String(message.getBody(), StandardCharsets.UTF_8));
    }

    @Test
    void elMensajeLlegaALaColaConElIdDevuelto() throws Exception {
        String id = sendAccepted("{\"description\": \"hola\", \"detail\": {\"prioridad\": 1}}");

        JsonNode body = body(receive());
        assertThat(body.get("id").asString()).isEqualTo(id);
        assertThat(body.get("description").asString()).isEqualTo("hola");
        assertThat(body.get("detail")).isEqualTo(jsonMapper.readTree("{\"prioridad\": 1}"));
        assertThat(body.propertyNames()).containsExactly("id", "description", "detail");
    }

    @Test
    void conservaElDetalleAnidadoYLosAcentos() throws Exception {
        String detail = "{\"mascota\": {\"nombre\": \"Canela\"}, \"etiquetas\": [\"perro\", \"pequeño\"]}";

        sendAccepted("{\"description\": \"  Revisión anual  \", \"detail\": " + detail + "}");

        JsonNode body = body(receive());
        assertThat(body.get("description").asString()).isEqualTo("Revisión anual");
        assertThat(body.get("detail")).isEqualTo(jsonMapper.readTree(detail));
        assertThat(body.get("detail").get("etiquetas").get(1).asString()).isEqualTo("pequeño");
    }

    @Test
    void elIdLoGeneraLaAplicacionAunqueElClienteEnvieUno() throws Exception {
        String id = sendAccepted("{\"id\": \"mio\", \"description\": \"hola\", \"detail\": {\"a\": 1}}");

        assertThat(id).isNotEqualTo("mio");
        assertThat(body(receive()).get("id").asString()).isEqualTo(id);
    }

    @Test
    void dosEnviosSonDosMensajesConIdsDistintos() throws Exception {
        String json = "{\"description\": \"hola\", \"detail\": {\"a\": 1}}";

        String first = sendAccepted(json);
        String second = sendAccepted(json);

        assertThat(first).isNotEqualTo(second);
        assertThat(body(receive()).get("id").asString()).isEqualTo(first);
        assertThat(body(receive()).get("id").asString()).isEqualTo(second);
    }

    @Test
    void lasPropiedadesAmqpSonJsonPersistenteConMessageIdYTimestamp() throws Exception {
        Instant before = Instant.now().minusSeconds(1);

        String id = sendAccepted("{\"description\": \"hola\", \"detail\": {\"a\": 1}}");

        MessageProperties props = receive().getMessageProperties();
        assertThat(props.getContentType()).isEqualTo("application/json");
        assertThat(props.getContentEncoding()).isEqualTo("UTF-8");
        assertThat(props.getMessageId()).isEqualTo(id);
        assertThat(props.getReceivedDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
        // AMQP guarda el timestamp en segundos
        assertThat(props.getTimestamp().toInstant())
                .isBetween(before, Instant.now().plus(Duration.ofSeconds(1)));
    }

    @Test
    void elMensajeLlevaElRequestIdDeLaPeticionSinCambiarElCuerpo() throws Exception {
        mvc.perform(post("/api/v1/messages")
                        .header(RequestIds.HEADER, "pedido-42")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\": \"hola\", \"detail\": {\"a\": 1}}".getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isAccepted());

        Message message = receive();
        assertThat(message.getMessageProperties().<String>getHeader(RabbitMessagePublisher.REQUEST_ID_HEADER))
                .isEqualTo("pedido-42");
        assertThat(body(message).propertyNames()).containsExactly("id", "description", "detail");
    }

    @Test
    void unCuerpoInvalidoNoPublicaNada() throws Exception {
        postMessage("{\"description\": \"   \", \"detail\": []}")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.length()").value(2));

        assertThat(rabbitTemplate.receive(messaging.queue())).isNull();
    }

    @Test
    void sinBindingElMensajeNoEsEnrutableYResponde503() throws Exception {
        sinBindingResponde503();
        assertThat(rabbitTemplate.receive(messaging.queue())).isNull();
    }

    @Test
    void elFalloDejaLaTrazaDeLaExcepcionUnaSolaVez(CapturedOutput output) throws Exception {
        sinBindingResponde503();

        Matcher stackTraces = Pattern.compile("(?m)^com\\.dc\\.pet\\.messaging\\.MessagePublishException: ")
                .matcher(output.getOut());
        assertThat(stackTraces.results().count()).isEqualTo(1);
        // La causa sale en el WARN del publicador (sin los colores de %highlight)
        assertThat(output.getOut().replaceAll("\u001B\\[[;\\d]*m", ""))
                .containsPattern("WARN .*c\\.d\\.p\\.m\\.r\\.RabbitMessagePublisher:\\d+ - RabbitMQ no ha podido enrutar el mensaje");
    }

    @Test
    void elEnvioQuedaEnElLogConElRequestIdDeLaPeticion(CapturedOutput output) throws Exception {
        String requestId = "envio-" + UUID.randomUUID();

        String response = mvc.perform(post("/api/v1/messages")
                        .header(RequestIds.HEADER, requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\": \"Vacuna pendiente\", \"detail\": {\"mascota\": \"Toby\"}}"
                                .getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = jsonMapper.readTree(response).get("id").asString();

        String tag = "\\[" + Pattern.quote(requestId) + "] ";
        assertThat(output.getOut())
                .containsPattern(tag + "c\\.d\\.p\\.m\\.r\\.RabbitMessagePublisher:\\d+ - Publicando mensaje " + id
                        + " en exchange " + messaging.exchange() + " con routing key " + messaging.routingKey())
                .containsPattern(tag + "c\\.d\\.p\\.m\\.r\\.RabbitMessagePublisher:\\d+ - Mensaje " + id
                        + " confirmado por RabbitMQ en \\d+ ms")
                .containsPattern(tag + "c\\.d\\.p\\.l\\.RequestIdFilter:\\d+ - POST /api/v1/messages -> 202 ")
                .doesNotContain("Vacuna pendiente", "Toby");
        receive();
    }

    /** Quita el binding para que el mensaje no sea enrutable, comprueba el 503 y lo restaura. */
    private void sinBindingResponde503() throws Exception {
        rabbitAdmin.removeBinding(messagingBinding);
        try {
            postMessage("{\"description\": \"hola\", \"detail\": {\"a\": 1}}")
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.detail").value("No se ha podido enviar el mensaje; inténtelo más tarde"))
                    .andExpect(jsonPath("$.id").doesNotExist());
        } finally {
            rabbitAdmin.declareBinding(messagingBinding);
        }
    }
}
