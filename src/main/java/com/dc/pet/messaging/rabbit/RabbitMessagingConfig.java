package com.dc.pet.messaging.rabbit;

import com.dc.pet.messaging.MessagingProperties;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topología de mensajería: un exchange direct y una cola, ambos durables,
 * enlazados con la routing key configurada.
 * <p>
 * Solo se declaran como beans: el {@code RabbitAdmin} que autoconfigura
 * Spring Boot los crea en el broker al abrir la primera conexión (y en cada
 * reconexión), y si ya existen con la misma definición los reutiliza.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MessagingProperties.class)
public class RabbitMessagingConfig {

    @Bean
    DirectExchange messagingExchange(MessagingProperties properties) {
        return ExchangeBuilder.directExchange(properties.exchange()).durable(true).build();
    }

    @Bean
    Queue messagingQueue(MessagingProperties properties) {
        return QueueBuilder.durable(properties.queue()).build();
    }

    @Bean
    Binding messagingBinding(Queue messagingQueue, DirectExchange messagingExchange, MessagingProperties properties) {
        return BindingBuilder.bind(messagingQueue).to(messagingExchange).with(properties.routingKey());
    }
}
