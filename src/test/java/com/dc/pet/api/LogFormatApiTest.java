package com.dc.pet.api;

import com.dc.pet.TestcontainersConfiguration;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Formato de línea y destinos del log con la configuración real (log4j2-spring.xml),
 * que solo se carga con un contexto de Spring Boot.
 */
@Slf4j
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class LogFormatApiTest {

    /** Códigos ANSI de color que añade %highlight en la consola. */
    private static final Pattern ANSI = Pattern.compile("\u001B\\[[;\\d]*m");

    /** fecha ISO con desfase, nivel, [hilo], [requestId vacío], logger abreviado:línea - mensaje */
    private static final String LINE = "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}(Z|[+-]\\d{2}:\\d{2}) "
            + "INFO  \\[[^]]+] \\[] c\\.d\\.p\\.a\\.LogFormatApiTest:\\d+ - ";

    @Test
    void laLineaDeConsolaSigueElPatron(CapturedOutput output) {
        String text = "Formato de consola " + UUID.randomUUID();
        log.info(text);

        assertThat(plain(output.getOut())).containsPattern(LINE + Pattern.quote(text) + "\\R");
    }

    @Test
    void laExcepcionVaEnLasLineasSiguientes(CapturedOutput output) {
        String text = "Error de prueba " + UUID.randomUUID();
        log.error(text, new IllegalStateException("causa de prueba"));

        assertThat(plain(output.getOut())).containsPattern(Pattern.quote(text)
                + "\\R" + Pattern.quote("java.lang.IllegalStateException: causa de prueba")
                + "\\R\\s+at com\\.dc\\.pet\\.api\\.LogFormatApiTest\\.");
    }

    @Test
    void elFicheroRecibeLaMismaLineaSinColoresYEnUtf8() throws IOException {
        String text = "Mascota pequeña " + UUID.randomUUID();
        log.info(text);

        Path file = Path.of(Objects.requireNonNullElse(System.getProperty("LOG_PATH"), "logs"), "pet.log");
        String content = Files.readString(file, StandardCharsets.UTF_8);
        assertThat(content).containsPattern(LINE + Pattern.quote(text));
        assertThat(content).doesNotContain("\u001B[");
    }

    private static String plain(String output) {
        return ANSI.matcher(output).replaceAll("");
    }
}
