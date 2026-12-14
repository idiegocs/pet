package com.dc.pet.controller;

import com.dc.pet.dto.SpeciesRequest;
import com.dc.pet.dto.SpeciesResponse;
import com.dc.pet.entity.Species;
import com.dc.pet.exception.ConflictException;
import com.dc.pet.exception.NotFoundException;
import com.dc.pet.service.SpeciesService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.data.core.TypeInformation;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.CannotCreateTransactionException;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
 * Test unitario de la capa HTTP: el servicio está mockeado, no hay base de datos.
 */
@WebMvcTest(SpeciesController.class)
class SpeciesControllerTest {

    private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");
    private static final SpeciesResponse PERRO = new SpeciesResponse(1L, "Perro", CREATED);

    @Autowired
    MockMvc mvc;

    @MockitoBean
    SpeciesService service;

    @Test
    void listaPaginadoOrdenadoPorNombreConMetadatos() throws Exception {
        when(service.findAll(any())).thenAnswer(inv ->
                new PageImpl<>(List.of(PERRO), inv.getArgument(0), 1));

        mvc.perform(get("/api/v1/species"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].name").value("Perro"))
                .andExpect(jsonPath("$.content[0].createdAt").value("2026-01-01T00:00:00Z"))
                .andExpect(jsonPath("$.page.number").value(0))
                .andExpect(jsonPath("$.page.size").value(20))
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.page.totalPages").value(1));

        Pageable pageable = capturePageable();
        assertThat(pageable.getPageSize()).isEqualTo(20);
        assertThat(pageable.getSort()).isEqualTo(Sort.by("name"));
    }

    @Test
    void limitaElTamanoDePaginaA100() throws Exception {
        when(service.findAll(any())).thenAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(0), 0));

        mvc.perform(get("/api/v1/species").param("size", "500"))
                .andExpect(status().isOk());

        assertThat(capturePageable().getPageSize()).isEqualTo(100);
    }

    @Test
    void consultaUnaEspecie() throws Exception {
        when(service.findById(1L)).thenReturn(PERRO);

        mvc.perform(get("/api/v1/species/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Perro"));
    }

    @Test
    void inexistenteDevuelve404ProblemDetail() throws Exception {
        when(service.findById(99L)).thenThrow(new NotFoundException("especie", 99L));

        mvc.perform(get("/api/v1/species/99"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("No existe especie con id 99"));
    }

    @Test
    void creaYDevuelve201ConLocation() throws Exception {
        when(service.create(new SpeciesRequest("Hurón")))
                .thenReturn(new SpeciesResponse(4L, "Hurón", CREATED));

        mvc.perform(post("/api/v1/species")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hurón\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/species/4")))
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.name").value("Hurón"));
    }

    @Test
    void nombreVacioDevuelve400ConErrorsPorCampo() throws Exception {
        mvc.perform(post("/api/v1/species")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").isNotEmpty());

        verifyNoInteractions(service);
    }

    @Test
    void nombreDemasiadoLargoDevuelve400() throws Exception {
        mvc.perform(put("/api/v1/species/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + "x".repeat(51) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));

        verifyNoInteractions(service);
    }

    @Test
    void jsonMalFormadoDevuelve400ProblemDetail() throws Exception {
        mvc.perform(post("/api/v1/species")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void duplicadoDevuelve409() throws Exception {
        when(service.create(any())).thenThrow(new ConflictException("Ya existe una especie con el nombre 'perro'"));

        mvc.perform(post("/api/v1/species")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"perro\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Ya existe una especie con el nombre 'perro'"));
    }

    @Test
    void violacionDeIntegridadNoAnticipadaDevuelve409Generico() throws Exception {
        when(service.create(any())).thenThrow(new DataIntegrityViolationException("Duplicate entry"));

        mvc.perform(post("/api/v1/species")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Perro\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La operación entra en conflicto con datos existentes"));
    }

    @Test
    void actualiza() throws Exception {
        when(service.update(eq(2L), eq(new SpeciesRequest("Gato doméstico"))))
                .thenReturn(new SpeciesResponse(2L, "Gato doméstico", CREATED));

        mvc.perform(put("/api/v1/species/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Gato doméstico\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Gato doméstico"));
    }

    @Test
    void ordenarPorCampoInexistenteDevuelve400() throws Exception {
        when(service.findAll(any())).thenThrow(
                new PropertyReferenceException("foo", TypeInformation.of(Species.class), List.of()));

        mvc.perform(get("/api/v1/species").param("sort", "foo"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("No se puede ordenar por 'foo': el campo no existe"));
    }

    @Test
    void errorNoPrevistoDevuelve500ProblemDetailSinDetallesInternos() throws Exception {
        when(service.findById(1L)).thenThrow(new IllegalStateException("conexión perdida con 10.0.0.5"));

        mvc.perform(get("/api/v1/species/1"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Se ha producido un error interno"));
    }

    @Test
    void baseDeDatosNoDisponibleAlAbrirLaTransaccionDevuelve503SinDetallesInternos() throws Exception {
        when(service.findById(1L)).thenThrow(new CannotCreateTransactionException(
                "Could not open JPA EntityManager for transaction", new RuntimeException("jdbc:mysql://10.0.0.5")));

        mvc.perform(get("/api/v1/species/1"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("El servicio no está disponible temporalmente; inténtelo más tarde"));
    }

    @Test
    void conexionPerdidaDuranteLaOperacionDevuelve503() throws Exception {
        when(service.findById(1L)).thenThrow(new DataAccessResourceFailureException("Communications link failure"));

        mvc.perform(get("/api/v1/species/1"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("El servicio no está disponible temporalmente; inténtelo más tarde"));
    }

    @Test
    void idNoNumericoDevuelve400ProblemDetail() throws Exception {
        mvc.perform(get("/api/v1/species/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(service);
    }

    @Test
    void borraYDevuelve204() throws Exception {
        mvc.perform(delete("/api/v1/species/4"))
                .andExpect(status().isNoContent());

        verify(service).delete(4L);
    }

    @Test
    void borrarEspecieEnUsoDevuelve409() throws Exception {
        doThrow(new ConflictException("No se puede borrar la especie 'Perro': tiene 4 razas y 3 mascotas asociadas"))
                .when(service).delete(1L);

        mvc.perform(delete("/api/v1/species/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("No se puede borrar la especie 'Perro': tiene 4 razas y 3 mascotas asociadas"));
    }

    @Test
    void metodoNoPermitidoDevuelve405ProblemDetail() throws Exception {
        mvc.perform(patch("/api/v1/species/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\"}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(405));
    }

    private Pageable capturePageable() {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(service).findAll(captor.capture());
        return captor.getValue();
    }
}
