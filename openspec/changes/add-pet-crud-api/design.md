# Design

## Context

- La aplicación es Spring Boot 4.2 / Java 25 con `spring-boot-starter-webmvc`, Actuator y Lombok. Solo tiene el driver `mysql-connector-j`: no hay capa de persistencia ni `spring.datasource`.
- El esquema lo definen `db/init/01-schema.sql` y `02-data.sql`, que el contenedor MySQL ejecuta al crearse. Lo relevante para el diseño:
  - Ninguna FK tiene `ON DELETE`: MySQL ya impide borrar una especie con razas o mascotas, o una raza con mascotas.
  - `pet` tiene `species_id` obligatorio, `breed_id` opcional y una FK compuesta `(breed_id, species_id) → breed(id, species_id)` que impide combinar una raza con otra especie.
  - Índices únicos: `species.name`, `breed(species_id, name)`, `pet.microchip`.
  - `pet.sex` y `breed.size` son columnas `ENUM`; `created_at`/`updated_at` los rellena MySQL.
  - Collation `utf8mb4_0900_ai_ci`: comparaciones y unicidad ignoran mayúsculas y acentos.
- Motivación y alcance: ver `proposal.md`. Requisitos: `specs/`.

## Goals / Non-Goals

**Goals:**
- Arquitectura en tres capas (controller, service, entity) repetida de forma idéntica para especies, razas y mascotas.
- Persistencia JPA sobre el esquema existente sin que Hibernate lo modifique.
- Reglas de negocio en el servicio, con la base de datos como red de seguridad.
- Tests unitarios (Mockito) de servicios y controllers, y de integración contra el mismo MySQL y el mismo esquema que en desarrollo, con cobertura mínima verificada en cada build.

**Non-Goals:**
- Migraciones de esquema (Flyway/Liquibase).
- Seguridad, caché, HATEOAS, `PATCH`, borrado lógico.
- MapStruct u otras librerías de mapeo.

## Arquitectura de componentes

```mermaid
flowchart TB
    client(["Cliente HTTP / Swagger UI"])

    subgraph app["Aplicación pet (Spring Boot 4.2)"]
        direction TB

        subgraph web["Capa controller"]
            SC["SpeciesController<br/>/api/v1/species"]
            BC["BreedController<br/>/api/v1/breeds"]
            PC["PetController<br/>/api/v1/pets"]
        end

        DTO[["dto<br/>records de petición y respuesta<br/>+ Bean Validation"]]
        EH["exception<br/>ApiExceptionHandler<br/>a ProblemDetail 400 / 404 / 409"]
        DOC["springdoc-openapi<br/>/v3/api-docs<br/>/swagger-ui.html"]

        subgraph svc["Capa service"]
            SS["SpeciesService"]
            BS["BreedService"]
            PS["PetService"]
        end

        subgraph data["Capa entity"]
            subgraph repo["repository (Spring Data JPA)"]
                SR["SpeciesRepository"]
                BR["BreedRepository"]
                PR["PetRepository<br/>+ JpaSpecificationExecutor"]
            end
            subgraph ent["entity"]
                SE["Species"]
                BE["Breed<br/>BreedSize"]
                PE["Pet<br/>Sex"]
            end
        end
    end

    db[("MySQL 8.4<br/>species / breed / pet<br/>esquema en db/init")]

    client -->|"JSON"| SC & BC & PC
    client -.->|"documentación"| DOC
    DOC -.->|"inspecciona"| web

    SC --> SS
    BC --> BS
    PC --> PS
    web -.->|"usa"| DTO
    web -.->|"excepciones"| EH
    svc -.->|"lanza NotFound,<br/>InvalidReference, Conflict"| EH

    SS --> SR
    BS --> BR
    BS -->|"especie existe"| SR
    PS --> PR
    PS -->|"especie y raza válidas"| SR & BR

    SS -->|"¿tiene dependientes?"| BR & PR
    BS -->|"¿tiene mascotas?"| PR

    SR -.-> SE
    BR -.-> BE
    PR -.-> PE
    BE -->|"ManyToOne"| SE
    PE -->|"ManyToOne"| SE
    PE -->|"ManyToOne opcional"| BE

    repo -->|"JDBC / Hibernate<br/>ddl-auto: validate"| db
```

