package com.dc.pet.dto;

import com.dc.pet.entity.BreedSize;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo para crear o actualizar una raza.
 * <p>
 * {@code speciesId} es obligatorio solo al crear (grupo {@link OnCreate}); al
 * actualizar puede omitirse y, si se envía, debe ser la especie actual.
 * Un {@code size} fuera del enum lo rechaza Jackson al leer el JSON.
 */
public record BreedRequest(
        @NotNull(groups = OnCreate.class) Long speciesId,
        @NotBlank @Size(max = 100) String name,
        BreedSize size,
        @Size(max = 100) String originCountry,
        @Min(1) @Max(50) Integer lifeExpectancyMin,
        @Min(1) @Max(50) Integer lifeExpectancyMax,
        @Size(max = Text.TEXT_MAX_LENGTH) String description
) {

    public BreedRequest {
        name = Text.strip(name);
        originCountry = Text.stripToNull(originCountry);
        description = Text.stripToNull(description);
    }

    /** Regla entre dos campos; aparece en {@code errors} como el campo {@code lifeExpectancyRangeValid}. */
    @JsonIgnore
    @AssertTrue(message = "la esperanza de vida mínima no puede superar a la máxima")
    public boolean isLifeExpectancyRangeValid() {
        return lifeExpectancyMin == null || lifeExpectancyMax == null
                || lifeExpectancyMin <= lifeExpectancyMax;
    }
}
