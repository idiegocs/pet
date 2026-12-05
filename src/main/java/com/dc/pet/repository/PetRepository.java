package com.dc.pet.repository;

import com.dc.pet.entity.Pet;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

/**
 * Acceso a datos de mascotas.
 * <p>
 * La búsqueda por nombre y la comprobación de microchip se resuelven en MySQL
 * con la collation de la columna (ignora mayúsculas y acentos).
 */
public interface PetRepository extends JpaRepository<Pet, Long>, JpaSpecificationExecutor<Pet> {

    /** Carga especie y raza en la misma consulta, para no hacer consultas extra por mascota. */
    @Override
    @EntityGraph(attributePaths = {"species", "breed"})
    Page<Pet> findAll(Specification<Pet> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"species", "breed"})
    Optional<Pet> findById(Long id);

    /** ¿Hay ya una mascota con ese microchip? (para altas) */
    boolean existsByMicrochip(String microchip);

    /** ¿Hay otra mascota, distinta de {@code id}, con ese microchip? (para actualizar) */
    boolean existsByMicrochipAndIdNot(String microchip, Long id);

    /** Número de mascotas de la especie. */
    long countBySpeciesId(Long speciesId);

    /** Número de mascotas con esta raza. */
    long countByBreedId(Long breedId);

    /**
     * Filtros opcionales y combinables: los parámetros null no restringen.
     * {@code name} busca coincidencias parciales.
     */
    static Specification<Pet> matching(Long speciesId, Long breedId, String name) {
        Specification<Pet> spec = Specification.unrestricted();
        if (speciesId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("species").get("id"), speciesId));
        }
        if (breedId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("breed").get("id"), breedId));
        }
        if (name != null && !name.isBlank()) {
            String pattern = "%" + escapeLike(name.strip()) + "%";
            spec = spec.and((root, query, cb) -> cb.like(root.get("name"), pattern, '\\'));
        }
        return spec;
    }

    /** Escapa los comodines de LIKE para que "%" o "_" en la búsqueda se traten como texto. */
    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