Flujo de una petición típica (`POST /api/v1/pets`):

```mermaid
sequenceDiagram
    participant C as Cliente
    participant PC as PetController
    participant PS as PetService
    participant R as Repositories
    participant DB as MySQL
    participant EH as ApiExceptionHandler

    C->>PC: POST /api/v1/pets (PetRequest)
    PC->>PC: @Valid (formato de campos)
    alt datos inválidos
        PC-->>EH: MethodArgumentNotValidException
        EH-->>C: 400 ProblemDetail + errors[]
    end
    PC->>PS: create(request)
    PS->>R: especie existe, raza de la especie, microchip libre
    alt regla incumplida
        PS-->>EH: InvalidReferenceException / ConflictException
        EH-->>C: 400 o 409 ProblemDetail
    end
    PS->>R: save(pet)
    R->>DB: INSERT (FK, UNIQUE y CHECK como red de seguridad)
    PS-->>PC: PetResponse
    PC-->>C: 201 Created + Location
```

## Decisions

### 1. Tres capas con paquetes de apoyo
```
com.dc.pet
├── controller/   capa 1: HTTP, solo traduce peticiones y respuestas
├── dto/          contrato de la API (records) usado por la capa 1
├── service/      capa 2: reglas de negocio y transacciones
├── entity/       capa 3: modelo JPA (Species, Breed, Pet, enums Sex y BreedSize)
├── repository/   acceso a datos de la capa 3 (Spring Data JPA)
├── exception/    excepciones de negocio y ApiExceptionHandler
└── config/       (existente) StartupVersionLogger y configuración web/OpenAPI
```
Reglas de dependencia: controller → service → repository → entity. Los controllers no usan repositorios ni devuelven entidades; los servicios reciben y devuelven DTOs y son el único sitio con `@Transactional`.
- *Alternativa*: paquetes por funcionalidad (`species/`, `breed/`, `pet/`). Descartada a petición del usuario en favor de capas explícitas.

### 2. Spring Data JPA con `ddl-auto: validate`
`spring-boot-starter-data-jpa`. Hibernate solo valida al arrancar que las entidades encajan con las tablas; nunca crea ni altera tablas. `spring.jpa.open-in-view: false` para que no haya acceso a datos fuera del servicio.
- *Alternativa*: `JdbcClient` con SQL a mano: más control, pero ~12 consultas CRUD más paginación y filtros dinámicos escritos a mano.

### 3. Mapeo de entidades
- `Breed.species` y `Pet.species` son `@ManyToOne(fetch = LAZY, optional = false)`; `Pet.breed` es `@ManyToOne(fetch = LAZY)` opcional. JPA ve `species_id` y `breed_id` como columnas independientes; la coherencia raza-especie la comprueba `PetService` y la FK compuesta la garantiza.
- `Breed.species` con `updatable = false`, reflejando que la especie de una raza es inmutable.
- Enums `Sex` y `BreedSize` con `@Enumerated(EnumType.STRING)`.
- `createdAt`/`updatedAt` con `insertable = false, updatable = false` y `@Generated` de Hibernate para leer lo que pone MySQL.
- Lombok `@Getter`/`@Setter` y constructor protegido sin argumentos; sin `@Data`, para no generar `equals`/`hashCode`/`toString` sobre relaciones lazy.

### 4. DTOs `record` con mapeo manual
Peticiones `SpeciesRequest`, `BreedRequest`, `PetRequest` con Bean Validation; respuestas `SpeciesResponse`, `BreedResponse`, `PetResponse` y una referencia `NamedRef(id, name)` para incrustar especie/raza. Mapeo entidad→DTO con métodos estáticos `from(...)` en los records.
- *Alternativa*: MapStruct. No compensa otro annotation processor para seis DTOs.
- Regla entre campos (`lifeExpectancyMin <= lifeExpectancyMax`) como validación de clase sobre `BreedRequest` (`@AssertTrue` en un método del record), para que salga en `errors` como cualquier otro campo.

