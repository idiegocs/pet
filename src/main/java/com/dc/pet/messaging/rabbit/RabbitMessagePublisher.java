package com.dc.pet.messaging.rabbit;

import com.dc.pet.logging.RequestIds;
import com.dc.pet.messaging.MessagePublishException;
import com.dc.pet.messaging.MessagePublisher;
import com.dc.pet.messaging.MessagingProperties;
import com.dc.pet.messaging.OutboundMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Publica en RabbitMQ con confirmación del broker (publisher confirms) y
 * detección de mensajes no enrutables (returns con {@code mandatory}).
 * <p>
 * El cuerpo se serializa aquí, sin {@code MessageConverter}, para controlar
 * exactamente los bytes y las propiedades del mensaje.
 * <p>
 * Cada publicación deja en el log su inicio y su confirmación (INFO) o la causa
 * del fallo (WARN, sin traza: la escribe quien traduce la excepción, p. ej. el
 * 503 de la API). Nunca se escribe el contenido del mensaje.
 * <p>
 * Si se publica durante una petición HTTP, el mensaje lleva su requestId en la
 * cabecera {@value #REQUEST_ID_HEADER}, para que el consumidor continúe la traza.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RabbitMessagePublisher implements MessagePublisher {

    /** Cabecera AMQP con el requestId de la petición que originó el mensaje. */
    public static final String REQUEST_ID_HEADER = "x-request-id";

    private final RabbitTemplate rabbitTemplate;
    private final JsonMapper jsonMapper;
    private final MessagingProperties properties;

    @Override
    public void publish(OutboundMessage message) {
        String id = message.id();
        log.info("Publicando mensaje {} en exchange {} con routing key {}",
                id, properties.exchange(), properties.routingKey());
        long start = System.nanoTime();
        CorrelationData correlation = new CorrelationData(id);
        try {
            rabbitTemplate.send(properties.exchange(), properties.routingKey(), toAmqpMessage(message), correlation);
            CorrelationData.Confirm confirm = correlation.getFuture()
                    .get(properties.confirmTimeout().toMillis(), TimeUnit.MILLISECONDS);
            checkConfirmed(id, confirm, correlation.getReturned());
        } catch (AmqpException ex) {
            throw fail("No se ha podido enviar el mensaje " + id + " a RabbitMQ", ex);
        } catch (TimeoutException ex) {
            throw fail("RabbitMQ no ha confirmado el mensaje " + id + " en " + properties.confirmTimeout(), ex);
        } catch (ExecutionException ex) {
            throw fail("Error esperando la confirmación del mensaje " + id, ex.getCause());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw fail("Interrumpido esperando la confirmación del mensaje " + id, ex);
        }
        log.info("Mensaje {} confirmado por RabbitMQ en {} ms", id,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
    }

    /** Un mensaje no enrutable también recibe ack: el return se comprueba aparte. */
    private static void checkConfirmed(String id, CorrelationData.Confirm confirm, ReturnedMessage returned) {
        if (!confirm.ack()) {
            throw fail("RabbitMQ ha rechazado el mensaje " + id + ": " + confirm.reason(), null);
        }
        if (returned != null) {
            throw fail("RabbitMQ no ha podido enrutar el mensaje " + id + " a ninguna cola: "
                    + returned.getReplyText() + " (exchange " + returned.getExchange()
                    + ", routing key " + returned.getRoutingKey() + ")", null);
        }
    }

    /**
     * Registra el fallo y crea la excepción con el mismo texto. El WARN añade el
     * mensaje de la causa, pero no su traza, para no repetirla en el log.
     */
    private static MessagePublishException fail(String reason, Throwable cause) {
        if (cause != null && cause.getMessage() != null) {
            log.warn("{}: {}", reason, cause.getMessage());
        } else {
            log.warn(reason);
        }
        return new MessagePublishException(reason, cause);
    }

    private Message toAmqpMessage(OutboundMessage message) {
        byte[] body = jsonMapper.writeValueAsString(message).getBytes(StandardCharsets.UTF_8);
        Message amqpMessage = MessageBuilder.withBody(body)
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding(StandardCharsets.UTF_8.name())
                .setMessageId(message.id())
                .setTimestamp(new Date())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
        RequestIds.current().ifPresent(requestId ->
                amqpMessage.getMessageProperties().setHeader(REQUEST_ID_HEADER, requestId));
        return amqpMessage;
    }
}
