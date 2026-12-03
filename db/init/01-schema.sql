-- Modelo de datos de mascotas: especie -> raza -> mascota
-- Los ficheros están en UTF-8: sin esto, el cliente mysql del contenedor los lee como latin1
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS species (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(50)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_species_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS breed (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    species_id          BIGINT        NOT NULL,
    name                VARCHAR(100)  NOT NULL,
    size                ENUM('TOY', 'SMALL', 'MEDIUM', 'LARGE', 'GIANT') NULL,
    origin_country      VARCHAR(100)  NULL,
    life_expectancy_min TINYINT UNSIGNED NULL COMMENT 'Años',
    life_expectancy_max TINYINT UNSIGNED NULL COMMENT 'Años',
    description         TEXT          NULL,
    created_at          TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_breed_species_name (species_id, name),
    -- Permite que pet compruebe que la raza pertenece a la especie indicada
    UNIQUE KEY uk_breed_id_species (id, species_id),
    CONSTRAINT fk_breed_species FOREIGN KEY (species_id) REFERENCES species (id),
    CONSTRAINT ck_breed_life_expectancy
        CHECK (life_expectancy_min IS NULL OR life_expectancy_max IS NULL
               OR life_expectancy_min <= life_expectancy_max)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS pet (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    name         VARCHAR(100)  NOT NULL,
    species_id   BIGINT        NOT NULL,
    breed_id     BIGINT        NULL COMMENT 'NULL = mestizo / raza desconocida',
    sex          ENUM('MALE', 'FEMALE', 'UNKNOWN') NOT NULL DEFAULT 'UNKNOWN',
    birth_date   DATE          NULL,
    color        VARCHAR(50)   NULL,
    weight_kg    DECIMAL(5,2)  NULL,
    microchip    VARCHAR(20)   NULL,
    sterilized   BOOLEAN       NOT NULL DEFAULT FALSE,
    notes        TEXT          NULL,
    created_at   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_pet_microchip (microchip),
    KEY idx_pet_name (name),
    CONSTRAINT fk_pet_species FOREIGN KEY (species_id) REFERENCES species (id),
    CONSTRAINT fk_pet_breed_species FOREIGN KEY (breed_id, species_id) REFERENCES breed (id, species_id),
    CONSTRAINT ck_pet_weight CHECK (weight_kg IS NULL OR weight_kg > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