**Validación por anotaciones en los DTO de petición.** Toda la validación de formato se declara con anotaciones de Bean Validation sobre los componentes de los records y se activa con `@Valid` en los controllers. Las entidades no llevan anotaciones de validación.

| DTO | Campo | Anotaciones |
|---|---|---|
| `SpeciesRequest` | `name` | `@NotBlank @Size(max = 50)` |
| `BreedRequest` | `speciesId` | `@NotNull` |
| | `name` | `@NotBlank @Size(max = 100)` |
| | `originCountry` | `@Size(max = 100)` |
| | `lifeExpectancyMin`, `lifeExpectancyMax` | `@Min(1) @Max(50)` |
| | (record) | `@AssertTrue` mínimo ≤ máximo |
| `PetRequest` | `name` | `@NotBlank @Size(max = 100)` |
| | `speciesId` | `@NotNull` |
| | `birthDate` | `@PastOrPresent` |
| | `color` | `@Size(max = 50)` |
| | `weightKg` | `@Positive @DecimalMax("999.99")` |
| | `microchip` | `@Size(max = 20)` |

Los valores de enum inválidos (`sex`, `size`) los rechaza Jackson al deserializar; `ApiExceptionHandler` los traduce también a 400 con el campo afectado.

Las reglas que dependen del estado de la base de datos (existencia de especie/raza, raza de la especie, especie inmutable, unicidad y dependientes) **no** son anotaciones: viven en el servicio (ver decisión 5), porque necesitan consultar datos que el servicio ya carga para la operación y porque varias producen 409, no errores de formato.
- *Alternativa*: anotaciones personalizadas con acceso a repositorios (`@ExistingSpecies`). Descartada: duplica consultas y mezcla validación de formato con reglas de negocio.

### 5. Reglas de negocio en el servicio, base de datos como respaldo
| Regla | Comprobación en el servicio | Respaldo en MySQL | Error |
|---|---|---|---|
| Recurso de la ruta existe | `findById` | — | 404 |
| Especie/raza del cuerpo existen | `findById` | FK | 400 |
| Raza pertenece a la especie | comparar `breed.species.id` | FK compuesta | 400 |
| Especie de una raza no cambia | comparar `speciesId` con el actual | `updatable = false` | 400 |
| Nombres únicos / microchip único | `exists...` excluyendo el propio id | índice `UNIQUE` | 409 |
| No borrar con dependientes | `countBy...` en razas y mascotas | FK sin `ON DELETE` | 409 |

Las búsquedas de unicidad usan consultas que comparan en la base de datos (no en Java), para heredar la collation `ai_ci` y coincidir exactamente con el índice único.
Cualquier `DataIntegrityViolationException` no anticipada (carrera entre peticiones) se traduce a 409 genérico.

### 6. Búsqueda y paginación
- `PetRepository` y `BreedRepository` extienden `JpaSpecificationExecutor`; los filtros opcionales (`speciesId`, `breedId`, `name LIKE %x%`) se componen como `Specification`. `@EntityGraph` carga especie y raza para evitar N+1 al serializar.
- `Pageable` con `spring.data.web.pageable.default-page-size: 20` y `max-page-size: 100`; respuesta como `PagedModel` (`@EnableSpringDataWebSupport(pageSerializationMode = VIA_DTO)`) para un JSON estable `{content, page}`.
- *Alternativa*: serializar `PageImpl` directamente; Spring Data lo desaconseja porque su JSON no es estable.

### 7. Errores
`ApiExceptionHandler` (`@RestControllerAdvice` que extiende `ResponseEntityExceptionHandler`) produce `ProblemDetail` para las excepciones propias (`NotFoundException` 404, `InvalidReferenceException` 400, `ConflictException` 409) y para las de Spring MVC (validación, JSON mal formado, 405), añadiendo la propiedad `errors` en los 400 de validación.

