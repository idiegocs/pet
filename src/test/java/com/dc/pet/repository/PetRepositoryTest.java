package com.dc.pet.repository;

import com.dc.pet.TestcontainersConfiguration;
import com.dc.pet.entity.Breed;
import com.dc.pet.entity.Pet;
import com.dc.pet.entity.Sex;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integración contra MySQL (Testcontainers) con los datos de ejemplo de db/init.
 * Especies con id fijo (Perro 1, Gato 2); razas y mascotas se buscan por nombre.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class PetRepositoryTest {

    private static final long PERRO = 1;
    private static final long GATO = 2;

    @Autowired
    PetRepository repository;

    @Autowired
    BreedRepository breedRepository;

    @Autowired
    SpeciesRepository speciesRepository;

    @Autowired
    EntityManager entityManager;

    private Pet pet(String name) {
        return repository.findAll().stream()
                .filter(p -> p.getName().equals(name))
                .findFirst().orElseThrow();
    }

    @Test
    void cuentaLasMascotasDeCadaEspecieYRaza() {
        assertThat(repository.countBySpeciesId(PERRO)).isEqualTo(3);
        assertThat(repository.countBySpeciesId(GATO)).isEqualTo(1);
        assertThat(repository.countByBreedId(breed("Labrador Retriever").getId())).isEqualTo(1);
        assertThat(repository.countByBreedId(breed("Persa").getId())).isZero();
    }

    private Breed breed(String name) {
        return breedRepository.findAll().stream()
                .filter(b -> b.getName().equals(name))
                .findFirst().orElseThrow();
    }

    private List<String> search(Long speciesId, Long breedId, String name) {
        return repository.findAll(PetRepository.matching(speciesId, breedId, name), PageRequest.of(0, 20, Sort.by("name")))
                .map(Pet::getName).getContent();
    }

    @Test
    void leeUnaMascotaConSuEspecieRazaYDatos() {
        Pet toby = repository.findById(pet("Toby").getId()).orElseThrow();

        assertThat(toby.getSpecies().getName()).isEqualTo("Perro");
        assertThat(toby.getBreed().getName()).isEqualTo("Labrador Retriever");
        assertThat(toby.getSex()).isEqualTo(Sex.MALE);
        assertThat(toby.getBirthDate()).isEqualTo(LocalDate.of(2020, 4, 15));
        assertThat(toby.getWeightKg()).isEqualByComparingTo("31.50");
        assertThat(toby.getMicrochip()).isEqualTo("941000024680135");
        assertThat(toby.isSterilized()).isTrue();
        assertThat(toby.getCreatedAt()).isNotNull();
        assertThat(toby.getUpdatedAt()).isNotNull();
    }

    @Test
    void leeUnaMascotaMestizaSinRaza() {
        Pet canela = pet("Canela");

        assertThat(canela.getBreed()).isNull();
        assertThat(canela.getSpecies().getName()).isEqualTo("Perro");
    }

    @Test
    void filtraPorEspecie() {
        assertThat(search(PERRO, null, null)).containsExactly("Canela", "Rocky", "Toby");
    }

    @Test
    void filtraPorRaza() {
        assertThat(search(null, breed("Siamés").getId(), null)).containsExactly("Luna");
    }

    @Test
    void buscaPorNombreParcialSinDistinguirMayusculasNiAcentos() {
        assertThat(search(null, null, "LU")).containsExactly("Luna");
        assertThat(search(null, null, "NÚ")).containsExactly("Nube");
        assertThat(search(null, null, "o")).containsExactly("Rocky", "Toby");
    }

    @Test
    void losComodinesDeLikeSeBuscanComoTexto() {
        assertThat(search(null, null, "%")).isEmpty();
        assertThat(search(null, null, "_")).isEmpty();
    }

    @Test
    void combinaFiltrosYSinResultadosDevuelveVacio() {
        assertThat(search(GATO, breed("Beagle").getId(), null)).isEmpty();
        assertThat(search(PERRO, null, "to")).containsExactly("Toby");
    }

    @Test
    void sinFiltrosDevuelveTodas() {
        assertThat(search(null, null, null)).hasSize(5);
        assertThat(search(null, null, "  ")).hasSize(5);
    }

    @Test
    void detectaMicrochipDuplicadoExcluyendoLaPropiaMascota() {
        Pet toby = pet("Toby");

        assertThat(repository.existsByMicrochip("941000024680135")).isTrue();
        assertThat(repository.existsByMicrochip("000000000000000")).isFalse();
        assertThat(repository.existsByMicrochipAndIdNot("941000024680135", toby.getId())).isFalse();
        assertThat(repository.existsByMicrochipAndIdNot("941000024680135", pet("Luna").getId())).isTrue();
    }

    @Test
    void guardaUnaMascotaConValoresPorDefectoYFechasDeMySQL() {
        Pet kira = new Pet("Kira", speciesRepository.findById(PERRO).orElseThrow());
        kira.setBreed(breed("Beagle"));
        kira.setWeightKg(new BigDecimal("12.30"));

        Pet saved = repository.saveAndFlush(kira);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getSex()).isEqualTo(Sex.UNKNOWN);
        assertThat(saved.isSterilized()).isFalse();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
    }

    @Test
    void alActualizarReleeUpdatedAt() {
        Pet toby = pet("Toby");
        toby.setColor("Dorado oscuro");

        repository.saveAndFlush(toby);
        entityManager.clear();

        Pet reloaded = repository.findById(toby.getId()).orElseThrow();
        assertThat(reloaded.getColor()).isEqualTo("Dorado oscuro");
        assertThat(reloaded.getUpdatedAt()).isNotNull();
    }
}
