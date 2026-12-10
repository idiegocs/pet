package com.dc.pet;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Contenedores desechables para los tests de integración: MySQL 8.4,
 * inicializado con los mismos scripts que el contenedor de desarrollo
 * (db/init), y RabbitMQ. Spring Boot configura el DataSource y la conexión
 * a RabbitMQ a partir de ellos gracias a @ServiceConnection.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    private static final String INIT_DIR = "/docker-entrypoint-initdb.d/";

    @Bean
    @ServiceConnection
    MySQLContainer mysqlContainer() {
        // Misma zona horaria que pet-mysql (compose.yaml), distinta de UTC, para
        // que los tests detecten errores de conversión de fechas.
        return new MySQLContainer("mysql:8.4")
                .withDatabaseName("pet")
                .withEnv("TZ", "Europe/Madrid")
                .withCopyFileToContainer(MountableFile.forHostPath("db/init/01-schema.sql"), INIT_DIR + "01-schema.sql")
                .withCopyFileToContainer(MountableFile.forHostPath("db/init/02-data.sql"), INIT_DIR + "02-data.sql");
    }

    /** RabbitMQ desechable, misma imagen que el contenedor de desarrollo. */
    @Bean
    @ServiceConnection
    RabbitMQContainer rabbitMqContainer() {
        return new RabbitMQContainer("rabbitmq:4-management");
    }
}
