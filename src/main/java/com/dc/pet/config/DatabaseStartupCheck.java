package com.dc.pet.config;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.SchemaValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Comprueba al terminar de arrancar que la base de datos responde y que las
 * entidades encajan con su esquema.
 * <p>
 * La aplicación arranca sin conectar con MySQL (Hibernate no lee los metadatos
 * JDBC y {@code ddl-auto} es {@code none}), así que esta es la única
 * comprobación de arranque. Si la base de datos no está disponible o el esquema
 * no encaja se registra un error, pero la aplicación sigue en marcha: las
 * peticiones que usan la base de datos responden 503 hasta que vuelva y la
 * conexión se reintenta en cada una.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DatabaseStartupCheck {

    private final DataSource dataSource;
    private final EntityManagerFactory entityManagerFactory;

    @EventListener(ApplicationReadyEvent.class)
    public void checkDatabase() {
        if (connect()) {
            validateSchema();
        }
    }

    private boolean connect() {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            log.info("Conectado con {} {} en {}",
                    metaData.getDatabaseProductName(), metaData.getDatabaseProductVersion(), metaData.getURL());
            return true;
        } catch (SQLException | RuntimeException ex) {
            // Hikari lanza una RuntimeException si no puede crear el pool la primera vez
            log.error("No se puede conectar con la base de datos ({}). La aplicación sigue en marcha, "
                    + "pero las peticiones que la usan responderán 503 hasta que esté disponible",
                    firstLine(ex));
            return false;
        }
    }

    private void validateSchema() {
        try {
            entityManagerFactory.getSchemaManager().validate();
            log.info("El esquema de la base de datos encaja con las entidades");
        } catch (SchemaValidationException ex) {
            String failures = Arrays.stream(ex.getFailures())
                    .map(Exception::getMessage)
                    .collect(Collectors.joining("; "));
            log.error("El esquema de la base de datos no encaja con las entidades ({} {}). "
                    + "La aplicación sigue en marcha, pero las operaciones afectadas fallarán",
                    ex.getMessage(), failures);
        } catch (RuntimeException ex) {
            log.error("Error al validar el esquema de la base de datos ({}). La aplicación sigue en marcha",
                    firstLine(ex), ex);
        }
    }

    /** El driver de MySQL explica el fallo en varias líneas: en el log basta la primera. */
    private static String firstLine(Exception ex) {
        String message = ex.getMessage();
        return message == null ? ex.getClass().getSimpleName() : message.lines().findFirst().orElse("");
    }
}
