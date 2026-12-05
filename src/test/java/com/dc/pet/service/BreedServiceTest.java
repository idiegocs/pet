package com.dc.pet.service;

import com.dc.pet.dto.BreedRequest;
import com.dc.pet.dto.BreedResponse;
import com.dc.pet.dto.NamedRef;
import com.dc.pet.entity.Breed;
import com.dc.pet.entity.BreedSize;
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

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Test unitario: repositorios mockeados, sin Spring ni base de datos.
 */
@ExtendWith(MockitoExtension.class)
class BreedServiceTest {

    @Mock
    BreedRepository breedRepository;

    @Mock
    SpeciesRepository speciesRepository;

    @Mock
    PetRepository petRepository;

    @InjectMocks
    BreedService service;

    private static final Species PERRO = species(1L, "Perro");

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

    private static BreedRequest request(Long speciesId, String name) {
        return new BreedRequest(speciesId, name, BreedSize.SMALL, "Francia", 10, 12, "Compacto.");
    }

    @Nested
    class Consultar {

        @Test
        @SuppressWarnings("unchecked")
        void listaConvirtiendoADtoConLaEspecieIncrustada() {
            Pageable pageable = PageRequest.of(0, 20);
            when(breedRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(new PageImpl<>(List.of(breed(4L, PERRO, "Beagle")), pageable, 1));

            Page<BreedResponse> page = service.findAll(1L, pageable);

            assertThat(page.getContent()).singleElement().satisfies(b -> {
                assertThat(b.name()).isEqualTo("Beagle");
                assertThat(b.species()).isEqualTo(new NamedRef(1L, "Perro"));
            });
        }

        @Test
        void idInexistenteLanzaNotFound() {
            when(breedRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.findById(99L))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessage("No existe raza con id 99");
        }
    }

    @Nested
    class Crear {

        @Test
        void guardaLaRazaConTodosSusCampos() {
            when(speciesRepository.findById(1L)).thenReturn(Optional.of(PERRO));
            when(breedRepository.existsBySpeciesIdAndName(1L, "Bulldog Francés")).thenReturn(false);
            when(breedRepository.save(any(Breed.class))).thenAnswer(inv -> {
                Breed saved = inv.getArgument(0);
                saved.setId(9L);
                return saved;
            });

            BreedResponse created = service.create(request(1L, " Bulldog Francés "));

            assertThat(created.id()).isEqualTo(9L);
            assertThat(created.name()).isEqualTo("Bulldog Francés");
            assertThat(created.species()).isEqualTo(new NamedRef(1L, "Perro"));
            assertThat(created.size()).isEqualTo(BreedSize.SMALL);
            assertThat(created.originCountry()).isEqualTo("Francia");
            assertThat(created.lifeExpectancyMin()).isEqualTo(10);
            assertThat(created.lifeExpectancyMax()).isEqualTo(12);
            assertThat(created.description()).isEqualTo("Compacto.");
        }

        @Test
        void especieInexistenteLanzaReferenciaInvalida() {
            when(speciesRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.create(request(99L, "X")))
                    .isInstanceOf(InvalidReferenceException.class)
                    .hasMessage("No existe la especie con id 99");
            verify(breedRepository, never()).save(any());
        }

        @Test
        void nombreDuplicadoEnLaEspecieLanzaConflictSinGuardar() {
            when(speciesRepository.findById(1L)).thenReturn(Optional.of(PERRO));
            when(breedRepository.existsBySpeciesIdAndName(1L, "beagle")).thenReturn(true);

            assertThatThrownBy(() -> service.create(request(1L, "beagle")))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("Ya existe la raza 'beagle' en la especie 'Perro'");
            verify(breedRepository, never()).save(any());
        }
    }

    @Nested
    class Actualizar {

