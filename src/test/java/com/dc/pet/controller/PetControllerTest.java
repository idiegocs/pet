package com.dc.pet.controller;

import com.dc.pet.dto.NamedRef;
import com.dc.pet.dto.PetRequest;
import com.dc.pet.dto.PetResponse;
import com.dc.pet.entity.Sex;
import com.dc.pet.exception.ConflictException;
import com.dc.pet.exception.InvalidReferenceException;
import com.dc.pet.exception.NotFoundException;
import com.dc.pet.logging.RequestIds;
import com.dc.pet.service.PetService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test unitario de la capa HTTP de mascotas: el servicio está mockeado, no hay base de datos.
 */
@WebMvcTest(PetController.class)
class PetControllerTest {

    private static final Instant T = Instant.parse("2026-01-01T00:00:00Z");

    private static final PetResponse TOBY = new PetResponse(
            1L, "Toby", new NamedRef(1L, "Perro"), new NamedRef(5L, "Labrador Retriever"),
            Sex.MALE, LocalDate.of(2020, 4, 15), "Dorado", new BigDecimal("31.50"),
            "941000024680135", true, null, T, T);

    private static final PetResponse CANELA = new PetResponse(
            5L, "Canela", new NamedRef(1L, "Perro"), null,
            Sex.FEMALE, null, null, null, null, false, null, T, T);

    @Autowired
    MockMvc mvc;

    @MockitoBean
    PetService service;

    @Test
    void listaPasandoLosTresFiltrosYOrdenaPorIdPorDefecto() throws Exception {
        when(service.findAll(eq(1L), eq(5L), eq("to"), any()))
                .thenAnswer(inv -> new PageImpl<>(List.of(TOBY), inv.getArgument(3), 1));

        mvc.perform(get("/api/v1/pets")
                        .param("speciesId", "1").param("breedId", "5").param("name", "to"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].breed.name").value("Labrador Retriever"))
                .andExpect(jsonPath("$.page.totalElements").value(1));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).findAll(eq(1L), eq(5L), eq("to"), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by("id"));
    }

