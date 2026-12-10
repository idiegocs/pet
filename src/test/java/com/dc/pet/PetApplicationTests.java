package com.dc.pet;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PetApplicationTests {

	@Autowired
	private ConnectionFactory rabbitConnectionFactory;

	@Autowired
	private RabbitMQContainer rabbitMqContainer;

	@Test
	void contextLoads() {
	}

	/** Un broker que no responde no bloquea más de 5 s (el cliente espera 60 s por defecto). */
	@Test
	void elTiempoMaximoDeConexionConRabbitMqEsDe5Segundos() {
		assertThat(((CachingConnectionFactory) rabbitConnectionFactory).getRabbitConnectionFactory()
				.getConnectionTimeout()).isEqualTo(5_000);
	}

	/**
	 * La conexión apunta al RabbitMQ de Testcontainers, no al de desarrollo en
	 * localhost:5672: si no, los tests vaciarían su cola y tocarían su binding.
	 */
	@Test
	void conectaConElRabbitMqDeLosTests() {
		assertThat(rabbitConnectionFactory.getPort()).isEqualTo(rabbitMqContainer.getAmqpPort());
		try (Connection connection = rabbitConnectionFactory.createConnection()) {
			assertThat(connection.isOpen()).isTrue();
		}
	}

}
