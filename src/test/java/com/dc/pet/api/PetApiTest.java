package com.dc.pet.api;

import com.dc.pet.TestcontainersConfiguration;
import com.dc.pet.entity.Breed;
import com.dc.pet.entity.Pet;
import com.dc.pet.repository.BreedRepository;
import com.dc.pet.repository.PetRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Extremo a extremo de mascotas contra MySQL (Testcontainers). Cada test se deshace al terminar.
 * <p>
 * Los ids de especie son fijos (Perro 1, Gato 2); los de raza y mascota se buscan por nombre.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class PetApiTest {

    private static final long PERRO = 1;
    private static final long GATO = 2;
    private static final String TOBY_MICROCHIP = "941000024680135";

    @Autowired
    MockMvc mvc;

    @Autowired
    PetRepository petRepository;

    @Autowired
    BreedRepository breedRepository;

    private long petId(String name) {
        return petRepository.findAll().stream()
                .filter(p -> p.getName().equals(name))
                .map(Pet::getId)
                .findFirst().orElseThrow();
    }

    private long breedId(String name) {
        return breedRepository.findAll().stream()
                .filter(b -> b.getName().equals(name))
                .map(Breed::getId)
                .findFirst().orElseThrow();
    }

    private String json(String template, Object... args) {
        return template.formatted(args);
    }

    // --- Representación y consulta ---

    @Test
    void consultaATobyConEspecieYRaza() throws Exception {
        mvc.perform(get("/api/v1/pets/{id}", petId("Toby")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.species.id").value(PERRO))
                .andExpect(jsonPath("$.species.name").value("Perro"))
                .andExpect(jsonPath("$.breed.name").value("Labrador Retriever"))
                .andExpect(jsonPath("$.birthDate").value("2020-04-15"))
                .andExpect(jsonPath("$.microchip").value(TOBY_MICROCHIP))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());
    }

    @Test
    void canelaEsMestizaConBreedNull() throws Exception {
        mvc.perform(get("/api/v1/pets/{id}", petId("Canela")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.species.name").value("Perro"))
                .andExpect(jsonPath("$.breed").value(nullValue()));
    }

    @Test
    void mascotaInexistenteDevuelve404ComoProblemDetails() throws Exception {
        mvc.perform(get("/api/v1/pets/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("No existe mascota con id 999999"));
    }

    // --- Listado y filtros ---

    @Test
    void listadoPorDefectoConMetadatos() throws Exception {
        mvc.perform(get("/api/v1/pets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(5)))
                .andExpect(jsonPath("$.page.totalElements").value(5))
                .andExpect(jsonPath("$.page.size").value(20));
    }

    @Test
    void filtraPorEspecie() throws Exception {
        mvc.perform(get("/api/v1/pets").param("speciesId", String.valueOf(PERRO)))
                .andExpect(jsonPath("$.content[*].name").value(containsInAnyOrder("Toby", "Rocky", "Canela")));
    }

    @Test
    void filtraPorNombreParcialSinDistinguirMayusculas() throws Exception {
        mvc.perform(get("/api/v1/pets").param("name", "LU"))
                .andExpect(jsonPath("$.content[*].name").value(containsInAnyOrder("Luna")));
        mvc.perform(get("/api/v1/pets").param("name", "lu"))
                .andExpect(jsonPath("$.content[*].name").value(containsInAnyOrder("Luna")));
    }

    @Test
    void filtrosCombinadosSinResultadosDevuelvenListaVacia() throws Exception {
        mvc.perform(get("/api/v1/pets")
                        .param("speciesId", String.valueOf(GATO))
                        .param("breedId", String.valueOf(breedId("Beagle"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.page.totalElements").value(0));
    }

    // --- Alta ---

    @Test
    void altaDeKiraConValoresPorDefecto() throws Exception {
        String location = mvc.perform(post("/api/v1/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Kira\",\"speciesId\":%d,\"breedId\":%d}", PERRO, breedId("Beagle"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sex").value("UNKNOWN"))
                .andExpect(jsonPath("$.sterilized").value(false))
                .andExpect(jsonPath("$.breed.name").value("Beagle"))
                .andReturn().getResponse().getHeader("Location");

        assertThat(location).matches(".*/api/v1/pets/\\d+");
        mvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Kira"));
    }

    @Test
    void altaDeMestizo() throws Exception {
        mvc.perform(post("/api/v1/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Pipo\",\"speciesId\":%d,\"weightKg\":8.75}", PERRO)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.breed").value(nullValue()))
                .andExpect(jsonPath("$.weightKg").value(8.75));
    }

    @Test
    void especieInexistenteDevuelve400() throws Exception {
        mvc.perform(post("/api/v1/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kira\",\"speciesId\":999}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("No existe la especie con id 999"));
    }

    @Test
    void razaDeOtraEspecieDevuelve400() throws Exception {
        mvc.perform(post("/api/v1/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Kira\",\"speciesId\":%d,\"breedId\":%d}",
                                GATO, breedId("Labrador Retriever"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La raza 'Labrador Retriever' no pertenece a la especie 'Gato'"));
    }

    @Test
    void microchipDeTobyDevuelve409() throws Exception {
        mvc.perform(post("/api/v1/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Kira\",\"speciesId\":%d,\"microchip\":\"%s\"}", PERRO, TOBY_MICROCHIP)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("El microchip '941000024680135' ya está registrado en otra mascota"));
    }

    // --- Validación y formato de errores ---

    @Test
    void variosCamposInvalidosSeIndicanTodos() throws Exception {
        mvc.perform(post("/api/v1/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"speciesId\":%d,\"weightKg\":-1}", PERRO)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("name", "weightKg")));
    }

    @Test
    void fechaFuturaYPesoCeroDevuelven400ConElCampo() throws Exception {
        mvc.perform(post("/api/v1/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Kira\",\"speciesId\":%d,\"birthDate\":\"2999-01-01\"}", PERRO)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("birthDate"));

        mvc.perform(post("/api/v1/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Kira\",\"speciesId\":%d,\"weightKg\":0}", PERRO)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("weightKg"));
    }

    /** Antes llegaban a MySQL: el peso se redondeaba (o violaba el CHECK → 409) y el texto largo daba 409. */
    @Test
    void pesoConTresDecimalesYNotasDemasiadoLargasDevuelven400ConElCampo() throws Exception {
        mvc.perform(post("/api/v1/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Kira\",\"speciesId\":%d,\"weightKg\":0.001}", PERRO)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("weightKg"));

        mvc.perform(post("/api/v1/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Kira\",\"speciesId\":%d,\"notes\":\"%s\"}", PERRO, "x".repeat(70_000))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("notes"));
    }

    @Test
    void elAltaDevuelveLosMismosValoresQueLuegoSeLeen() throws Exception {
        String location = mvc.perform(post("/api/v1/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"  Kira  \",\"speciesId\":%d,\"weightKg\":8.75,\"microchip\":\"   \"}", PERRO)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Kira"))
                .andExpect(jsonPath("$.microchip").value(nullValue()))
                .andReturn().getResponse().getHeader("Location");

        mvc.perform(get(location))
                .andExpect(jsonPath("$.name").value("Kira"))
                .andExpect(jsonPath("$.weightKg").value(8.75))
                .andExpect(jsonPath("$.microchip").value(nullValue()));
    }

    @Test
    void jsonMalFormadoYMetodoNoPermitidoSonProblemDetails() throws Exception {
        mvc.perform(post("/api/v1/pets").contentType(MediaType.APPLICATION_JSON).content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mvc.perform(patch("/api/v1/pets/{id}", petId("Toby")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    // --- Actualización ---

    @Test
    void actualizaConservandoSuMicrochipYUpdatedAtNoRetrocede() throws Exception {
        long toby = petId("Toby");
        String before = mvc.perform(get("/api/v1/pets/{id}", toby))
                .andReturn().getResponse().getContentAsString();
        Instant updatedBefore = Instant.parse(JsonPath.read(before, "$.updatedAt"));

        String after = mvc.perform(put("/api/v1/pets/{id}", toby)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Toby\",\"speciesId\":%d,\"breedId\":%d,\"sex\":\"MALE\","
                                        + "\"color\":\"Dorado oscuro\",\"microchip\":\"%s\",\"sterilized\":true}",
                                PERRO, breedId("Labrador Retriever"), TOBY_MICROCHIP)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.color").value("Dorado oscuro"))
                .andExpect(jsonPath("$.microchip").value(TOBY_MICROCHIP))
                .andReturn().getResponse().getContentAsString();

        assertThat(Instant.parse(JsonPath.<String>read(after, "$.updatedAt"))).isAfterOrEqualTo(updatedBefore);
    }

    @Test
    void actualizarSinRazaLaQuita() throws Exception {
        long toby = petId("Toby");

        mvc.perform(put("/api/v1/pets/{id}", toby)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Toby\",\"speciesId\":%d}", PERRO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.breed").value(nullValue()));

        mvc.perform(get("/api/v1/pets/{id}", toby))
                .andExpect(jsonPath("$.breed").value(nullValue()))
                .andExpect(jsonPath("$.microchip").value(nullValue()));
    }

    @Test
    void unaMascotaPuedeCambiarDeEspecieConUnaRazaCoherente() throws Exception {
        mvc.perform(put("/api/v1/pets/{id}", petId("Canela"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Canela\",\"speciesId\":%d,\"breedId\":%d}", GATO, breedId("Persa"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.species.name").value("Gato"))
                .andExpect(jsonPath("$.breed.name").value("Persa"));
    }

    @Test
    void actualizarConElMicrochipDeOtraMascotaDevuelve409() throws Exception {
        mvc.perform(put("/api/v1/pets/{id}", petId("Canela"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("{\"name\":\"Canela\",\"speciesId\":%d,\"microchip\":\"%s\"}", PERRO, TOBY_MICROCHIP)))
                .andExpect(status().isConflict());
    }

    // --- Borrado ---

    @Test
    void borraUnaMascotaYDespuesDa404() throws Exception {
        long rocky = petId("Rocky");

        mvc.perform(delete("/api/v1/pets/{id}", rocky))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/pets/{id}", rocky))
                .andExpect(status().isNotFound());
    }

    @Test
    void borrarInexistenteDevuelve404() throws Exception {
        mvc.perform(delete("/api/v1/pets/{id}", 999_999))
                .andExpect(status().isNotFound());
    }
}
