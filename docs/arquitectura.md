# Arquitectura

API REST de gestión de mascotas (`com.dc.pet`) organizada en capas con dependencias en un solo sentido:
`controller → service → repository → entity`.

## Capas y dependencias

```mermaid
flowchart TB
    client([Cliente HTTP / Swagger UI])

    subgraph controller["controller — /api/v1"]
        SC[SpeciesController]
        BC[BreedController]
        PC[PetController]
    end

    subgraph service["service — @Transactional"]
        SS[SpeciesService]
        BS[BreedService]
        PS[PetService]
    end

    subgraph repository["repository — Spring Data JPA"]
        SR[SpeciesRepository]
        BR[BreedRepository]
        PR[PetRepository]
    end

    subgraph entity["entity"]
        SE[Species]
        BE[Breed]
        PE[Pet]
        EN["Sex · BreedSize"]
    end

    subgraph dto["dto"]
        REQ["*Request + OnCreate"]
        RES["*Response + NamedRef"]
    end

    subgraph exception["exception"]
        EX["NotFound 404 · InvalidReference 400 · Conflict 409"]
        AEH["ApiExceptionHandler → Problem Details"]
    end

    subgraph config["config"]
        CFG["OpenApiConfig · StartupVersionLogger"]
    end

    db[("MySQL 8.4<br/>db/init/")]

    client --> SC & BC & PC
    SC --> SS
    BC --> BS
    PC --> PS
    SS --> SR
    BS --> SR & BR
    PS --> SR & BR & PR
    SR & BR & PR --> SE & BE & PE
    repository --> db

    controller -. usa .-> dto
    service -. usa .-> dto
    dto -. from / enums .-> entity
    service -. lanza .-> EX
    EX -. capturada por .-> AEH
    AEH -. responde .-> client
```

- **controller**: solo trabaja con DTOs y su servicio. Listados como `PagedModel` con `@SortDefault`.
- **service**: reglas de negocio (existencia, unicidad, dependientes, raza de la especie). Único sitio con `@Transactional` (`readOnly` a nivel de clase).
- **repository**: `Specification` estáticas en la propia interfaz (`BreedRepository.ofSpecies`, `PetRepository.matching`) y `@EntityGraph` para evitar N+1.
- **dto**: depende de `entity` de forma intencionada (`*Response.from(entidad)` y enums `Sex`/`BreedSize`).
- **exception**: `ApiExceptionHandler` convierte todo error en Problem Details (RFC 9457).

## Modelo de datos

Columnas según `db/init/01-schema.sql`.

```mermaid
erDiagram
    species ||--o{ breed : "tiene"
    species ||--o{ pet : "tiene"
    breed |o--o{ pet : "breed_id NULL = mestizo"
    species {
        bigint id PK
        varchar name UK
        timestamp created_at
    }
    breed {
        bigint id PK
        bigint species_id FK
        varchar name "UK con species_id"
        enum size "TOY..GIANT"
        varchar origin_country
        tinyint life_expectancy_min
        tinyint life_expectancy_max
        text description
        timestamp created_at
    }
    pet {
        bigint id PK
        varchar name
        bigint species_id FK
        bigint breed_id FK "FK compuesta (breed_id, species_id)"
        enum sex "MALE, FEMALE, UNKNOWN"
        date birth_date
        varchar color
        decimal weight_kg
        varchar microchip UK
        boolean sterilized
        text notes
        timestamp created_at
        timestamp updated_at
    }
```

La FK compuesta `pet(breed_id, species_id) → breed(id, species_id)` impide asignar a una mascota una raza de otra especie. `PetService` lo comprueba antes para devolver un 400 claro.

## Verificación de la arquitectura

Revisión de imports y anotaciones en `src/main/java`:

| Regla | Estado |
|---|---|
| Controllers solo usan DTOs y su servicio; no importan repositorios ni entidades | ✅ |
| Listados como `PagedModel` con `@SortDefault` (sin `@PageableDefault`) | ✅ |
| `@Transactional` solo en `service/`, `readOnly` a nivel de clase | ✅ |
| Servicios sin dependencias de otros servicios ni de controllers | ✅ |
| Cada repositorio solo consulta su propia tabla (los conteos de razas y mascotas están en `BreedRepository` y `PetRepository`) | ✅ |
| Reglas que dependen de datos en servicios (`existsBy…`, `countBySpeciesId`, `countByBreedId`) | ✅ |
| Repositorios con `Specification` estáticas y `@EntityGraph` | ✅ |
| `entity/` y `exception/` sin dependencias internas | ✅ |
| Un test por capa y recurso (Repository, RequestValidation, Service, Controller, Api) | ✅ |

No hay violaciones. La única dependencia que no sigue el sentido estricto de las capas es `dto → entity`, y es intencionada.
