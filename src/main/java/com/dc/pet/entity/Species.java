package com.dc.pet.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Generated;

import java.time.Instant;

/**
 * Especie de animal (tabla species). El esquema lo define db/init/01-schema.sql.
 */
@Entity
@Table(name = "species")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Species {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    /** Lo rellena MySQL (DEFAULT CURRENT_TIMESTAMP); Hibernate lo relee tras insertar. */
    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    public Species(String name) {
        this.name = name;
    }
}
