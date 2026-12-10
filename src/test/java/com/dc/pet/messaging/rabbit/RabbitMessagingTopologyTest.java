package com.dc.pet.messaging.rabbit;

import com.dc.pet.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.assertj.core.api.Assertions.assertThatNoException;

/**
 * Topología de mensajería contra un RabbitMQ real (Testcontainers), con los
 * nombres por defecto de application.yaml.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RabbitMessagingTopologyTest {

    private static final String EXCHANGE = "notify.exchange";
    private static final String QUEUE = "notify.messages";
    private static final String ROUTING_KEY = "notify.message";

    @Autowired
    private RabbitAdmin rabbitAdmin;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @BeforeEach
    void emptyQueue() {
        rabbitAdmin.purgeQueue(QUEUE, false);
    }

    @Test
    void elBrokerTieneElExchangeDirectYLaColaDurable() {
        // Primero, que existen: la declaración pasiva falla si no, y no crea nada
        assertThat(rabbitAdmin.getQueueInfo(QUEUE)).isNotNull();
        assertThatNoException().isThrownBy(() -> rabbitTemplate.execute(channel ->
                channel.exchangeDeclarePassive(EXCHANGE)));

        // Después, su definición: redeclarar con otra distinta falla con 406
        // PRECONDITION_FAILED, así que si esto no falla, el exchange es direct
        // y durable, y la cola durable.
        assertThatNoException().isThrownBy(() -> rabbitTemplate.execute(channel -> {
            channel.exchangeDeclare(EXCHANGE, "direct", true);
            return channel.queueDeclare(QUEUE, true, false, false, null);
        }));
    }

    @Test
    void elBindingLlevaLosMensajesDelExchangeALaCola() {
        rabbitTemplate.send(EXCHANGE, ROUTING_KEY, textMessage("hola"));

        Message received = rabbitTemplate.receive(QUEUE, 5_000);
        assertThat(received).isNotNull();
        assertThat(new String(received.getBody(), StandardCharsets.UTF_8)).isEqualTo("hola");
    }

    @Test
    void volverADeclararNoFallaNiVaciaLaCola() {
        rabbitTemplate.send(EXCHANGE, ROUTING_KEY, textMessage("se queda"));
        awaitMessageCount(1);

        assertThatNoException().isThrownBy(rabbitAdmin::initialize);

        assertThat(rabbitAdmin.getQueueInfo(QUEUE).getMessageCount()).isEqualTo(1);
    }

    private static Message textMessage(String text) {
        return new Message(text.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }

    /** El recuento de la cola se actualiza de forma asíncrona tras publicar. */
    private void awaitMessageCount(int expected) {
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(rabbitAdmin.getQueueInfo(QUEUE).getMessageCount()).isEqualTo(expected));
    }
}
