package com.dc.pet.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Muestra en el log la versión de la aplicación al terminar de arrancar.
 * La versión sale de META-INF/build-info.properties, que genera el goal
 * build-info del spring-boot-maven-plugin.
 */
@Slf4j
@Component
public class StartupVersionLogger {

    private final ObjectProvider<BuildProperties> buildProperties;

    public StartupVersionLogger(ObjectProvider<BuildProperties> buildProperties) {
        this.buildProperties = buildProperties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logVersion() {
        BuildProperties build = buildProperties.getIfAvailable();
        if (build == null) {
            log.warn("Versión desconocida: falta META-INF/build-info.properties (compila con Maven: ./mvnw compile)");
            return;
        }
        log.info("{} versión {} (build {})", build.getArtifact(), build.getVersion(), build.getTime());
    }
}
