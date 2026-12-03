package com.dc.pet.service;

import com.dc.pet.dto.NamedRef;
import com.dc.pet.dto.PetRequest;
import com.dc.pet.dto.PetResponse;
import com.dc.pet.entity.Breed;
import com.dc.pet.entity.Pet;
import com.dc.pet.entity.Sex;
import com.dc.pet.entity.Species;
import com.dc.pet.exception.ConflictException;
import com.dc.pet.exception.InvalidReferenceException;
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
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Test unitario: repositorios mockeados, sin Spring ni base de datos.
 */
@ExtendWith(MockitoExtension.class)
class PetServiceTest {

    @Mock
    PetRepository petRepository;

    @Mock
    SpeciesRepository speciesRepository;

    @Mock
    BreedRepository breedRepository;

    @InjectMocks
    PetService service;

    private static final Species PERRO = species(1L, "Perro");
    private static final Species GATO = species(2L, "Gato");
    private static final Breed LABRADOR = breed(5L, PERRO, "Labrador Retriever");

    private static Species species(Long id, String name) {
        Species species = new Species(name);
        species.setId(id);
        return species;
    }

    private static Breed breed(Long id, Species species, String name) {
        Breed breed = new Breed(species, name);
        breed.setId(id);
        return breed;
    }

    private static Pet toby() {
        Pet toby = new Pet("Toby", PERRO);
        toby.setId(1L);
        toby.setBreed(LABRADOR);
        toby.setSex(Sex.MALE);
        toby.setMicrochip("941000024680135");
        toby.setSterilized(true);
        return toby;
    }

    /** Solo los obligatorios: el resto a null. */
    private static PetRequest minimal(String name, Long speciesId, Long breedId) {
        return new PetRequest(name, speciesId, breedId, null, null, null, null, null, null, null);
    }

    private static PetRequest withMicrochip(String microchip) {
        return new PetRequest("Kira", 1L, null, null, null, null, null, microchip, null, null);
    }

    private void savesReturningId(long id) {
        when(petRepository.save(any(Pet.class))).thenAnswer(inv -> {
            Pet saved = inv.getArgument(0);
            saved.setId(id);
            return saved;
        });
    }

    @Nested
    class Consultar {

        @Test
        @SuppressWarnings("unchecked")
        void listaConEspecieYRazaIncrustadas() {
            Pageable pageable = PageRequest.of(0, 20);
            when(petRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(new PageImpl<>(List.of(toby()), pageable, 1));

            Page<PetResponse> page = service.findAll(1L, null, "to", pageable);

            assertThat(page.getContent()).singleElement().satisfies(p -> {
                assertThat(p.species()).isEqualTo(new NamedRef(1L, "Perro"));
                assertThat(p.breed()).isEqualTo(new NamedRef(5L, "Labrador Retriever"));
            });
        }

        @Test
        void mascotaMestizaTieneRazaNula() {
            Pet canela = new Pet("Canela", PERRO);
            canela.setId(5L);
            when(petRepository.findById(5L)).thenReturn(Optional.of(canela));

            assertThat(service.findById(5L).breed()).isNull();
        }

        @Test
        void idInexistenteLanzaNotFound() {
            when(petRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.findById(99L))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessage("No existe mascota con id 99");
        }
    }

    @Nested
    class Crear {

        @Test
        void aplicaLosValoresPorDefectoDeSexoYEsterilizado() {
            when(speciesRepository.findById(1L)).thenReturn(Optional.of(PERRO));
            when(breedRepository.findById(5L)).thenReturn(Optional.of(LABRADOR));
            savesReturningId(9L);

            PetResponse created = service.create(minimal(" Kira ", 1L, 5L));

            assertThat(created.id()).isEqualTo(9L);
            assertThat(created.name()).isEqualTo("Kira");
            assertThat(created.breed()).isEqualTo(new NamedRef(5L, "Labrador Retriever"));
            assertThat(created.sex()).isEqualTo(Sex.UNKNOWN);
            assertThat(created.sterilized()).isFalse();
            verify(petRepository, never()).existsByMicrochip(anyString());
        }

        @Test
        void guardaTodosLosCamposIndicados() {
            when(speciesRepository.findById(2L)).thenReturn(Optional.of(GATO));
            savesReturningId(9L);

            PetResponse created = service.create(new PetRequest("Misu", 2L, null, Sex.FEMALE,
                    LocalDate.of(2023, 1, 1), "Gris", new BigDecimal("3.20"), " 123 ", true, "Tímida"));

            assertThat(created.breed()).isNull();
            assertThat(created.sex()).isEqualTo(Sex.FEMALE);
            assertThat(created.birthDate()).isEqualTo(LocalDate.of(2023, 1, 1));
            assertThat(created.color()).isEqualTo("Gris");
            assertThat(created.weightKg()).isEqualByComparingTo("3.20");
            assertThat(created.microchip()).isEqualTo("123");
            assertThat(created.sterilized()).isTrue();
            assertThat(created.notes()).isEqualTo("Tímida");
        }

        @Test
        void microchipEnBlancoSeGuardaComoNulo() {
            when(speciesRepository.findById(1L)).thenReturn(Optional.of(PERRO));
            savesReturningId(9L);

            assertThat(service.create(withMicrochip("  ")).microchip()).isNull();
            verify(petRepository, never()).existsByMicrochip(anyString());
        }

