package com.dc.pet.messaging;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Destino y garantías de la publicación de mensajes ({@code pet.messaging.*}).
 * Los valores por defecto están en application.yaml.
 *
 * @param exchange       exchange en el que se publica
 * @param queue          cola enlazada al exchange
 * @param routingKey     routing key con la que se publica y se enlaza la cola
 * @param confirmTimeout tiempo máximo de espera de la confirmación del broker;
 *                       mayor que cero, o todos los envíos responderían 503
 */
@Validated
@ConfigurationProperties("pet.messaging")
public record MessagingProperties(
        @NotBlank String exchange,
        @NotBlank String queue,
        @NotBlank String routingKey,
        @NotNull @DurationMin(millis = 1) Duration confirmTimeout
) {
}
