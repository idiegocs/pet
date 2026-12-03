package com.dc.pet.service;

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
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reglas de negocio de mascotas.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PetService {

    private static final String RESOURCE = "mascota";

    private final PetRepository petRepository;
    private final SpeciesRepository speciesRepository;
    private final BreedRepository breedRepository;

    /** Lista las mascotas; los filtros null no restringen y {@code name} busca coincidencias parciales. */
    public Page<PetResponse> findAll(Long speciesId, Long breedId, String name, Pageable pageable) {
        return petRepository.findAll(PetRepository.matching(speciesId, breedId, name), pageable)
                .map(PetResponse::from);
    }

    public PetResponse findById(Long id) {
        return PetResponse.from(getPet(id));
    }

    @Transactional
    public PetResponse create(PetRequest request) {
        Species species = getSpecies(request.speciesId());
        Breed breed = getBreed(request.breedId(), species);
        String microchip = normalize(request.microchip());
        if (microchip != null && petRepository.existsByMicrochip(microchip)) {
            throw duplicateMicrochip(microchip);
        }
        Pet pet = new Pet(request.name().strip(), species);
        apply(pet, request, breed, microchip);
        return PetResponse.from(petRepository.save(pet));
    }

    /**
     * Reemplaza todos los datos de la mascota. A diferencia de las razas,
     * puede cambiar de especie (con una raza coherente con la nueva).
     */
    @Transactional
    public PetResponse update(Long id, PetRequest request) {
        Pet pet = getPet(id);
        Species species = getSpecies(request.speciesId());
        Breed breed = getBreed(request.breedId(), species);
        String microchip = normalize(request.microchip());
        if (microchip != null && petRepository.existsByMicrochipAndIdNot(microchip, id)) {
            throw duplicateMicrochip(microchip);
        }
        pet.setName(request.name().strip());
        pet.setSpecies(species);
        apply(pet, request, breed, microchip);
        // Fuerza el UPDATE para que Hibernate relea el updated_at que pone MySQL.
        petRepository.flush();
        return PetResponse.from(pet);
    }

    @Transactional
    public void delete(Long id) {
        petRepository.delete(getPet(id));
    }

    /** Copia los campos opcionales; los omitidos quedan a null o a su valor por defecto. */
    private static void apply(Pet pet, PetRequest request, Breed breed, String microchip) {
        pet.setBreed(breed);
        pet.setSex(request.sex() != null ? request.sex() : Sex.UNKNOWN);
        pet.setBirthDate(request.birthDate());
        pet.setColor(request.color());
        pet.setWeightKg(request.weightKg());
        pet.setMicrochip(microchip);
        pet.setSterilized(Boolean.TRUE.equals(request.sterilized()));
        pet.setNotes(request.notes());
    }

    private Pet getPet(Long id) {
        return petRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(RESOURCE, id));
    }

    private Species getSpecies(Long speciesId) {
        return speciesRepository.findById(speciesId)
                .orElseThrow(() -> new InvalidReferenceException(
                        "No existe la especie con id %d".formatted(speciesId)));
    }

    /** La raza es opcional; si viene, tiene que existir y ser de la especie indicada. */
    private Breed getBreed(Long breedId, Species species) {
        if (breedId == null) {
            return null;
        }
        Breed breed = breedRepository.findById(breedId)
                .orElseThrow(() -> new InvalidReferenceException(
                        "No existe la raza con id %d".formatted(breedId)));
        if (!breed.getSpecies().getId().equals(species.getId())) {
            throw new InvalidReferenceException("La raza '%s' no pertenece a la especie '%s'"
                    .formatted(breed.getName(), species.getName()));
        }
        return breed;
    }

    /** Un microchip en blanco se guarda como null, para no chocar con el índice único. */
    private static String normalize(String microchip) {
        return microchip == null || microchip.isBlank() ? null : microchip.strip();
    }

    private static ConflictException duplicateMicrochip(String microchip) {
        return new ConflictException("El microchip '%s' ya está registrado en otra mascota".formatted(microchip));
    }
}
