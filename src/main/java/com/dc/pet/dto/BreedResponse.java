package com.dc.pet.dto;

import com.dc.pet.entity.Breed;
import com.dc.pet.entity.BreedSize;

import java.time.Instant;

/**
 * Representación de una raza en la API.
 */
public record BreedResponse(
        Long id,
        NamedRef species,
        String name,
        BreedSize size,
        String originCountry,
        Integer lifeExpectancyMin,
        Integer lifeExpectancyMax,
        String description,
        Instant createdAt
) {

    public static BreedResponse from(Breed breed) {
        return new BreedResponse(
                breed.getId(),
                new NamedRef(breed.getSpecies().getId(), breed.getSpecies().getName()),
                breed.getName(),
                breed.getSize(),
                breed.getOriginCountry(),
                breed.getLifeExpectancyMin(),
                breed.getLifeExpectancyMax(),
                breed.getDescription(),
                breed.getCreatedAt());
    }
}
