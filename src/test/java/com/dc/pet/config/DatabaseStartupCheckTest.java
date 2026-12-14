package com.dc.pet.config;

import com.dc.pet.logging.LogCapture;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.SchemaManager;
import jakarta.persistence.SchemaValidationException;
import org.apache.logging.log4j.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Comprobación de arranque con la conexión y el EntityManagerFactory mockeados: no necesita MySQL. */
@ExtendWith(MockitoExtension.class)
class DatabaseStartupCheckTest {

    @RegisterExtension
    final LogCapture logs = LogCapture.of(DatabaseStartupCheck.class);

    @Mock
    private DataSource dataSource;

    @Mock
    private EntityManagerFactory entityManagerFactory;

    @Mock
    private Connection connection;

    @Mock
    private DatabaseMetaData metaData;

    @Mock
    private SchemaManager schemaManager;

    @InjectMocks
    private DatabaseStartupCheck check;

    private void givenConnected() throws SQLException {
        given(dataSource.getConnection()).willReturn(connection);
        given(connection.getMetaData()).willReturn(metaData);
        given(metaData.getDatabaseProductName()).willReturn("MySQL");
        given(metaData.getDatabaseProductVersion()).willReturn("8.4.3");
        given(metaData.getURL()).willReturn("jdbc:mysql://localhost:3306/pet");
        given(entityManagerFactory.getSchemaManager()).willReturn(schemaManager);
    }

    @Test
    void conBaseDeDatosYEsquemaCorrectoRegistraLaConexionYLaValidacion() throws Exception {
        givenConnected();

        check.checkDatabase();

        verify(connection).close();
        verify(schemaManager).validate();
        assertThat(logs.events(Level.ERROR)).isEmpty();
        assertThat(logs.events(Level.INFO)).extracting(LogCapture.Event::message).containsExactly(
                "Conectado con MySQL 8.4.3 en jdbc:mysql://localhost:3306/pet",
                "El esquema de la base de datos encaja con las entidades");
    }

    @Test
    void sinBaseDeDatosRegistraUnErrorEnUnaLineaYNoValidaElEsquema() throws Exception {
        given(dataSource.getConnection()).willThrow(new SQLException(
                "Communications link failure\n\nThe last packet sent successfully to the server was 0 milliseconds ago."));

        assertThatNoException().isThrownBy(check::checkDatabase);

        verifyNoInteractions(entityManagerFactory);
        assertThat(logs.events(Level.ERROR)).singleElement().satisfies(e -> assertThat(e.message())
                .isEqualTo("No se puede conectar con la base de datos (Communications link failure). "
                        + "La aplicación sigue en marcha, pero las peticiones que la usan responderán 503 "
                        + "hasta que esté disponible"));
    }

    @Test
    void siHikariNoPuedeCrearElPoolTambienRegistraElErrorSinLanzar() throws Exception {
        given(dataSource.getConnection()).willThrow(new IllegalStateException("Failed to initialize pool"));

        assertThatNoException().isThrownBy(check::checkDatabase);

        assertThat(logs.events(Level.ERROR)).singleElement()
                .satisfies(e -> assertThat(e.message()).contains("No se puede conectar con la base de datos")
                        .contains("Failed to initialize pool"));
    }

    @Test
    void esquemaQueNoEncajaRegistraUnErrorConLosFallosYNoLanza() throws Exception {
        givenConnected();
        willThrow(new SchemaValidationException("Schema validation failed",
                new IllegalStateException("missing column [color] in table [pet]")))
                .given(schemaManager).validate();

        assertThatNoException().isThrownBy(check::checkDatabase);

        assertThat(logs.events(Level.ERROR)).singleElement().satisfies(e -> assertThat(e.message())
                .contains("El esquema de la base de datos no encaja con las entidades")
                .contains("missing column [color] in table [pet]")
                .contains("La aplicación sigue en marcha"));
    }

    @Test
    void unErrorInesperadoAlValidarTampocoImpideArrancar() throws Exception {
        givenConnected();
        willThrow(new IllegalStateException("inesperado")).given(schemaManager).validate();

        assertThatNoException().isThrownBy(check::checkDatabase);

        assertThat(logs.events(Level.ERROR)).singleElement().satisfies(e -> {
            assertThat(e.message()).contains("Error al validar el esquema").contains("inesperado");
            assertThat(e.thrown()).isInstanceOf(IllegalStateException.class);
        });
    }
}
