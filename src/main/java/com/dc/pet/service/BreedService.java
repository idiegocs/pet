package com.dc.pet.service;

import com.dc.pet.dto.BreedRequest;
import com.dc.pet.dto.BreedResponse;
import com.dc.pet.entity.Breed;
import com.dc.pet.entity.Species;
import com.dc.pet.exception.ConflictException;
import com.dc.pet.exception.InvalidReferenceException;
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
 * Reglas de negocio de razas.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BreedService {

    private static final String RESOURCE = "raza";

    private final BreedRepository breedRepository;
    private final SpeciesRepository speciesRepository;
    private final PetRepository petRepository;

    /** Lista las razas, opcionalmente solo las de una especie ({@code speciesId} puede ser null). */
    public Page<BreedResponse> findAll(Long speciesId, Pageable pageable) {
        return breedRepository.findAll(BreedRepository.ofSpecies(speciesId), pageable)
                .map(BreedResponse::from);
    }

    public BreedResponse findById(Long id) {
        return BreedResponse.from(getBreed(id));
    }

    @Transactional
    public BreedResponse create(BreedRequest request) {
        Species species = speciesRepository.findById(request.speciesId())
                .orElseThrow(() -> InvalidReferenceException.missing("especie", request.speciesId()));
        String name = request.name();
        if (breedRepository.existsBySpeciesIdAndName(species.getId(), name)) {
            throw duplicateName(name, species);
        }
        Breed breed = new Breed(species, name);
        apply(breed, request);
        return BreedResponse.from(breedRepository.save(breed));
    }

    /**
     * Reemplaza los datos de la raza. La especie no se puede cambiar: si se
     * envía {@code speciesId}, tiene que ser la actual.
     */
    @Transactional
    public BreedResponse update(Long id, BreedRequest request) {
        Breed breed = getBreed(id);
        Species species = breed.getSpecies();
        if (request.speciesId() != null && !request.speciesId().equals(species.getId())) {
            throw new InvalidReferenceException("La especie de una raza no se puede cambiar");
        }
        String name = request.name();
        if (breedRepository.existsBySpeciesIdAndNameAndIdNot(species.getId(), name, id)) {
            throw duplicateName(name, species);
        }
        breed.setName(name);
        apply(breed, request);
        return BreedResponse.from(breed);
    }

    @Transactional
    public void delete(Long id) {
        Breed breed = getBreed(id);
        long pets = petRepository.countByBreedId(id);
        if (pets > 0) {
            throw new ConflictException("No se puede borrar la raza '%s': tiene %s"
                    .formatted(breed.getName(), pets == 1 ? "1 mascota asociada" : pets + " mascotas asociadas"));
        }
        breedRepository.delete(breed);
    }

    /** Copia los campos opcionales; los omitidos quedan a null (PUT reemplaza todo). */
    private static void apply(Breed breed, BreedRequest request) {
        breed.setSize(request.size());
        breed.setOriginCountry(request.originCountry());
        breed.setLifeExpectancyMin(request.lifeExpectancyMin());
        breed.setLifeExpectancyMax(request.lifeExpectancyMax());
        breed.setDescription(request.description());
    }

    private Breed getBreed(Long id) {
        return breedRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(RESOURCE, id));
    }

    private static ConflictException duplicateName(String name, Species species) {
        return new ConflictException("Ya existe la raza '%s' en la especie '%s'"
                .formatted(name, species.getName()));
    }
}
