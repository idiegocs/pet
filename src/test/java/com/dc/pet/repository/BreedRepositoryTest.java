package com.dc.pet.repository;

import com.dc.pet.TestcontainersConfiguration;
import com.dc.pet.entity.Breed;
import com.dc.pet.entity.BreedSize;
import com.dc.pet.entity.Species;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integración contra MySQL (Testcontainers) con los datos de ejemplo de db/init:
 * Perro (id 1), Gato (id 2), Conejo (id 3).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class BreedRepositoryTest {

    private static final long PERRO = 1;
    private static final long GATO = 2;

    @Autowired
    BreedRepository repository;

    @Autowired
    SpeciesRepository speciesRepository;

    private Breed findByName(String name) {
        return repository.findAll().stream()
                .filter(b -> b.getName().equals(name))
                .findFirst().orElseThrow();
    }

    @Test
    void leeUnaRazaConSuTamanoEspecieYDatosDescriptivos() {
        Breed beagle = repository.findById(findByName("Beagle").getId()).orElseThrow();

        assertThat(beagle.getSize()).isEqualTo(BreedSize.MEDIUM);
        assertThat(beagle.getSpecies().getName()).isEqualTo("Perro");
        assertThat(beagle.getOriginCountry()).isEqualTo("Reino Unido");
        assertThat(beagle.getLifeExpectancyMin()).isEqualTo(12);
        assertThat(beagle.getLifeExpectancyMax()).isEqualTo(15);
        assertThat(beagle.getDescription()).isEqualTo("Curioso, gran olfato.");
        assertThat(beagle.getCreatedAt()).isNotNull();
    }

    @Test
    void filtraLasRazasDeUnaEspecie() {
        Page<Breed> gatos = repository.findAll(BreedRepository.ofSpecies(GATO),
                PageRequest.of(0, 20, Sort.by("name")));

        assertThat(gatos.getContent())
                .extracting(Breed::getName)
                .containsExactly("Maine Coon", "Persa", "Siamés");
        assertThat(gatos.getContent()).allSatisfy(b -> assertThat(b.getSpecies().getName()).isEqualTo("Gato"));
    }

    @Test
    void sinFiltroDevuelveTodasLasRazas() {
        assertThat(repository.findAll(BreedRepository.ofSpecies(null), PageRequest.of(0, 20)).getTotalElements())
                .isEqualTo(8);
    }

    @Test
    void detectaNombreDuplicadoSoloDentroDeLaMismaEspecie() {
        assertThat(repository.existsBySpeciesIdAndName(PERRO, "beagle")).isTrue();
        assertThat(repository.existsBySpeciesIdAndName(PERRO, "SIAMES")).isFalse();
        assertThat(repository.existsBySpeciesIdAndName(GATO, "siames")).isTrue();
    }

    @Test
    void alRenombrarNoCuentaSuPropioNombreComoDuplicado() {
        Breed beagle = findByName("Beagle");

        assertThat(repository.existsBySpeciesIdAndNameAndIdNot(PERRO, "Beagle", beagle.getId())).isFalse();
        assertThat(repository.existsBySpeciesIdAndNameAndIdNot(PERRO, "chihuahua", beagle.getId())).isTrue();
    }

    @Test
    void cuentaLasRazasDeCadaEspecie() {
        Species huron = speciesRepository.saveAndFlush(new Species("Hurón"));

        assertThat(repository.countBySpeciesId(PERRO)).isEqualTo(4);
        assertThat(repository.countBySpeciesId(GATO)).isEqualTo(3);
        assertThat(repository.countBySpeciesId(huron.getId())).isZero();
    }

    @Test
    void guardaUnaRazaConTodosSusCampos() {
        Species perro = speciesRepository.findById(PERRO).orElseThrow();
        Breed bulldog = new Breed(perro, "Bulldog Francés");
        bulldog.setSize(BreedSize.SMALL);
        bulldog.setOriginCountry("Francia");
        bulldog.setLifeExpectancyMin(10);
        bulldog.setLifeExpectancyMax(12);
        bulldog.setDescription("Compacto y juguetón.");

        Breed saved = repository.saveAndFlush(bulldog);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(repository.existsBySpeciesIdAndName(PERRO, "bulldog frances")).isTrue();
    }
}