        @Test
        void reemplazaLosDatosYLosOmitidosQuedanANull() {
            Breed beagle = breed(4L, PERRO, "Beagle");
            beagle.setOriginCountry("Reino Unido");
            beagle.setDescription("Curioso.");
            when(breedRepository.findById(4L)).thenReturn(Optional.of(beagle));
            when(breedRepository.existsBySpeciesIdAndNameAndIdNot(1L, "Beagle Harrier", 4L)).thenReturn(false);

            BreedResponse updated = service.update(4L,
                    new BreedRequest(null, "Beagle Harrier", BreedSize.MEDIUM, null, null, null, null));

            assertThat(updated.name()).isEqualTo("Beagle Harrier");
            assertThat(updated.size()).isEqualTo(BreedSize.MEDIUM);
            assertThat(updated.originCountry()).isNull();
            assertThat(updated.description()).isNull();
        }

        @Test
        void enviarLaMismaEspecieFunciona() {
            when(breedRepository.findById(4L)).thenReturn(Optional.of(breed(4L, PERRO, "Beagle")));
            when(breedRepository.existsBySpeciesIdAndNameAndIdNot(1L, "Beagle", 4L)).thenReturn(false);

            assertThat(service.update(4L, request(1L, "Beagle")).species().id()).isEqualTo(1L);
        }

        @Test
        void cambiarDeEspecieLanzaReferenciaInvalidaSinModificarNada() {
            Breed beagle = breed(4L, PERRO, "Beagle");
            when(breedRepository.findById(4L)).thenReturn(Optional.of(beagle));

            assertThatThrownBy(() -> service.update(4L, request(2L, "Beagle gatuno")))
                    .isInstanceOf(InvalidReferenceException.class)
                    .hasMessage("La especie de una raza no se puede cambiar");
            assertThat(beagle.getName()).isEqualTo("Beagle");
            assertThat(beagle.getSpecies()).isSameAs(PERRO);
        }

        @Test
        void nombreDeOtraRazaDeLaEspecieLanzaConflict() {
            Breed beagle = breed(4L, PERRO, "Beagle");
            when(breedRepository.findById(4L)).thenReturn(Optional.of(beagle));
            when(breedRepository.existsBySpeciesIdAndNameAndIdNot(1L, "chihuahua", 4L)).thenReturn(true);

            assertThatThrownBy(() -> service.update(4L, request(null, "chihuahua")))
                    .isInstanceOf(ConflictException.class);
            assertThat(beagle.getName()).isEqualTo("Beagle");
        }

        @Test
        void idInexistenteLanzaNotFound() {
            when(breedRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(99L, request(1L, "X")))
                    .isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    class Eliminar {

        @Test
        void borraSiNingunaMascotaLaUsa() {
            Breed persa = breed(6L, species(2L, "Gato"), "Persa");
            when(breedRepository.findById(6L)).thenReturn(Optional.of(persa));
            when(petRepository.countByBreedId(6L)).thenReturn(0L);

            service.delete(6L);

            verify(breedRepository).delete(persa);
        }

        @Test
        void conUnaMascotaLanzaConflictEnSingular() {
            when(breedRepository.findById(1L)).thenReturn(Optional.of(breed(1L, PERRO, "Labrador Retriever")));
            when(petRepository.countByBreedId(1L)).thenReturn(1L);

            assertThatThrownBy(() -> service.delete(1L))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("No se puede borrar la raza 'Labrador Retriever': tiene 1 mascota asociada");
            verify(breedRepository, never()).delete(any(Breed.class));
        }

        @Test
        void conVariasMascotasLanzaConflictEnPlural() {
            when(breedRepository.findById(1L)).thenReturn(Optional.of(breed(1L, PERRO, "Labrador Retriever")));
            when(petRepository.countByBreedId(1L)).thenReturn(3L);

            assertThatThrownBy(() -> service.delete(1L))
                    .hasMessage("No se puede borrar la raza 'Labrador Retriever': tiene 3 mascotas asociadas");
        }

        @Test
        void idInexistenteLanzaNotFound() {
            when(breedRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(NotFoundException.class);
            verify(breedRepository, never()).delete(any(Breed.class));
        }
    }
}
