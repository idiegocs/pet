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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * Raza de una especie (tabla breed). El esquema lo define db/init/01-schema.sql.
 */
@Entity
@Table(name = "breed")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Breed {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** La especie se fija al crear la raza y no cambia (updatable = false). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "species_id", nullable = false, updatable = false)
    @Setter(AccessLevel.NONE)
    private Species species;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    private BreedSize size;

    @Column(name = "origin_country", length = 100)
    private String originCountry;

    /** Años. La columna es TINYINT UNSIGNED: se indica el tipo para que ddl-auto=validate lo acepte. */
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "life_expectancy_min")
    private Integer lifeExpectancyMin;

    /** Años (TINYINT UNSIGNED). */
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "life_expectancy_max")
    private Integer lifeExpectancyMax;

    private String description;

    /** Lo rellena MySQL (DEFAULT CURRENT_TIMESTAMP); Hibernate lo relee tras insertar. */
    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    public Breed(Species species, String name) {
        this.species = species;
        this.name = name;
    }
}
