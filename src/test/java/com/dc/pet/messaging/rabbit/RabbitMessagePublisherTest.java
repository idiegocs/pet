package com.dc.pet.messaging.rabbit;

import com.dc.pet.logging.LogCapture;
import com.dc.pet.logging.RequestIds;
import com.dc.pet.messaging.MessagePublishException;
import com.dc.pet.messaging.MessagingProperties;
import com.dc.pet.messaging.OutboundMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.apache.logging.log4j.Level;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;
import org.slf4j.MDC;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;

/**
 * Publicación con el {@link RabbitTemplate} mockeado: no hay conexión real.
 * La confirmación del broker se simula completando a mano el future de la
 * {@link CorrelationData} que recibe {@code send}.
 */
@ExtendWith(MockitoExtension.class)
class RabbitMessagePublisherTest {

    private static final String ID = "3f1c2b4e-0000-4000-8000-000000000001";

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @RegisterExtension
    final LogCapture logs = LogCapture.of(RabbitMessagePublisher.class);

    @Mock
    private RabbitTemplate rabbitTemplate;

    private RabbitMessagePublisher publisher;
    private OutboundMessage message;

    @BeforeEach
    void setUp() {
        MessagingProperties properties = new MessagingProperties(
                "notify.exchange", "notify.messages", "notify.message", Duration.ofMillis(100));
        publisher = new RabbitMessagePublisher(rabbitTemplate, jsonMapper, properties);
        JsonNode detail = jsonMapper.readTree("{\"mascota\":{\"nombre\":\"Canela\"},\"etiquetas\":[\"perro\",\"pequeño\"]}");
        message = new OutboundMessage(ID, "Vacuna pendiente", detail);
    }

    @AfterEach
    void clearInterruptFlagAndMdc() {
        Thread.interrupted();
        MDC.clear();
    }

    @Test
    void publicaEnElExchangeConLaRoutingKeyYTerminaConElAck() {
        brokerAnswers(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(true, null)));

        publisher.publish(message);

