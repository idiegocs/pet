package com.dc.pet.controller;

import com.dc.pet.dto.BreedRequest;
import com.dc.pet.dto.BreedResponse;
import com.dc.pet.dto.NamedRef;
import com.dc.pet.entity.BreedSize;
import com.dc.pet.exception.ConflictException;
import com.dc.pet.exception.InvalidReferenceException;
import com.dc.pet.exception.NotFoundException;
import com.dc.pet.service.BreedService;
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

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test unitario de la capa HTTP de razas: el servicio está mockeado, no hay base de datos.
 */
@WebMvcTest(BreedController.class)
class BreedControllerTest {

    private static final BreedResponse BEAGLE = new BreedResponse(
            4L, new NamedRef(1L, "Perro"), "Beagle", BreedSize.MEDIUM, "Reino Unido",
            12, 15, "Curioso, gran olfato.", Instant.parse("2026-01-01T00:00:00Z"));

    private static final String VALID_BODY = """
            {"speciesId":1,"name":"Bulldog Francés","size":"SMALL","originCountry":"Francia",
             "lifeExpectancyMin":10,"lifeExpectancyMax":12,"description":"Compacto."}
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    BreedService service;

    @Test
    void listaConLaEspecieIncrustadaYPasaElFiltroYLaPaginacionAlServicio() throws Exception {
        when(service.findAll(eq(1L), any())).thenAnswer(inv ->
                new PageImpl<>(List.of(BEAGLE), inv.getArgument(1), 1));

        mvc.perform(get("/api/v1/breeds").param("speciesId", "1").param("size", "5").param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].species.id").value(1))
                .andExpect(jsonPath("$.content[0].species.name").value("Perro"))
                .andExpect(jsonPath("$.content[0].size").value("MEDIUM"))
                .andExpect(jsonPath("$.page.size").value(5));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).findAll(eq(1L), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(5);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by("name"));
    }

    @Test
    void sinFiltroPasaSpeciesIdNuloYLimitaLaPaginaA100() throws Exception {
        when(service.findAll(isNull(), any())).thenAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(1), 0));

        mvc.perform(get("/api/v1/breeds").param("size", "500"))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).findAll(isNull(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    void consultaUnaRazaConTodosSusCampos() throws Exception {
        when(service.findById(4L)).thenReturn(BEAGLE);

        mvc.perform(get("/api/v1/breeds/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Beagle"))
                .andExpect(jsonPath("$.originCountry").value("Reino Unido"))
                .andExpect(jsonPath("$.lifeExpectancyMin").value(12))
                .andExpect(jsonPath("$.lifeExpectancyMax").value(15))
                .andExpect(jsonPath("$.description").value("Curioso, gran olfato."))
                .andExpect(jsonPath("$.createdAt").value("2026-01-01T00:00:00Z"));
    }

    @Test
    void inexistenteDevuelve404() throws Exception {
        when(service.findById(99L)).thenThrow(new NotFoundException("raza", 99L));

        mvc.perform(get("/api/v1/breeds/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No existe raza con id 99"));
    }

    @Test
    void creaYDevuelve201ConLocation() throws Exception {
        when(service.create(any())).thenReturn(new BreedResponse(
                9L, new NamedRef(1L, "Perro"), "Bulldog Francés", BreedSize.SMALL, "Francia",
                10, 12, "Compacto.", Instant.parse("2026-01-01T00:00:00Z")));

        mvc.perform(post("/api/v1/breeds").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/breeds/9")))
                .andExpect(jsonPath("$.name").value("Bulldog Francés"));

        verify(service).create(new BreedRequest(1L, "Bulldog Francés", BreedSize.SMALL, "Francia",
                10, 12, "Compacto."));
    }

    @Test
    void crearSinEspecieDevuelve400ConElCampo() throws Exception {
        mvc.perform(post("/api/v1/breeds").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bulldog Francés\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("speciesId"));

        verifyNoInteractions(service);
    }

    @Test
    void actualizarSinEspecieEsValido() throws Exception {
        when(service.update(eq(4L), any())).thenReturn(BEAGLE);

        mvc.perform(put("/api/v1/breeds/4").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Beagle\",\"size\":\"MEDIUM\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void esperanzaDeVidaIncoherenteDevuelve400ConSuMensaje() throws Exception {
        mvc.perform(post("/api/v1/breeds").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"speciesId\":1,\"name\":\"X\",\"lifeExpectancyMin\":15,\"lifeExpectancyMax\":10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("lifeExpectancyRangeValid"))
                .andExpect(jsonPath("$.errors[0].message").value("la esperanza de vida mínima no puede superar a la máxima"));

        verifyNoInteractions(service);
    }

    @Test
    void tamanoInvalidoDevuelve400IndicandoElCampoYLosValoresPermitidos() throws Exception {
        mvc.perform(post("/api/v1/breeds").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"speciesId\":1,\"name\":\"X\",\"size\":\"HUGE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].field").value("size"))
                .andExpect(jsonPath("$.errors[0].message").value(containsString("TOY, SMALL, MEDIUM, LARGE, GIANT")));

        verifyNoInteractions(service);
    }

    @Test
    void textoEnCampoNumericoDevuelve400IndicandoElCampo() throws Exception {
        mvc.perform(post("/api/v1/breeds").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"speciesId\":1,\"name\":\"X\",\"lifeExpectancyMin\":\"diez\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("lifeExpectancyMin"))
                .andExpect(jsonPath("$.errors[0].message").value("valor no válido para este campo"));
    }

    @Test
    void jsonMalFormadoDevuelve400SinErrors() throws Exception {
        mvc.perform(post("/api/v1/breeds").contentType(MediaType.APPLICATION_JSON).content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El cuerpo de la petición no es válido"))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void especieInexistenteDevuelve400() throws Exception {
        when(service.create(any())).thenThrow(new InvalidReferenceException("No existe la especie con id 99"));

        mvc.perform(post("/api/v1/breeds").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("No existe la especie con id 99"));
    }

    @Test
    void cambiarDeEspecieDevuelve400() throws Exception {
        when(service.update(eq(4L), any())).thenThrow(new InvalidReferenceException("La especie de una raza no se puede cambiar"));

        mvc.perform(put("/api/v1/breeds/4").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La especie de una raza no se puede cambiar"));
    }

    @Test
    void nombreDuplicadoDevuelve409() throws Exception {
        when(service.create(any())).thenThrow(new ConflictException("Ya existe la raza 'beagle' en la especie 'Perro'"));

        mvc.perform(post("/api/v1/breeds").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict());
    }

    @Test
    void borraYDevuelve204() throws Exception {
        mvc.perform(delete("/api/v1/breeds/6"))
                .andExpect(status().isNoContent());

        verify(service).delete(6L);
    }

    @Test
    void borrarRazaConMascotasDevuelve409() throws Exception {
        doThrow(new ConflictException("No se puede borrar la raza 'Labrador Retriever': tiene 1 mascota asociada"))
                .when(service).delete(1L);

        mvc.perform(delete("/api/v1/breeds/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("No se puede borrar la raza 'Labrador Retriever': tiene 1 mascota asociada"));
    }
}
