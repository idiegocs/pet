package com.dc.pet.api;

import com.dc.pet.TestcontainersConfiguration;
import com.dc.pet.entity.Breed;
import com.dc.pet.repository.BreedRepository;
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
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Extremo a extremo de razas contra MySQL (Testcontainers). Cada test se deshace al terminar.
 * <p>
 * Los ids de especie son fijos (Perro 1, Gato 2, Conejo 3), pero los de raza
 * dependen del orden de inserción de 02-data.sql: se buscan por nombre.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class BreedApiTest {

    private static final long PERRO = 1;
    private static final long GATO = 2;

    @Autowired
    MockMvc mvc;

    @Autowired
    BreedRepository repository;

    private long idOf(String name) {
        return repository.findAll().stream()
                .filter(b -> b.getName().equals(name))
                .map(Breed::getId)
                .findFirst().orElseThrow();
    }

    @Test
    void consultaBeagleConSuEspecieYDatos() throws Exception {
        mvc.perform(get("/api/v1/breeds/{id}", idOf("Beagle")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.species.id").value(PERRO))
                .andExpect(jsonPath("$.species.name").value("Perro"))
                .andExpect(jsonPath("$.size").value("MEDIUM"))
                .andExpect(jsonPath("$.originCountry").value("Reino Unido"));
    }

    @Test
    void razaInexistenteDevuelve404() throws Exception {
        mvc.perform(get("/api/v1/breeds/{id}", 999_999))
                .andExpect(status().isNotFound());
    }

    @Test
    void listaTodasLasRazasOrdenadasPorNombre() throws Exception {
        mvc.perform(get("/api/v1/breeds"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(8)))
                .andExpect(jsonPath("$.content[0].name").value("Beagle"))
                .andExpect(jsonPath("$.page.totalElements").value(8));
    }

    @Test
    void filtraLasRazasDeGato() throws Exception {
        mvc.perform(get("/api/v1/breeds").param("speciesId", String.valueOf(GATO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name").value(contains("Maine Coon", "Persa", "Siamés")));
    }

    @Test
    void paginaConMetadatos() throws Exception {
        mvc.perform(get("/api/v1/breeds").param("page", "0").param("size", "3"))
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.page.size").value(3))
                .andExpect(jsonPath("$.page.number").value(0))
                .andExpect(jsonPath("$.page.totalElements").value(8))
                .andExpect(jsonPath("$.page.totalPages").value(3));
    }

    @Test
    void tamanoDePaginaExcesivoSeLimitaA100() throws Exception {
        mvc.perform(get("/api/v1/breeds").param("size", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.size").value(100));
    }

    @Test
    void paginaFueraDeRangoDevuelveContenidoVacioConLosTotales() throws Exception {
        mvc.perform(get("/api/v1/breeds").param("page", "10").param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.page.totalElements").value(8))
                .andExpect(jsonPath("$.page.totalPages").value(3));
    }

    @Test
    void creaUnaRazaYSePuedeConsultar() throws Exception {
        String location = mvc.perform(post("/api/v1/breeds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"speciesId\":1,\"name\":\"Bulldog Francés\",\"size\":\"SMALL\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.species.name").value("Perro"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn().getResponse().getHeader("Location");

        assertThat(location).matches(".*/api/v1/breeds/\\d+");
        mvc.perform(get(location))
                .andExpect(jsonPath("$.name").value("Bulldog Francés"))
                .andExpect(jsonPath("$.size").value("SMALL"))
                .andExpect(jsonPath("$.originCountry").doesNotExist());
    }

    @Test
    void crearConEspecieInexistenteDevuelve400() throws Exception {
        mvc.perform(post("/api/v1/breeds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"speciesId\":999,\"name\":\"X\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("No existe la especie con id 999"));
    }

    @Test
    void nombreRepetidoEnLaEspecieDevuelve409PeroEnOtraEspecieNo() throws Exception {
        mvc.perform(post("/api/v1/breeds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"speciesId\":1,\"name\":\"beagle\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ya existe la raza 'beagle' en la especie 'Perro'"));

        mvc.perform(post("/api/v1/breeds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"speciesId\":2,\"name\":\"Beagle\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void actualizaLaRazaManteniendoSuEspecie() throws Exception {
        long beagle = idOf("Beagle");

        mvc.perform(put("/api/v1/breeds/{id}", beagle)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"speciesId\":1,\"name\":\"Beagle\",\"size\":\"SMALL\",\"lifeExpectancyMin\":13}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value("SMALL"))
                .andExpect(jsonPath("$.lifeExpectancyMin").value(13))
                .andExpect(jsonPath("$.originCountry").doesNotExist());
    }

    @Test
    void noSePuedeMoverUnaRazaAOtraEspecie() throws Exception {
        long beagle = idOf("Beagle");

        mvc.perform(put("/api/v1/breeds/{id}", beagle)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"speciesId\":2,\"name\":\"Beagle\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La especie de una raza no se puede cambiar"));

        mvc.perform(get("/api/v1/breeds/{id}", beagle))
                .andExpect(jsonPath("$.species.name").value("Perro"))
                .andExpect(jsonPath("$.size").value("MEDIUM"));
    }

    @Test
    void esperanzaDeVidaIncoherenteYTamanoInvalidoDevuelven400() throws Exception {
        mvc.perform(post("/api/v1/breeds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"speciesId\":1,\"name\":\"X\",\"lifeExpectancyMin\":15,\"lifeExpectancyMax\":10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("la esperanza de vida mínima no puede superar a la máxima"));

        mvc.perform(post("/api/v1/breeds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"speciesId\":1,\"name\":\"X\",\"size\":\"HUGE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("size"));
    }

    @Test
    void borraUnaRazaSinMascotas() throws Exception {
        long persa = idOf("Persa");

        mvc.perform(delete("/api/v1/breeds/{id}", persa))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/breeds/{id}", persa))
                .andExpect(status().isNotFound());
    }

    @Test
    void noSePuedeBorrarUnaRazaConMascotas() throws Exception {
        long labrador = idOf("Labrador Retriever");

        mvc.perform(delete("/api/v1/breeds/{id}", labrador))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("No se puede borrar la raza 'Labrador Retriever': tiene 1 mascota asociada"));
        mvc.perform(get("/api/v1/breeds/{id}", labrador))
                .andExpect(status().isOk());
    }
}
