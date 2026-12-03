package com.dc.pet.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Metadatos del documento OpenAPI (/v3/api-docs, Swagger UI en /swagger-ui.html).
 * La versión sale de BuildProperties, igual que en el log de arranque.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI petOpenApi(ObjectProvider<BuildProperties> buildProperties) {
        BuildProperties build = buildProperties.getIfAvailable();
        String version = build != null ? build.getVersion() : "desconocida";
        return new OpenAPI().info(new Info()
                .title("Pet API")
                .description("API REST de gestión de mascotas: especies, razas y mascotas.")
                .version(version));
    }
}
