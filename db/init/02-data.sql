-- Datos de ejemplo para pruebas
-- Los ficheros están en UTF-8: sin esto, el cliente mysql del contenedor los lee como latin1
SET NAMES utf8mb4;

INSERT INTO species (name) VALUES ('Perro'), ('Gato'), ('Conejo');

INSERT INTO breed (species_id, name, size, origin_country, life_expectancy_min, life_expectancy_max, description)
SELECT s.id, b.name, b.size, b.origin_country, b.lmin, b.lmax, b.description
FROM (
    SELECT 'Perro' AS species, 'Labrador Retriever' AS name, 'LARGE' AS size, 'Canadá' AS origin_country, 10 AS lmin, 12 AS lmax, 'Amigable, activo y fácil de entrenar.' AS description
    UNION ALL SELECT 'Perro', 'Pastor Alemán',  'LARGE',  'Alemania',    9, 13, 'Inteligente y protector.'
    UNION ALL SELECT 'Perro', 'Chihuahua',      'TOY',    'México',     12, 20, 'Pequeño y con mucho carácter.'
    UNION ALL SELECT 'Perro', 'Beagle',         'MEDIUM', 'Reino Unido', 12, 15, 'Curioso, gran olfato.'
    UNION ALL SELECT 'Gato',  'Siamés',         'MEDIUM', 'Tailandia',  12, 20, 'Vocal y sociable.'
    UNION ALL SELECT 'Gato',  'Persa',          'MEDIUM', 'Irán',       12, 17, 'Tranquilo, pelo largo.'
    UNION ALL SELECT 'Gato',  'Maine Coon',     'LARGE',  'Estados Unidos', 12, 15, 'Grande y afectuoso.'
    UNION ALL SELECT 'Conejo','Belier',         'SMALL',  'Francia',     8, 12, 'Orejas caídas, dócil.'
) b
JOIN species s ON s.name = b.species;

INSERT INTO pet (name, species_id, breed_id, sex, birth_date, color, weight_kg, microchip, sterilized, notes)
SELECT p.name, b.species_id, b.id, p.sex, p.birth_date, p.color, p.weight_kg, p.microchip, p.sterilized, p.notes
FROM (
    SELECT 'Toby' AS name, 'Labrador Retriever' AS breed, 'MALE' AS sex, DATE '2020-04-15' AS birth_date, 'Dorado' AS color, 31.50 AS weight_kg, '941000024680135' AS microchip, TRUE AS sterilized, NULL AS notes
    UNION ALL SELECT 'Luna',  'Siamés',     'FEMALE', DATE '2021-09-02', 'Crema',  4.20, '941000013579246', TRUE,  'Alergia al pollo.'
    UNION ALL SELECT 'Rocky', 'Chihuahua',  'MALE',   DATE '2019-01-20', 'Marrón', 2.30, NULL,              FALSE, NULL
    UNION ALL SELECT 'Nube',  'Belier',     'FEMALE', DATE '2023-06-10', 'Blanco', 1.80, NULL,              FALSE, NULL
) p
JOIN breed b ON b.name = p.breed;

-- Mascota mestiza (sin raza)
INSERT INTO pet (name, species_id, breed_id, sex, birth_date, color, weight_kg)
SELECT 'Canela', id, NULL, 'FEMALE', DATE '2022-11-05', 'Canela', 12.00 FROM species WHERE name = 'Perro';
