package com.dc.pet.logging;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Captura en memoria los eventos de log de una clase durante cada test.
 * <p>
 * No depende de la configuración de Log4j2 cargada: sin Spring, Log4j2 no lee
 * log4j2-spring.xml y su configuración por defecto solo muestra ERROR, así que
 * {@code OutputCaptureExtension} no vería los INFO/WARN. Uso:
 * <pre>{@code
 * @RegisterExtension
 * final LogCapture logs = LogCapture.of(MiClase.class);
 * }</pre>
 */
public final class LogCapture implements BeforeEachCallback, AfterEachCallback {

    /** Un evento capturado: nivel, mensaje ya formateado, MDC del momento y excepción adjunta (o null). */
    public record Event(Level level, String message, Map<String, String> mdc, Throwable thrown) {
    }

    private final String loggerName;
    private final List<Event> events = new CopyOnWriteArrayList<>();
    private AbstractAppender appender;
    private Level previousLevel;

    private LogCapture(String loggerName) {
        this.loggerName = loggerName;
    }

    public static LogCapture of(Class<?> type) {
        return new LogCapture(type.getName());
    }

    public List<Event> events() {
        return List.copyOf(events);
    }

    public List<Event> events(Level level) {
        return events.stream().filter(e -> e.level() == level).toList();
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        events.clear();
        appender = new AbstractAppender("LogCapture-" + loggerName, null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                events.add(new Event(event.getLevel(), event.getMessage().getFormattedMessage(),
                        Map.copyOf(event.getContextData().toMap()), event.getThrown()));
            }
        };
        appender.start();
        Logger logger = coreLogger();
        previousLevel = logger.getLevel();
        logger.addAppender(appender);
        // Después de addAppender, que crea la configuración propia del logger si no la tenía
        Configurator.setLevel(loggerName, Level.DEBUG);
    }

    @Override
    public void afterEach(ExtensionContext context) {
        coreLogger().removeAppender(appender);
        Configurator.setLevel(loggerName, previousLevel);
        appender.stop();
    }

    private Logger coreLogger() {
        return (Logger) LogManager.getLogger(loggerName);
    }
}
