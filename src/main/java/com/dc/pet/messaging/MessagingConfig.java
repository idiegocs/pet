package com.dc.pet.messaging;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registra {@link MessagingProperties}. Está aquí y no en el adaptador de
 * RabbitMQ porque la configuración ({@code pet.messaging.*}) es del puerto:
 * cambiar de broker no debe hacerla desaparecer.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MessagingProperties.class)
public class MessagingConfig {
}
