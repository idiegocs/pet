package com.dc.pet.repository;

import com.dc.pet.entity.Breed;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Acceso a datos de razas.
 * <p>
 * Las comprobaciones de nombre se resuelven en MySQL con la collation de la
 * columna (ignora mayúsculas y acentos), igual que el índice único
 * uk_breed_species_name (species_id, name).
 */
public interface BreedRepository extends JpaRepository<Breed, Long>, JpaSpecificationExecutor<Breed> {

    /** Carga la especie en la misma consulta, para no hacer una consulta extra por raza. */
    @Override
    @EntityGraph(attributePaths = "species")
    Page<Breed> findAll(Specification<Breed> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = "species")
    Optional<Breed> findById(Long id);

    /** ¿Existe ya en la especie una raza con ese nombre? (para altas) */
    boolean existsBySpeciesIdAndName(Long speciesId, String name);

    /** ¿Existe en la especie otra raza, distinta de {@code id}, con ese nombre? (para renombrar) */
    boolean existsBySpeciesIdAndNameAndIdNot(Long speciesId, String name, Long id);

    /** Número de mascotas con esta raza. SQL nativo: la entidad Pet se añade más adelante. */
    @Query(value = "SELECT COUNT(*) FROM pet WHERE breed_id = :breedId", nativeQuery = true)
    long countPets(@Param("breedId") Long breedId);

    /** Filtro opcional por especie: sin {@code speciesId} no restringe nada. */
    static Specification<Breed> ofSpecies(Long speciesId) {
        return speciesId == null
                ? Specification.unrestricted()
                : (root, query, cb) -> cb.equal(root.get("species").get("id"), speciesId);
    }
}
