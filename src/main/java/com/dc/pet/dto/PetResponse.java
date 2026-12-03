package com.dc.pet.dto;

import com.dc.pet.entity.Breed;
import com.dc.pet.entity.Pet;
import com.dc.pet.entity.Sex;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Representación de una mascota en la API. {@code breed} es null si es mestiza.
 */
public record PetResponse(
        Long id,
        String name,
        NamedRef species,
        NamedRef breed,
        Sex sex,
        LocalDate birthDate,
        String color,
        BigDecimal weightKg,
        String microchip,
        boolean sterilized,
        String notes,
        Instant createdAt,
        Instant updatedAt
) {

    public static PetResponse from(Pet pet) {
        Breed breed = pet.getBreed();
        return new PetResponse(
                pet.getId(),
                pet.getName(),
                new NamedRef(pet.getSpecies().getId(), pet.getSpecies().getName()),
                breed == null ? null : new NamedRef(breed.getId(), breed.getName()),
                pet.getSex(),
                pet.getBirthDate(),
                pet.getColor(),
                pet.getWeightKg(),
                pet.getMicrochip(),
                pet.isSterilized(),
                pet.getNotes(),
                pet.getCreatedAt(),
                pet.getUpdatedAt());
    }
}
