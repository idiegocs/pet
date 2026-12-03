package com.dc.pet.dto;

import com.dc.pet.entity.Species;

import java.time.Instant;

/**
 * Representación de una especie en la API.
 */
public record SpeciesResponse(Long id, String name, Instant createdAt) {

    public static SpeciesResponse from(Species species) {
        return new SpeciesResponse(species.getId(), species.getName(), species.getCreatedAt());
    }
}
