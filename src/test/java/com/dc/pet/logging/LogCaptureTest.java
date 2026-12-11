package com.dc.pet.logging;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** La captura deja la configuración de Log4j2 como estaba, para no afectar a otros tests. */
class LogCaptureTest {

    /** Clases que solo sirven de nombre de logger. */
    private static final class SinConfiguracion {
    }

    private static final class ConConfiguracion {
    }

    private static Logger logger(Class<?> type) {
        // Por nombre: LogManager.getLogger(Class) usaría el nombre canónico, y @Slf4j usa getName()
        return (Logger) LogManager.getLogger(type.getName());
    }

    @Test
    void sinConfiguracionPropiaLaQuitaAlTerminar() {
        Level before = logger(SinConfiguracion.class).getLevel();
        LogCapture capture = LogCapture.of(SinConfiguracion.class);

        capture.beforeEach(null);
        logger(SinConfiguracion.class).debug("capturado");
        capture.afterEach(null);

        assertThat(capture.events()).extracting(LogCapture.Event::message).containsExactly("capturado");
        Logger logger = logger(SinConfiguracion.class);
        assertThat(logger.getContext().getConfiguration().getLoggers()).doesNotContainKey(logger.getName());
        assertThat(logger.getLevel()).isEqualTo(before);
        assertThat(logger.getAppenders().keySet()).noneMatch(name -> name.startsWith("LogCapture-"));
    }

    @Test
    void conConfiguracionPropiaRestauraSuNivel() {
        Configurator.setLevel(ConConfiguracion.class.getName(), Level.WARN);
        LogCapture capture = LogCapture.of(ConConfiguracion.class);

        capture.beforeEach(null);
        assertThat(logger(ConConfiguracion.class).getLevel()).isEqualTo(Level.DEBUG);
        capture.afterEach(null);

        assertThat(logger(ConConfiguracion.class).getLevel()).isEqualTo(Level.WARN);
        assertThat(logger(ConConfiguracion.class).getAppenders().keySet()).noneMatch(name -> name.startsWith("LogCapture-"));
    }
}
