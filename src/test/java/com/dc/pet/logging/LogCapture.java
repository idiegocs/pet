package com.dc.pet.logging;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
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
 * {@code OutputCaptureExtension} no vería los INFO/WARN. Al terminar cada test
 * deja la configuración como estaba. Uso:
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
    private LoggerContext context;
    private LoggerConfig loggerConfig;
    /** true si la configuración del logger la ha creado esta captura (y hay que quitarla al terminar). */
    private boolean createdConfig;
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
    public void beforeEach(ExtensionContext extensionContext) {
        events.clear();
        appender = new AbstractAppender("LogCapture-" + loggerName, null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                events.add(new Event(event.getLevel(), event.getMessage().getFormattedMessage(),
                        Map.copyOf(event.getContextData().toMap()), event.getThrown()));
            }
        };
        appender.start();

        context = ((Logger) LogManager.getLogger(loggerName)).getContext();
        Configuration config = context.getConfiguration();
        loggerConfig = config.getLoggers().get(loggerName);
        createdConfig = loggerConfig == null;
        if (createdConfig) {
            loggerConfig = LoggerConfig.newBuilder()
                    .withLoggerName(loggerName)
                    .withLevel(Level.DEBUG)
                    .withAdditivity(true)
                    .withConfig(config)
                    .build();
            config.addLogger(loggerName, loggerConfig);
        } else {
            previousLevel = loggerConfig.getLevel();
            loggerConfig.setLevel(Level.DEBUG);
        }
        loggerConfig.addAppender(appender, null, null);
        context.updateLoggers();
    }

    @Override
    public void afterEach(ExtensionContext extensionContext) {
        loggerConfig.removeAppender(appender.getName());
        if (createdConfig) {
            context.getConfiguration().removeLogger(loggerName);
        } else {
            loggerConfig.setLevel(previousLevel);
        }
        context.updateLoggers();
        appender.stop();
    }
}
