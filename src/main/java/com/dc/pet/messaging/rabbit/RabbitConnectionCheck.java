package com.dc.pet.messaging.rabbit;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Comprueba al terminar de arrancar que RabbitMQ responde.
 * <p>
 * Spring AMQP conecta de forma perezosa, así que sin esta comprobación un
 * broker caído no se notaría hasta el primer envío. Si no hay conexión se
 * registra un error, pero la aplicación sigue en marcha: el resto de la API
 * no depende de RabbitMQ y la conexión se reintenta en cada envío.
 */
@Slf4j
@Component
public class RabbitConnectionCheck {

    private final ConnectionFactory connectionFactory;

    public RabbitConnectionCheck(ConnectionFactory connectionFactory) {
        this.connectionFactory = connectionFactory;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void checkConnection() {
        String broker = connectionFactory.getHost() + ":" + connectionFactory.getPort();
        try (Connection connection = connectionFactory.createConnection()) {
            log.info("Conectado con RabbitMQ en {}", broker);
        } catch (AmqpConnectException ex) {
            log.error("No se puede conectar con RabbitMQ en {}: {}. La aplicación sigue en marcha, "
                    + "pero el envío de mensajes fallará hasta que el broker esté disponible",
                    broker, ex.getMessage());
        } catch (RuntimeException ex) {
            // Al conectar, RabbitAdmin declara la topología: aquí llega, por ejemplo, una cola que
            // ya existe con otra definición (406). Nada de esto debe impedir el arranque.
            log.error("Error con RabbitMQ en {} al conectar o declarar el exchange y la cola: {}. "
                    + "La aplicación sigue en marcha, pero el envío de mensajes puede fallar",
                    broker, ex.getMessage(), ex);
        }
    }
}
