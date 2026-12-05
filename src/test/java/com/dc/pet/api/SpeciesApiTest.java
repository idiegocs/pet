package com.dc.pet.api;

import com.dc.pet.TestcontainersConfiguration;
import com.dc.pet.repository.BreedRepository;
import com.dc.pet.repository.PetRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Extremo a extremo: HTTP → controller → servicio → JPA → MySQL (Testcontainers).
 * Cada test se deshace al terminar (@Transactional), así que parten de los
 * datos de ejemplo de db/init: Perro (id 1), Gato (id 2), Conejo (id 3).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class SpeciesApiTest {

    private static final long PERRO = 1;
    private static final long GATO = 2;

    @Autowired
    MockMvc mvc;

    @Autowired
    BreedRepository breedRepository;

    @Autowired
    PetRepository petRepository;

    @Test
    void listaLasEspeciesOrdenadasPorNombre() throws Exception {
        mvc.perform(get("/api/v1/species"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name").value(contains("Conejo", "Gato", "Perro")))
                .andExpect(jsonPath("$.page.totalElements").value(3));
    }

    @Test
    void consultaUnaEspecieConSuFechaDeCreacion() throws Exception {
        mvc.perform(get("/api/v1/species/{id}", PERRO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Perro"))
                .andExpect(jsonPath("$.createdAt").value(matchesPattern("\\d{4}-\\d{2}-\\d{2}T.*Z")));
    }

    @Test
    void especieInexistenteDevuelve404() throws Exception {
        mvc.perform(get("/api/v1/species/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No existe especie con id 999999"));
    }

    @Test
    void creaUnaEspecieYSePuedeConsultarEnSuLocation() throws Exception {
        String location = mvc.perform(post("/api/v1/species")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hurón\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Hurón"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn().getResponse().getHeader("Location");

        assertThat(location).matches(".*/api/v1/species/\\d+");
        mvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Hurón"));
    }

    @Test
    void nombreDuplicadoSinDistinguirMayusculasDevuelve409() throws Exception {
        mvc.perform(post("/api/v1/species")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"perro\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ya existe una especie con el nombre 'perro'"));
    }

    @Test
    void nombreVacioDevuelve400ConElCampo() throws Exception {
        mvc.perform(post("/api/v1/species")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    @Test
    void renombrarConservaSusRazasYMascotas() throws Exception {
        mvc.perform(put("/api/v1/species/{id}", GATO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Gato doméstico\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Gato doméstico"));

        mvc.perform(get("/api/v1/species/{id}", GATO))
                .andExpect(jsonPath("$.name").value("Gato doméstico"));
        assertThat(breedRepository.countBySpeciesId(GATO)).isEqualTo(3);
        assertThat(petRepository.countBySpeciesId(GATO)).isEqualTo(1);
    }

    @Test
    void renombrarConSuPropioNombreFunciona() throws Exception {
        mvc.perform(put("/api/v1/species/{id}", PERRO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Perro\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void noSePuedeBorrarUnaEspecieEnUso() throws Exception {
        mvc.perform(delete("/api/v1/species/{id}", PERRO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("tiene 4 razas y 3 mascotas asociadas")));

        mvc.perform(get("/api/v1/species/{id}", PERRO))
                .andExpect(status().isOk());
    }

    @Test
    void borraUnaEspecieSinDependientes() throws Exception {
        String location = mvc.perform(post("/api/v1/species")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hurón\"}"))
                .andReturn().getResponse().getHeader("Location");

        mvc.perform(delete(location))
                .andExpect(status().isNoContent());
        mvc.perform(get(location))
                .andExpect(status().isNotFound());
    }

    @Test
    void ordenarPorCampoInexistenteDevuelve400() throws Exception {
        mvc.perform(get("/api/v1/species").param("sort", "foo"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Content-Type", containsString("application/problem+json")));
    }
}