    @Test
    void sinFiltrosPasaNulosYRespetaLaPaginacionYOrdenPedidos() throws Exception {
        when(service.findAll(isNull(), isNull(), isNull(), any()))
                .thenAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(3), 0));

        mvc.perform(get("/api/v1/pets").param("page", "2").param("size", "5").param("sort", "name,desc"))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).findAll(isNull(), isNull(), isNull(), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(2);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(5);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "name"));
    }

    @Test
    void consultaUnaMascotaConTodosSusCampos() throws Exception {
        when(service.findById(1L)).thenReturn(TOBY);

        mvc.perform(get("/api/v1/pets/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.species.name").value("Perro"))
                .andExpect(jsonPath("$.breed.id").value(5))
                .andExpect(jsonPath("$.sex").value("MALE"))
                .andExpect(jsonPath("$.birthDate").value("2020-04-15"))
                .andExpect(jsonPath("$.weightKg").value(31.5))
                .andExpect(jsonPath("$.microchip").value("941000024680135"))
                .andExpect(jsonPath("$.sterilized").value(true))
                .andExpect(jsonPath("$.updatedAt").value("2026-01-01T00:00:00Z"));
    }

    @Test
    void mascotaMestizaDevuelveBreedNull() throws Exception {
        when(service.findById(5L)).thenReturn(CANELA);

        mvc.perform(get("/api/v1/pets/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.breed").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void inexistenteDevuelve404() throws Exception {
        when(service.findById(99L)).thenThrow(new NotFoundException("mascota", 99L));

        mvc.perform(get("/api/v1/pets/99").header(RequestIds.HEADER, "pedido-42"))
                .andExpect(status().isNotFound())
                .andExpect(header().string(RequestIds.HEADER, "pedido-42"))
                .andExpect(jsonPath("$.detail").value("No existe mascota con id 99"))
                .andExpect(jsonPath("$.requestId").value("pedido-42"));
    }

    @Test
    void creaYDevuelve201ConLocation() throws Exception {
        when(service.create(any())).thenReturn(new PetResponse(
                9L, "Kira", new NamedRef(1L, "Perro"), null, Sex.UNKNOWN,
                null, null, null, null, false, null, T, T));

        mvc.perform(post("/api/v1/pets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kira\",\"speciesId\":1,\"weightKg\":12.30,\"birthDate\":\"2024-02-29\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/pets/9")))
                .andExpect(jsonPath("$.sex").value("UNKNOWN"))
                .andExpect(jsonPath("$.sterilized").value(false));

        verify(service).create(new PetRequest("Kira", 1L, null, null, LocalDate.of(2024, 2, 29),
                null, new BigDecimal("12.30"), null, null, null));
    }

    @Test
    void variosCamposInvalidosALaVezSeIndicanTodos() throws Exception {
        mvc.perform(post("/api/v1/pets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"speciesId\":1,\"weightKg\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("name", "weightKg")))
                .andExpect(jsonPath("$.requestId").isNotEmpty());

        verifyNoInteractions(service);
    }

    @Test
    void fechaDeNacimientoFuturaDevuelve400() throws Exception {
        String tomorrow = LocalDate.now().plusDays(1).toString();

        mvc.perform(post("/api/v1/pets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kira\",\"speciesId\":1,\"birthDate\":\"" + tomorrow + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("birthDate"));

        verifyNoInteractions(service);
    }

    @Test
    void sinEspecieDevuelve400TambienAlActualizar() throws Exception {
        mvc.perform(put("/api/v1/pets/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Toby\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("speciesId"));

        verifyNoInteractions(service);
    }

    @Test
    void sexoInvalidoOFechaMalFormadaDevuelven400ConElCampo() throws Exception {
        mvc.perform(post("/api/v1/pets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kira\",\"speciesId\":1,\"sex\":\"M\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("sex"))
                .andExpect(jsonPath("$.errors[0].message").value(containsString("MALE, FEMALE, UNKNOWN")));

        mvc.perform(post("/api/v1/pets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kira\",\"speciesId\":1,\"birthDate\":\"15/04/2020\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("birthDate"));
    }

    @Test
    void actualizaYDevuelve200() throws Exception {
        when(service.update(eq(1L), any())).thenReturn(TOBY);

        mvc.perform(put("/api/v1/pets/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Toby\",\"speciesId\":1,\"breedId\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Toby"));
    }

    @Test
    void razaDeOtraEspecieDevuelve400() throws Exception {
        when(service.create(any())).thenThrow(
                new InvalidReferenceException("La raza 'Labrador Retriever' no pertenece a la especie 'Gato'"));

        mvc.perform(post("/api/v1/pets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kira\",\"speciesId\":2,\"breedId\":5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La raza 'Labrador Retriever' no pertenece a la especie 'Gato'"));
    }

    @Test
    void microchipDuplicadoDevuelve409() throws Exception {
        when(service.create(any())).thenThrow(
                new ConflictException("El microchip '941000024680135' ya está registrado en otra mascota"));

        mvc.perform(post("/api/v1/pets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kira\",\"speciesId\":1,\"microchip\":\"941000024680135\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("El microchip '941000024680135' ya está registrado en otra mascota"));
    }

    @Test
    void borraYDevuelve204() throws Exception {
        mvc.perform(delete("/api/v1/pets/1"))
                .andExpect(status().isNoContent());

        verify(service).delete(1L);
    }

    @Test
    void borrarInexistenteDevuelve404() throws Exception {
        doThrow(new NotFoundException("mascota", 99L)).when(service).delete(99L);

        mvc.perform(delete("/api/v1/pets/99"))
                .andExpect(status().isNotFound());
    }

    @Test
    void metodoNoSoportadoDevuelve405() throws Exception {
        mvc.perform(patch("/api/v1/pets/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }
}