### 8. Documentación
`springdoc-openapi-starter-webmvc-ui` publica `/v3/api-docs` y `/swagger-ui.html` sin anotar los controllers; se añade solo un bean `OpenAPI` con título y versión (tomada de `BuildProperties`, ya disponible).

### 9. Tests por capa y cobertura
Cada API (especies, razas, mascotas) tiene su propio juego de tests en las tres capas:

| Capa | Tipo de test | Herramientas | Qué cubre |
|---|---|---|---|
| repository | Integración | `@SpringBootTest` + Testcontainers, `@Transactional` | Consultas reales: collation `ai_ci`, FK, `ENUM`, valores generados por MySQL |
| service | Unitario | JUnit 5 + Mockito (`@ExtendWith(MockitoExtension.class)`, `@Mock` repositorios, `@InjectMocks` servicio) | Cada regla de negocio (404, 400, 409, recuentos, valores por defecto), incluidos casos difíciles de provocar con datos reales |
| controller | Unitario | `@WebMvcTest(XController.class)` + `@MockitoBean` del servicio + `ApiExceptionHandler` | Contrato HTTP: rutas, códigos, `Location`, JSON, `@Valid` y formato ProblemDetail con `errors[]` |
| API completa | Extremo a extremo | `@SpringBootTest` + MockMvc + Testcontainers | Un recorrido por API (crear, consultar, actualizar, conflicto, borrar) contra MySQL real |

- `TestcontainersConfiguration` es compartida; todos los tests de integración reutilizan el mismo contexto y el mismo contenedor.
- **Cobertura con JaCoCo** (`jacoco-maven-plugin`): `./mvnw verify` ejecuta todos los tests, genera el informe en `target/site/jacoco/index.html` y **falla el build** si la cobertura de líneas de los paquetes `service`, `controller` y `exception` baja del 80 %. Entidades, DTOs, repositorios (interfaces), `config` y `PetApplication` quedan fuera del umbral porque no contienen lógica propia o se cubren por integración.
- **Regresión**: cada tarea se da por terminada solo si `./mvnw verify` pasa completo, no solo sus tests nuevos.
- *Alternativa*: solo tests de integración. Descartada: las reglas del servicio quedan acopladas a los datos de ejemplo y son lentas de ejecutar; los unitarios con Mockito las aíslan.
- *Alternativa*: H2 para los tests de integración. Descartada: no reproduce `ENUM`, la FK compuesta ni la collation `ai_ci`.

## Risks / Trade-offs

- [Arranque y tests pasan a requerir MySQL/Docker] → Documentarlo en `CLAUDE.md`; sin MySQL el arranque falla con un error de conexión claro.
- [`validate` puede rechazar `ENUM` o `DECIMAL(5,2)` si el tipo inferido no coincide] → Ajustar con `@JdbcTypeCode(SqlTypes.ENUM)` o `columnDefinition`, sin tocar el esquema.
- [Spring Boot 4.2 es reciente: springdoc y Testcontainers deben tener versiones compatibles] → Verificar con la documentación actual al añadir dependencias; si springdoc no fuese compatible, posponer Swagger sin bloquear el resto.
- [Comprobaciones de unicidad y dependientes no son atómicas] → Los índices únicos y las FK de MySQL lo garantizan; la carrera produce un 409 genérico.
- [Tres CRUD casi idénticos generan código repetido] → Aceptado a cambio de claridad; si crece el número de entidades, valorar una base común.
- [Credenciales de desarrollo `pet/pet` en `application.yaml`] → Sobrescribibles con `SPRING_DATASOURCE_*`.

## Migration Plan

Sin datos ni API previos que migrar y sin cambios de esquema. Despliegue local: `docker compose up -d --wait` y arrancar la aplicación. Rollback: revertir el cambio.
