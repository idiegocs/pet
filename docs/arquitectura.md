# Arquitectura

API REST de gestión de mascotas (`com.dc.pet`) organizada en capas con dependencias en un solo sentido:
`controller → service → repository → entity`.

El envío de mensajes sigue `controller → service → messaging`: el servicio publica a través del puerto `MessagePublisher`, y solo su adaptador (`messaging.rabbit`) conoce RabbitMQ.

Toda petición pasa antes por `logging.RequestIdFilter`, que le asigna un requestId (cabecera `X-Request-Id` o un UUID) visible en cada línea de log, en la respuesta, en los errores Problem Details y en la cabecera AMQP `x-request-id` de los mensajes publicados.

## Capas y dependencias

```mermaid
flowchart TB
    client([Cliente HTTP / Swagger UI])

    subgraph logging["logging — transversal"]
        RIF["RequestIdFilter (de los primeros filtros: requestId + línea de acceso)"]
        RID["RequestIds (cabecera, clave del MDC, current())"]
    end

    subgraph controller["controller — /api/v1"]
        SC[SpeciesController]
        BC[BreedController]
        PC[PetController]
        MC[MessageController]
    end

    subgraph service["service — @Transactional"]
        SS[SpeciesService]
        BS[BreedService]
        PS[PetService]
        MS["MessageService (sin transacción)"]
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
        REQ["*Request + OnCreate · MessageRequest + @JsonObjectNotEmpty"]
        RES["*Response + NamedRef · MessageAcceptedResponse"]
    end

    subgraph messaging["messaging — independiente del dominio"]
        MP["MessagePublisher (puerto) · OutboundMessage · MessagingProperties"]
        MPE[MessagePublishException]
        subgraph rabbit["messaging.rabbit — único paquete con Spring AMQP"]
            RMP["RabbitMessagePublisher (confirms + returns)"]
            RMC["RabbitMessagingConfig (exchange, cola, binding)"]
            RCC[RabbitConnectionCheck]
        end
    end

    subgraph exception["exception"]
        EX["NotFound 404 · InvalidReference 400 · Conflict 409"]
        AEH["ApiExceptionHandler → Problem Details"]
        PDA["ProblemDetailRequestIdAdvice (+ requestId)"]
    end

    subgraph config["config"]
        CFG["OpenApiConfig · StartupVersionLogger"]
    end

    db[("MySQL 8.4<br/>db/init/")]
    mq[("RabbitMQ<br/>notify.exchange → notify.messages")]

    client --> RIF
    RIF --> SC & BC & PC & MC
    RIF & PDA & RMP -. leen .-> RID
    MC --> MS
    MS --> MP
    RMP -. implementa .-> MP
    RMP & RMC & RCC --> mq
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
    MP -. lanza .-> MPE
    MPE -. capturada por, 503 .-> AEH
    EX -. capturada por .-> AEH
    AEH -. responde .-> client
```

- **controller**: solo trabaja con DTOs y su servicio. Listados como `PagedModel` con `@SortDefault`.
- **service**: reglas de negocio (existencia, unicidad, dependientes, raza de la especie). Único sitio con `@Transactional` (`readOnly` a nivel de clase).
- **repository**: `Specification` estáticas en la propia interfaz (`BreedRepository.ofSpecies`, `PetRepository.matching`) y `@EntityGraph` para evitar N+1.
- **dto**: depende de `entity` de forma intencionada (`*Response.from(entidad)` y enums `Sex`/`BreedSize`).
- **exception**: `ApiExceptionHandler` convierte todo error en Problem Details (RFC 9457). `MessagePublishException` (de `messaging`) sale como 503 sin detalles del broker.
- **messaging**: `MessagePublisher` y `OutboundMessage` no dependen de RabbitMQ ni del dominio. `messaging.rabbit` implementa el puerto, declara la topología y comprueba la conexión al arrancar; registra en el log cada publicación y añade la cabecera `x-request-id`.
- **logging**: `RequestIdFilter` y `RequestIds`. Solo `RequestIds` conoce la clave del MDC; `exception` y `messaging.rabbit` dependen de él, nunca del filtro ni de la capa web.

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
| `entity/` sin dependencias internas; `exception/` solo conoce `MessagePublishException` de `messaging` y `RequestIds` de `logging` | ✅ |
| Solo `messaging.rabbit` importa Spring AMQP; `MessageService` depende del puerto `MessagePublisher` | ✅ |
| Tests unitarios de RabbitMQ con la conexión mockeada; integración con Testcontainers | ✅ |
| Solo `logging.RequestIds` conoce la clave `requestId` del MDC; `messaging.rabbit` no depende de la capa web | ✅ |
| El log no incluye cuerpos de petición ni el contenido de los mensajes | ✅ |
| Un test por capa y recurso (Repository, RequestValidation, Service, Controller, Api; mensajes sin Repository) | ✅ |

No hay violaciones. La única dependencia que no sigue el sentido estricto de las capas es `dto → entity`, y es intencionada.
