package com.dc.pet.service;

import com.dc.pet.dto.SpeciesRequest;
import com.dc.pet.dto.SpeciesResponse;
import com.dc.pet.entity.Species;
import com.dc.pet.exception.ConflictException;
import com.dc.pet.exception.NotFoundException;
import com.dc.pet.repository.BreedRepository;
import com.dc.pet.repository.PetRepository;
import com.dc.pet.repository.SpeciesRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Test unitario: los repositorios están mockeados, no hay Spring ni base de datos.
 */
@ExtendWith(MockitoExtension.class)
class SpeciesServiceTest {

    @Mock
    SpeciesRepository repository;

    @Mock
    BreedRepository breedRepository;

    @Mock
    PetRepository petRepository;

    @InjectMocks
    SpeciesService service;

    private static Species species(Long id, String name) {
        Species species = new Species(name);
        species.setId(id);
        species.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
        return species;
    }

    @Nested
    class Consultar {

        @Test
        void listaPaginadoYConvierteADto() {
            Pageable pageable = PageRequest.of(0, 20);
            when(repository.findAll(pageable)).thenReturn(new PageImpl<>(List.of(species(1L, "Perro")), pageable, 1));

            Page<SpeciesResponse> page = service.findAll(pageable);

            assertThat(page.getTotalElements()).isEqualTo(1);
            assertThat(page.getContent()).containsExactly(
                    new SpeciesResponse(1L, "Perro", Instant.parse("2026-01-01T00:00:00Z")));
        }

        @Test
        void devuelveLaEspecieSiExiste() {
            when(repository.findById(1L)).thenReturn(Optional.of(species(1L, "Perro")));

            assertThat(service.findById(1L).name()).isEqualTo("Perro");
        }

        @Test
        void idInexistenteLanzaNotFound() {
            when(repository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.findById(99L))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessage("No existe especie con id 99");
        }
    }

    @Nested
    class Crear {

        @Test
        void guardaLaEspecieConElNombreSinEspacios() {
            when(repository.existsByName("Hurón")).thenReturn(false);
            when(repository.save(any(Species.class))).thenAnswer(inv -> {
                Species saved = inv.getArgument(0);
                saved.setId(4L);
                return saved;
            });

            SpeciesResponse created = service.create(new SpeciesRequest("  Hurón "));

            assertThat(created.id()).isEqualTo(4L);
            assertThat(created.name()).isEqualTo("Hurón");
        }

        @Test
        void nombreDuplicadoLanzaConflictSinGuardar() {
            when(repository.existsByName("perro")).thenReturn(true);

            assertThatThrownBy(() -> service.create(new SpeciesRequest("perro")))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("Ya existe una especie con el nombre 'perro'");
            verify(repository, never()).save(any());
        }
    }

    @Nested
    class Actualizar {

        @Test
        void renombraLaEspecie() {
            Species gato = species(2L, "Gato");
            when(repository.findById(2L)).thenReturn(Optional.of(gato));
            when(repository.existsByNameAndIdNot("Gato doméstico", 2L)).thenReturn(false);

            SpeciesResponse updated = service.update(2L, new SpeciesRequest("Gato doméstico"));

            assertThat(updated.name()).isEqualTo("Gato doméstico");
            assertThat(gato.getName()).isEqualTo("Gato doméstico");
        }

        @Test
        void mantenerSuPropioNombreNoEsDuplicado() {
            when(repository.findById(1L)).thenReturn(Optional.of(species(1L, "Perro")));
            when(repository.existsByNameAndIdNot("Perro", 1L)).thenReturn(false);

            assertThat(service.update(1L, new SpeciesRequest("Perro")).name()).isEqualTo("Perro");
        }

        @Test
        void nombreDeOtraEspecieLanzaConflictSinCambiarNada() {
            Species perro = species(1L, "Perro");
            when(repository.findById(1L)).thenReturn(Optional.of(perro));
            when(repository.existsByNameAndIdNot("gato", 1L)).thenReturn(true);

            assertThatThrownBy(() -> service.update(1L, new SpeciesRequest("gato")))
                    .isInstanceOf(ConflictException.class);
            assertThat(perro.getName()).isEqualTo("Perro");
        }

        @Test
        void idInexistenteLanzaNotFound() {
            when(repository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(99L, new SpeciesRequest("X")))
                    .isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    class Eliminar {

        @Test
        void borraSiNoTieneDependientes() {
            Species huron = species(4L, "Hurón");
            when(repository.findById(4L)).thenReturn(Optional.of(huron));
            when(breedRepository.countBySpeciesId(4L)).thenReturn(0L);
            when(petRepository.countBySpeciesId(4L)).thenReturn(0L);

            service.delete(4L);

            verify(repository).delete(huron);
        }

        @Test
        void conRazasYMascotasLanzaConflictConLosRecuentos() {
            when(repository.findById(1L)).thenReturn(Optional.of(species(1L, "Perro")));
            when(breedRepository.countBySpeciesId(1L)).thenReturn(4L);
            when(petRepository.countBySpeciesId(1L)).thenReturn(3L);

            assertThatThrownBy(() -> service.delete(1L))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("No se puede borrar la especie 'Perro': tiene 4 razas y 3 mascotas asociadas");
            verify(repository, never()).delete(any());
        }

        @Test
        void soloConMascotasTambienLanzaConflict() {
            when(repository.findById(5L)).thenReturn(Optional.of(species(5L, "Hámster")));
            when(breedRepository.countBySpeciesId(5L)).thenReturn(0L);
            when(petRepository.countBySpeciesId(5L)).thenReturn(1L);

            assertThatThrownBy(() -> service.delete(5L))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("No se puede borrar la especie 'Hámster': tiene 0 razas y 1 mascota asociadas");
            verify(repository, never()).delete(any());
        }

        @Test
        void conUnaRazaYUnaMascotaElMensajeVaEnSingular() {
            when(repository.findById(4L)).thenReturn(Optional.of(species(4L, "Hurón")));
            when(breedRepository.countBySpeciesId(4L)).thenReturn(1L);
            when(petRepository.countBySpeciesId(4L)).thenReturn(1L);

            assertThatThrownBy(() -> service.delete(4L))
                    .hasMessage("No se puede borrar la especie 'Hurón': tiene 1 raza y 1 mascota asociadas");
        }

        @Test
        void idInexistenteLanzaNotFound() {
            when(repository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(NotFoundException.class);
            verify(repository, never()).delete(any());
        }
    }
}
