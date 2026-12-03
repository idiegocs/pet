package com.dc.pet.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Mascota (tabla pet). El esquema lo define db/init/01-schema.sql.
 * <p>
 * La FK compuesta (breed_id, species_id) → breed impide en MySQL asignar una
 * raza de otra especie; el servicio lo comprueba antes para dar un error claro.
 */
@Entity
@Table(name = "pet")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Pet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "species_id", nullable = false)
    private Species species;

    /** Null = mestizo o raza desconocida. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "breed_id")
    private Breed breed;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Sex sex = Sex.UNKNOWN;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(length = 50)
    private String color;

    @Column(name = "weight_kg", precision = 5, scale = 2)
    private BigDecimal weightKg;

    @Column(length = 20)
    private String microchip;

    @Column(nullable = false)
    private boolean sterilized;

    private String notes;

    /** Lo rellena MySQL (DEFAULT CURRENT_TIMESTAMP). */
    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    /** Lo rellena y actualiza MySQL (ON UPDATE CURRENT_TIMESTAMP); se relee tras insertar y actualizar. */
    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    public Pet(String name, Species species) {
        this.name = name;
        this.species = species;
    }
}
