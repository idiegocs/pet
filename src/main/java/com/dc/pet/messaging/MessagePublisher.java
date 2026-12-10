package com.dc.pet.messaging;

/**
 * Publica mensajes en el destino configurado ({@code pet.messaging.*}).
 * <p>
 * Es el único punto de entrada a la mensajería para el resto de la
 * aplicación: no expone tipos del broker, así que quien publica no depende
 * de RabbitMQ.
 */
public interface MessagePublisher {

    /**
     * Publica el mensaje y espera a que el broker lo confirme.
     *
     * @throws MessagePublishException si el broker no está disponible, rechaza
     *                                 el mensaje, no lo puede llevar a ninguna
     *                                 cola o no lo confirma a tiempo
     */
    void publish(OutboundMessage message);
}
