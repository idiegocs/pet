package com.dc.pet.messaging.rabbit;

import com.dc.pet.messaging.MessagingConfig;
import com.dc.pet.messaging.MessagingProperties;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Topología declarada por {@link RabbitMessagingConfig}, con la conexión
 * mockeada: un {@link RabbitAdmin} real declara los beans sobre un
 * {@link Channel} de Mockito, sin broker.
 */
class RabbitMessagingConfigTest {

    /** Carga application.yaml para comprobar los valores por defecto. */
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(MessagingConfig.class, RabbitMessagingConfig.class);

    private ConnectionFactory connectionFactory;
    private Channel channel;

    @BeforeEach
    void setUp() throws Exception {
        connectionFactory = mock(ConnectionFactory.class);
        Connection connection = mock(Connection.class);
        channel = mock(Channel.class);
        given(connectionFactory.createConnection()).willReturn(connection);
        given(connection.createChannel(anyBoolean())).willReturn(channel);
        given(channel.isOpen()).willReturn(true);
        // RabbitAdmin compara el nombre devuelto con el declarado
        given(channel.queueDeclare(anyString(), anyBoolean(), anyBoolean(), anyBoolean(), anyMap()))
                .willAnswer(inv -> new AMQP.Queue.DeclareOk.Builder().queue(inv.getArgument(0)).build());
    }

    @Test
    void usaLosValoresPorDefectoDeApplicationYaml() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(MessagingProperties.class)).isEqualTo(new MessagingProperties(
                    "notify.exchange", "notify.messages", "notify.message", Duration.ofSeconds(5)));
        });
    }

    @Test
    void declaraExchangeDirectColaDurableYBindingConLosNombresPorDefecto() {
        contextRunner.run(context -> {
            declareWithRabbitAdmin(context);

            verify(channel).exchangeDeclare(eq("notify.exchange"), eq("direct"),
                    eq(true), eq(false), eq(false), anyMap());
            verify(channel).queueDeclare(eq("notify.messages"),
                    eq(true), eq(false), eq(false), anyMap());
            verify(channel).queueBind(eq("notify.messages"), eq("notify.exchange"),
                    eq("notify.message"), anyMap());
        });
    }

    @Test
    void declaraLosNombresConfigurados() {
        contextRunner
                .withPropertyValues(
                        "pet.messaging.exchange=otro.exchange",
                        "pet.messaging.queue=otra.cola",
                        "pet.messaging.routing-key=otra.clave")
                .run(context -> {
                    declareWithRabbitAdmin(context);

                    verify(channel).exchangeDeclare(eq("otro.exchange"), eq("direct"),
                            eq(true), eq(false), eq(false), anyMap());
                    verify(channel).queueDeclare(eq("otra.cola"),
                            eq(true), eq(false), eq(false), anyMap());
                    verify(channel).queueBind(eq("otra.cola"), eq("otro.exchange"),
                            eq("otra.clave"), anyMap());
                });
    }

    @Test
    void rechazaUnaConfiguracionSinNombres() {
        contextRunner
                .withPropertyValues("pet.messaging.exchange=")
                .run(context -> assertThat(context).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0s", "-1s"})
    void rechazaUnTiempoDeConfirmacionQueNoSeaPositivo(String timeout) {
        contextRunner
                .withPropertyValues("pet.messaging.confirm-timeout=" + timeout)
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("confirmTimeout"));
    }

    /** Lo mismo que hace el RabbitAdmin autoconfigurado al abrir la primera conexión. */
    private void declareWithRabbitAdmin(ApplicationContext context) {
        RabbitAdmin admin = new RabbitAdmin(connectionFactory);
        admin.setApplicationContext(context);
        admin.afterPropertiesSet();
        admin.initialize();
    }
}
