package com.dc.pet.messaging.rabbit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.AmqpIOException;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.io.IOException;
import java.net.ConnectException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

/** Comprobación de arranque con la conexión mockeada: no necesita un broker. */
@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class RabbitConnectionCheckTest {

    @Mock
    private ConnectionFactory connectionFactory;

    @Mock
    private Connection connection;

    private RabbitConnectionCheck check;

    @BeforeEach
    void setUp() {
        given(connectionFactory.getHost()).willReturn("localhost");
        given(connectionFactory.getPort()).willReturn(5672);
        check = new RabbitConnectionCheck(connectionFactory);
    }

    @Test
    void conBrokerDisponibleRegistraLaConexionYLaCierra(CapturedOutput output) {
        given(connectionFactory.createConnection()).willReturn(connection);

        check.checkConnection();

        verify(connection).close();
        assertThat(output).contains("INFO").contains("Conectado con RabbitMQ en localhost:5672");
    }

    @Test
    void sinBrokerRegistraUnErrorYNoLanzaExcepcion(CapturedOutput output) {
        given(connectionFactory.createConnection())
                .willThrow(new AmqpConnectException(new ConnectException("Connection refused")));

        assertThatNoException().isThrownBy(check::checkConnection);

        assertThat(output)
                .contains("ERROR")
                .contains("No se puede conectar con RabbitMQ en localhost:5672")
                .contains("Connection refused")
                .contains("La aplicación sigue en marcha");
    }

    @Test
    void otroErrorAlConectarODeclararRegistraUnErrorDistintoYNoLanzaExcepcion(CapturedOutput output) {
        given(connectionFactory.createConnection())
                .willThrow(new AmqpIOException(new IOException("PRECONDITION_FAILED - inequivalent arg 'durable'")));

        assertThatNoException().isThrownBy(check::checkConnection);

        assertThat(output)
                .contains("ERROR")
                .contains("al conectar o declarar el exchange y la cola")
                .contains("PRECONDITION_FAILED")
                .doesNotContain("No se puede conectar");
    }

    @Test
    void unErrorInesperadoTampocoImpideArrancar(CapturedOutput output) {
        given(connectionFactory.createConnection()).willThrow(new IllegalStateException("inesperado"));

        assertThatNoException().isThrownBy(check::checkConnection);

        assertThat(output).contains("ERROR").contains("inesperado");
    }
}
