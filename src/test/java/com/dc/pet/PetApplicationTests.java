package com.dc.pet;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PetApplicationTests {

	@Autowired
	private ConnectionFactory rabbitConnectionFactory;

	@Test
	void contextLoads() {
	}

	/** La conexión apunta al RabbitMQ de Testcontainers, no al de localhost:5672. */
	@Test
	void conectaConElRabbitMqDeLosTests() {
		try (Connection connection = rabbitConnectionFactory.createConnection()) {
			assertThat(connection.isOpen()).isTrue();
		}
	}

}
