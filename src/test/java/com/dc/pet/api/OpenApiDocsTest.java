package com.dc.pet.api;

import com.dc.pet.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La especificación OpenAPI y Swagger UI se publican con todos los endpoints.
 * Usa el mismo contexto que los demás *ApiTest, así que no arranca otro MySQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiDocsTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectProvider<BuildProperties> buildProperties;

    @Test
    void apiDocsIncluyeLosRecursosYLaVersionDelPom() throws Exception {
        BuildProperties build = buildProperties.getIfAvailable();
        String expectedVersion = build != null ? build.getVersion() : "desconocida";

        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Pet API"))
                .andExpect(jsonPath("$.info.version").value(expectedVersion))
                .andExpect(jsonPath("$.paths['/api/v1/species']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/species/{id}']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/breeds']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/breeds/{id}']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/pets']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/pets/{id}']").exists())
                .andExpect(jsonPath("$.components.schemas.PetRequest").exists())
                .andExpect(jsonPath("$.paths['/api/v1/messages'].post.responses['202']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/messages'].post.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/messages'].post.responses['503']").exists())
                .andExpect(jsonPath("$.components.schemas.MessageRequest").exists())
                .andExpect(jsonPath("$.components.schemas.MessageRequest.properties.detail.type").value("object"))
                .andExpect(jsonPath("$.components.schemas.JsonNode").doesNotExist());
    }

    @Test
    void swaggerUiEstaPublicado() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }
}
