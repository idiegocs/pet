package com.dc.pet.dto;

import com.dc.pet.entity.Sex;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Datos de alta y actualización de una mascota (mismas reglas en POST y PUT).
 * {@code breedId} null = mestizo; {@code sex} y {@code sterilized} null toman
 * su valor por defecto (UNKNOWN y false).
 */
public record PetRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull Long speciesId,
        Long breedId,
        Sex sex,
        @PastOrPresent LocalDate birthDate,
        @Size(max = 50) String color,
        @Positive @DecimalMax("999.99") BigDecimal weightKg,
        @Size(max = 20) String microchip,
        Boolean sterilized,
        String notes
) {
}