        ArgumentCaptor<CorrelationData> correlation = ArgumentCaptor.forClass(CorrelationData.class);
        verify(rabbitTemplate).send(eq("notify.exchange"), eq("notify.message"), any(Message.class), correlation.capture());
        assertThat(correlation.getValue().getId()).isEqualTo(ID);
    }

    @Test
    void elCuerpoEsElMensajeEnJsonUtf8() {
        brokerAnswers(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(true, null)));

        publisher.publish(message);

        Message sent = sentMessage();
        JsonNode body = jsonMapper.readTree(new String(sent.getBody(), StandardCharsets.UTF_8));
        assertThat(body.get("id").asString()).isEqualTo(ID);
        assertThat(body.get("description").asString()).isEqualTo("Vacuna pendiente");
        assertThat(body.get("detail")).isEqualTo(message.detail());
        assertThat(body.get("detail").get("etiquetas").get(1).asString()).isEqualTo("pequeño");
        assertThat(body.propertyNames()).containsExactly("id", "description", "detail");
    }

    @Test
    void lasPropiedadesDelMensajeSonJsonPersistenteConMessageIdYTimestamp() {
        brokerAnswers(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(true, null)));

        publisher.publish(message);

        var props = sentMessage().getMessageProperties();
        assertThat(props.getContentType()).isEqualTo("application/json");
        assertThat(props.getContentEncoding()).isEqualTo("UTF-8");
        assertThat(props.getMessageId()).isEqualTo(ID);
        assertThat(props.getTimestamp()).isNotNull();
        assertThat(props.getDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
    }

    @Test
    void duranteUnaPeticionLlevaLaCabeceraXRequestId() {
        brokerAnswers(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(true, null)));
        MDC.put(RequestIds.MDC_KEY, "pedido-42");

        publisher.publish(message);

        Message sent = sentMessage();
        assertThat(sent.getMessageProperties().<String>getHeader(RabbitMessagePublisher.REQUEST_ID_HEADER))
                .isEqualTo("pedido-42");
        assertThat(jsonMapper.readTree(new String(sent.getBody(), StandardCharsets.UTF_8)).propertyNames())
                .containsExactly("id", "description", "detail");
    }

    @Test
    void fueraDeUnaPeticionNoLlevaLaCabeceraXRequestId() {
        brokerAnswers(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(true, null)));

        publisher.publish(message);

        assertThat(sentMessage().getMessageProperties().getHeaders())
                .doesNotContainKey(RabbitMessagePublisher.REQUEST_ID_HEADER);
    }

    @Test
    void unNackLanzaMessagePublishException() {
        brokerAnswers(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(false, "cola llena")));

        assertThatThrownBy(() -> publisher.publish(message))
                .isInstanceOf(MessagePublishException.class)
                .hasMessageContaining("rechazado")
                .hasMessageContaining("cola llena");
        assertSingleWarn("rechazado", "cola llena");
    }

    @Test
    void unMensajeNoEnrutableLanzaMessagePublishExceptionAunqueHayaAck() {
        brokerAnswers(correlation -> {
            correlation.setReturned(new ReturnedMessage(new Message(new byte[0]), 312, "NO_ROUTE",
                    "notify.exchange", "notify.message"));
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
        });

        assertThatThrownBy(() -> publisher.publish(message))
                .isInstanceOf(MessagePublishException.class)
                .hasMessageContaining("enrutar")
                .hasMessageContaining("NO_ROUTE");
        assertSingleWarn("enrutar", "NO_ROUTE", "exchange notify.exchange", "routing key notify.message");
    }

    @Test
    void sinConfirmacionATiempoLanzaMessagePublishException() {
        brokerAnswers(correlation -> { /* el broker nunca confirma */ });

        assertThatThrownBy(() -> publisher.publish(message))
                .isInstanceOf(MessagePublishException.class)
                .hasMessageContaining("no ha confirmado")
                .hasCauseInstanceOf(TimeoutException.class);
        assertSingleWarn("no ha confirmado", "PT0.1S");
    }

    @Test
    void unErrorDeConexionLanzaMessagePublishException() {
        willThrow(new AmqpConnectException(new ConnectException("Connection refused")))
                .given(rabbitTemplate).send(any(), any(), any(Message.class), any(CorrelationData.class));

        assertThatThrownBy(() -> publisher.publish(message))
                .isInstanceOf(MessagePublishException.class)
                .hasCauseInstanceOf(AmqpConnectException.class);
        assertSingleWarn("No se ha podido enviar", "Connection refused");
    }

    @Test
    void unFalloAlCompletarLaConfirmacionLanzaMessagePublishException() {
        brokerAnswers(correlation -> correlation.getFuture().completeExceptionally(new IllegalStateException("canal cerrado")));

        assertThatThrownBy(() -> publisher.publish(message))
                .isInstanceOf(MessagePublishException.class)
                .hasRootCauseMessage("canal cerrado");
        assertSingleWarn("confirmación", "canal cerrado");
    }

    @Test
    void siSeInterrumpeLaEsperaLanzaMessagePublishExceptionYConservaLaInterrupcion() {
        brokerAnswers(correlation -> Thread.currentThread().interrupt());

        assertThatThrownBy(() -> publisher.publish(message))
                .isInstanceOf(MessagePublishException.class)
                .hasCauseInstanceOf(InterruptedException.class);
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
        assertSingleWarn("Interrumpido");
    }

    @Test
    void registraElInicioYLaConfirmacionConElTiempoDeEspera() {
        brokerAnswers(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(true, null)));

        publisher.publish(message);

        assertThat(logs.events()).extracting(LogCapture.Event::level).containsExactly(Level.INFO, Level.INFO);
        assertThat(logs.events().get(0).message())
                .isEqualTo("Publicando mensaje " + ID + " en exchange notify.exchange con routing key notify.message");
        assertThat(logs.events().get(1).message())
                .matches("Mensaje " + ID + " confirmado por RabbitMQ en \\d+ ms");
    }

    @Test
    void elLogNoContieneElContenidoDelMensaje() {
        brokerAnswers(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(false, "cola llena")));

        assertThatThrownBy(() -> publisher.publish(message)).isInstanceOf(MessagePublishException.class);

        assertThat(logs.events()).isNotEmpty().allSatisfy(event -> assertThat(event.message())
                .doesNotContain("Vacuna pendiente", "Canela", "etiquetas"));
    }

    /** Un único WARN con el id del mensaje y los textos dados, sin traza de excepción (la escribe quien la trate). */
    private void assertSingleWarn(String... texts) {
        assertThat(logs.events(Level.WARN)).singleElement().satisfies(event -> {
            assertThat(event.message()).contains(ID).contains(texts);
            assertThat(event.thrown()).isNull();
        });
    }

    /** Simula lo que haría el broker con la CorrelationData del envío. */
    private void brokerAnswers(Consumer<CorrelationData> broker) {
        Answer<Void> answer = invocation -> {
            broker.accept(invocation.getArgument(3));
            return null;
        };
        willAnswer(answer).given(rabbitTemplate)
                .send(any(String.class), any(String.class), any(Message.class), any(CorrelationData.class));
    }

    private Message sentMessage() {
        ArgumentCaptor<Message> sent = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(any(String.class), any(String.class), sent.capture(), any(CorrelationData.class));
        return sent.getValue();
    }
}
