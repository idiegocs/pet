package com.dc.pet.repository;

import com.dc.pet.entity.Species;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Acceso a datos de especies.
 * <p>
 * Las comprobaciones de nombre se resuelven en MySQL, con la collation de la
 * columna (utf8mb4_0900_ai_ci): ignoran mayúsculas y acentos igual que el
 * índice único uk_species_name.
 */
public interface SpeciesRepository extends JpaRepository<Species, Long> {

    /** ¿Existe ya una especie con ese nombre? (para altas) */
    boolean existsByName(String name);

    /** ¿Existe otra especie, distinta de {@code id}, con ese nombre? (para renombrar) */
    boolean existsByNameAndIdNot(String name, Long id);

    /** Número de razas de la especie. SQL nativo: la entidad Breed se añade más adelante. */
    @Query(value = "SELECT COUNT(*) FROM breed WHERE species_id = :speciesId", nativeQuery = true)
    long countBreeds(@Param("speciesId") Long speciesId);

    /** Número de mascotas de la especie. SQL nativo: la entidad Pet se añade más adelante. */
    @Query(value = "SELECT COUNT(*) FROM pet WHERE species_id = :speciesId", nativeQuery = true)
    long countPets(@Param("speciesId") Long speciesId);
}
