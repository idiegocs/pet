package com.dc.pet.service;

import com.dc.pet.dto.SpeciesRequest;
import com.dc.pet.dto.SpeciesResponse;
import com.dc.pet.entity.Species;
import com.dc.pet.exception.ConflictException;
import com.dc.pet.exception.NotFoundException;
import com.dc.pet.repository.BreedRepository;
import com.dc.pet.repository.PetRepository;
import com.dc.pet.repository.SpeciesRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reglas de negocio de especies.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SpeciesService {

    private static final String RESOURCE = "especie";

    private final SpeciesRepository speciesRepository;
    private final BreedRepository breedRepository;
    private final PetRepository petRepository;

    public Page<SpeciesResponse> findAll(Pageable pageable) {
        return speciesRepository.findAll(pageable).map(SpeciesResponse::from);
    }

    public SpeciesResponse findById(Long id) {
        return SpeciesResponse.from(getSpecies(id));
    }

    @Transactional
    public SpeciesResponse create(SpeciesRequest request) {
        String name = request.name();
        if (speciesRepository.existsByName(name)) {
            throw duplicateName(name);
        }
        return SpeciesResponse.from(speciesRepository.save(new Species(name)));
    }

    @Transactional
    public SpeciesResponse update(Long id, SpeciesRequest request) {
        Species species = getSpecies(id);
        String name = request.name();
        if (speciesRepository.existsByNameAndIdNot(name, id)) {
            throw duplicateName(name);
        }
        species.setName(name);
        return SpeciesResponse.from(species);
    }

    @Transactional
    public void delete(Long id) {
        Species species = getSpecies(id);
        long breeds = breedRepository.countBySpeciesId(id);
        long pets = petRepository.countBySpeciesId(id);
        if (breeds > 0 || pets > 0) {
            throw new ConflictException(
                    "No se puede borrar la especie '%s': tiene %s y %s asociadas"
                            .formatted(species.getName(), count(breeds, "raza"), count(pets, "mascota")));
        }
        speciesRepository.delete(species);
    }

    private Species getSpecies(Long id) {
        return speciesRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(RESOURCE, id));
    }

    private static ConflictException duplicateName(String name) {
        return new ConflictException("Ya existe una especie con el nombre '%s'".formatted(name));
    }

    /** "1 raza", "4 razas", "0 mascotas"... */
    private static String count(long n, String noun) {
        return n == 1 ? "1 " + noun : n + " " + noun + "s";
    }
}
