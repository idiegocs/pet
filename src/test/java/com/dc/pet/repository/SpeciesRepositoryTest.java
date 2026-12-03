package com.dc.pet.repository;

import com.dc.pet.TestcontainersConfiguration;
import com.dc.pet.entity.Species;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class SpeciesRepositoryTest {

    @Autowired
    SpeciesRepository repository;

    @Test
    void leeLasEspeciesDeLosDatosDeEjemplo() {
        assertThat(repository.findAll(Sort.by("name")))
                .extracting(Species::getName)
                .containsExactly("Conejo", "Gato", "Perro");
    }

    @Test
    void detectaNombreDuplicadoSinDistinguirMayusculasNiAcentos() {
        assertThat(repository.existsByName("perro")).isTrue();
        assertThat(repository.existsByName("GATO")).isTrue();
        assertThat(repository.existsByName("Hurón")).isFalse();
    }

    @Test
    void alRenombrarNoCuentaSuPropioNombreComoDuplicado() {
        Species perro = repository.findAll().stream()
                .filter(s -> s.getName().equals("Perro"))
                .findFirst().orElseThrow();

        assertThat(repository.existsByNameAndIdNot("perro", perro.getId())).isFalse();
        assertThat(repository.existsByNameAndIdNot("gato", perro.getId())).isTrue();
    }

    @Test
    void cuentaLasRazasYMascotasDeCadaEspecie() {
        Species perro = findByName("Perro");
        Species conejo = findByName("Conejo");
        Species huron = repository.saveAndFlush(new Species("Hurón"));

        assertThat(repository.countBreeds(perro.getId())).isEqualTo(4);
        assertThat(repository.countPets(perro.getId())).isEqualTo(3);
        assertThat(repository.countBreeds(conejo.getId())).isEqualTo(1);
        assertThat(repository.countPets(conejo.getId())).isEqualTo(1);
        assertThat(repository.countBreeds(huron.getId())).isZero();
        assertThat(repository.countPets(huron.getId())).isZero();
    }

    private Species findByName(String name) {
        return repository.findAll().stream()
                .filter(s -> s.getName().equals(name))
                .findFirst().orElseThrow();
    }

    @Test
    void alGuardarRellenaIdYFechaDeCreacionDesdeMySQL() {
        Species huron = repository.saveAndFlush(new Species("Hurón"));

        assertThat(huron.getId()).isNotNull();
        assertThat(huron.getCreatedAt()).isNotNull();
    }

    /** MySQL corre en Europe/Madrid y la JVM en otra zona: el instante leído debe ser el real. */
    @Test
    void laFechaDeCreacionEsElInstanteReal() {
        Instant before = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Species huron = repository.saveAndFlush(new Species("Hurón"));
        Instant after = Instant.now();

        assertThat(huron.getCreatedAt()).isBetween(before.minusSeconds(1), after.plusSeconds(1));
    }
}
