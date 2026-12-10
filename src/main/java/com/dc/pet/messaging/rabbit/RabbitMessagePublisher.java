package com.dc.pet.messaging.rabbit;

import com.dc.pet.messaging.MessagePublishException;
import com.dc.pet.messaging.MessagePublisher;
import com.dc.pet.messaging.MessagingProperties;
import com.dc.pet.messaging.OutboundMessage;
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
 */
@Component
public class RabbitMessagePublisher implements MessagePublisher {

    private final RabbitTemplate rabbitTemplate;
    private final JsonMapper jsonMapper;
    private final MessagingProperties properties;

    public RabbitMessagePublisher(RabbitTemplate rabbitTemplate, JsonMapper jsonMapper,
                                  MessagingProperties properties) {
        this.rabbitTemplate = rabbitTemplate;
        this.jsonMapper = jsonMapper;
        this.properties = properties;
    }

    @Override
    public void publish(OutboundMessage message) {
        CorrelationData correlation = new CorrelationData(message.id());
        try {
            rabbitTemplate.send(properties.exchange(), properties.routingKey(), toAmqpMessage(message), correlation);
            CorrelationData.Confirm confirm = correlation.getFuture()
                    .get(properties.confirmTimeout().toMillis(), TimeUnit.MILLISECONDS);
            checkConfirmed(message.id(), confirm, correlation.getReturned());
        } catch (AmqpException ex) {
            throw new MessagePublishException("No se ha podido enviar el mensaje " + message.id() + " a RabbitMQ", ex);
        } catch (TimeoutException ex) {
            throw new MessagePublishException("RabbitMQ no ha confirmado el mensaje " + message.id()
                    + " en " + properties.confirmTimeout(), ex);
        } catch (ExecutionException ex) {
            throw new MessagePublishException("Error esperando la confirmación del mensaje " + message.id(), ex.getCause());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new MessagePublishException("Interrumpido esperando la confirmación del mensaje " + message.id(), ex);
        }
    }

    /** Un mensaje no enrutable también recibe ack: el return se comprueba aparte. */
    private static void checkConfirmed(String id, CorrelationData.Confirm confirm, ReturnedMessage returned) {
        if (!confirm.ack()) {
            throw new MessagePublishException("RabbitMQ ha rechazado el mensaje " + id + ": " + confirm.reason());
        }
        if (returned != null) {
            throw new MessagePublishException("RabbitMQ no ha podido enrutar el mensaje " + id + " a ninguna cola: "
                    + returned.getReplyText() + " (exchange " + returned.getExchange()
                    + ", routing key " + returned.getRoutingKey() + ")");
        }
    }

    private Message toAmqpMessage(OutboundMessage message) {
        byte[] body = jsonMapper.writeValueAsString(message).getBytes(StandardCharsets.UTF_8);
        return MessageBuilder.withBody(body)
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding(StandardCharsets.UTF_8.name())
                .setMessageId(message.id())
                .setTimestamp(new Date())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
    }
}