        @Test
        void especieInexistenteLanzaReferenciaInvalida() {
            when(speciesRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.create(minimal("Kira", 99L, null)))
                    .isInstanceOf(InvalidReferenceException.class)
                    .hasMessage("No existe la especie con id 99");
            verify(petRepository, never()).save(any());
        }

        @Test
        void razaInexistenteLanzaReferenciaInvalida() {
            when(speciesRepository.findById(1L)).thenReturn(Optional.of(PERRO));
            when(breedRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.create(minimal("Kira", 1L, 99L)))
                    .isInstanceOf(InvalidReferenceException.class)
                    .hasMessage("No existe la raza con id 99");
        }

        @Test
        void razaDeOtraEspecieLanzaReferenciaInvalida() {
            when(speciesRepository.findById(2L)).thenReturn(Optional.of(GATO));
            when(breedRepository.findById(5L)).thenReturn(Optional.of(LABRADOR));

            assertThatThrownBy(() -> service.create(minimal("Kira", 2L, 5L)))
                    .isInstanceOf(InvalidReferenceException.class)
                    .hasMessage("La raza 'Labrador Retriever' no pertenece a la especie 'Gato'");
            verify(petRepository, never()).save(any());
        }

        @Test
        void microchipDuplicadoLanzaConflictSinGuardar() {
            when(speciesRepository.findById(1L)).thenReturn(Optional.of(PERRO));
            when(petRepository.existsByMicrochip("941000024680135")).thenReturn(true);

            assertThatThrownBy(() -> service.create(withMicrochip("941000024680135")))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("El microchip '941000024680135' ya está registrado en otra mascota");
            verify(petRepository, never()).save(any());
        }
    }

    @Nested
    class Actualizar {

        @Test
        void puedeCambiarDeEspecie() {
            Pet toby = toby();
            when(petRepository.findById(1L)).thenReturn(Optional.of(toby));
            when(speciesRepository.findById(2L)).thenReturn(Optional.of(GATO));

            PetResponse updated = service.update(1L, minimal("Toby", 2L, null));

            assertThat(updated.species()).isEqualTo(new NamedRef(2L, "Gato"));
            verify(petRepository).flush();
        }

        @Test
        void sinRazaLaDejaANullYLosOmitidosVuelvenASuValorPorDefecto() {
            Pet toby = toby();
            when(petRepository.findById(1L)).thenReturn(Optional.of(toby));
            when(speciesRepository.findById(1L)).thenReturn(Optional.of(PERRO));

            PetResponse updated = service.update(1L, minimal("Toby", 1L, null));

            assertThat(updated.breed()).isNull();
            assertThat(updated.sex()).isEqualTo(Sex.UNKNOWN);
            assertThat(updated.sterilized()).isFalse();
            assertThat(updated.microchip()).isNull();
        }

        @Test
        void conservarSuPropioMicrochipFunciona() {
            when(petRepository.findById(1L)).thenReturn(Optional.of(toby()));
            when(speciesRepository.findById(1L)).thenReturn(Optional.of(PERRO));
            when(petRepository.existsByMicrochipAndIdNot("941000024680135", 1L)).thenReturn(false);

            PetResponse updated = service.update(1L, new PetRequest("Toby", 1L, null, Sex.MALE,
                    null, null, null, "941000024680135", true, null));

            assertThat(updated.microchip()).isEqualTo("941000024680135");
        }

        @Test
        void microchipDeOtraMascotaLanzaConflictSinModificarNada() {
            Pet toby = toby();
            when(petRepository.findById(1L)).thenReturn(Optional.of(toby));
            when(speciesRepository.findById(1L)).thenReturn(Optional.of(PERRO));
            when(petRepository.existsByMicrochipAndIdNot("111", 1L)).thenReturn(true);

            assertThatThrownBy(() -> service.update(1L, new PetRequest("Otro", 1L, null, null,
                    null, null, null, "111", null, null)))
                    .isInstanceOf(ConflictException.class);
            assertThat(toby.getName()).isEqualTo("Toby");
            assertThat(toby.getMicrochip()).isEqualTo("941000024680135");
        }

        @Test
        void razaDeOtraEspecieLanzaReferenciaInvalidaSinModificarNada() {
            Pet toby = toby();
            when(petRepository.findById(1L)).thenReturn(Optional.of(toby));
            when(speciesRepository.findById(2L)).thenReturn(Optional.of(GATO));
            when(breedRepository.findById(5L)).thenReturn(Optional.of(LABRADOR));

            assertThatThrownBy(() -> service.update(1L, minimal("Toby", 2L, 5L)))
                    .isInstanceOf(InvalidReferenceException.class);
            assertThat(toby.getSpecies()).isSameAs(PERRO);
        }

        @Test
        void idInexistenteLanzaNotFound() {
            when(petRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(99L, minimal("X", 1L, null)))
                    .isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    class Eliminar {

        @Test
        void borraLaMascota() {
            Pet toby = toby();
            when(petRepository.findById(1L)).thenReturn(Optional.of(toby));

            service.delete(1L);

            verify(petRepository).delete(toby);
        }

        @Test
        void idInexistenteLanzaNotFound() {
            when(petRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(NotFoundException.class);
            verify(petRepository, never()).delete(any(Pet.class));
        }
    }
}
