# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Proyecto

API REST de gestión de mascotas (`com.dc.pet`): CRUD de especies, razas y mascotas sobre MySQL, y envío de mensajes a RabbitMQ (`POST /api/v1/messages`). Java 25, Spring Boot 4.2, Spring Data JPA (Hibernate 7), Spring AMQP (RabbitMQ), Bean Validation, springdoc-openapi, Log4j2, Maven (wrapper), Lombok, MySQL 8.4, RabbitMQ 4.

Entorno de desarrollo: Windows (PowerShell / Git Bash) e IntelliJ IDEA.

## Comandos

```bash
./mvnw compile                                   # compilar
./mvnw verify                                    # todos los tests + informe y umbral de cobertura (JaCoCo)
./mvnw test                                      # todos los tests, sin comprobar cobertura
./mvnw test -Dtest=PetServiceTest                # una clase de test (incluye sus clases @Nested)
./mvnw test -Dtest='PetServiceTest$Crear'        # una clase @Nested
./mvnw test -Dtest=PetControllerTest#creaYDevuelve201ConLocation   # un método (no sirve dentro de @Nested)
./mvnw test -Dtest='*ServiceTest'                # una capa (también *RepositoryTest, *ControllerTest, *ApiTest)
./mvnw spring-boot:run                           # arrancar la aplicación (arranca aunque pet-mysql o RabbitMQ estén caídos)

docker compose up -d --wait                      # levantar MySQL (contenedor pet-mysql)
docker compose down -v                           # borrar MySQL y sus datos (vuelve a ejecutar db/init al levantarlo)
docker exec -it pet-mysql mysql -upet -ppet pet  # consola SQL

# Enviar un mensaje (cuerpo en un fichero UTF-8, ver "Acentos desde Windows")
curl -X POST localhost:8080/api/v1/messages -H "Content-Type: application/json" --data-binary @mensaje.json

# Seguir una petición en el log (el requestId lo devuelve la cabecera X-Request-Id, o se elige al llamar)
curl -i -H "X-Request-Id: prueba-1" localhost:8080/api/v1/species
grep prueba-1 logs/pet.log
```

En PowerShell usar `.\mvnw.cmd` en lugar de `./mvnw`, con el argumento `-D` completo entre comillas: `.\mvnw.cmd test "-Dtest=*ServiceTest"`.

- **Docker es obligatorio** para usar la aplicación (`pet-mysql` y, para enviar mensajes, el contenedor `rabbitmq`) y para los tests de integración (Testcontainers levanta su propio MySQL 8.4 con `db/init/` y su propio RabbitMQ, independientes de los de desarrollo). Los tests unitarios (`*ServiceTest`, `*ControllerTest`, `*ValidationTest`, `logging.*Test`, `ProblemDetailRequestIdAdviceTest`, `DatabaseStartupCheckTest`, `messaging.rabbit.*Test` salvo `RabbitMessagingTopologyTest`) no lo necesitan.
- Swagger UI: `http://localhost:8080/swagger-ui.html` (especificación en `/v3/api-docs`).
- Cobertura: tras `./mvnw verify`, informe en `target/site/jacoco/index.html`. El build falla si los paquetes `service`, `controller`, `exception`, `messaging*` o `logging` bajan del 80 % de líneas (`jacoco.line.minimum` en el `pom.xml`).
- Si `./mvnw package` falla al reempaquetar el jar en Windows, suele ser porque hay una instancia de la aplicación usando `target/*.jar`: pararla.

## Arquitectura

Capas en `com.dc.pet`, con dependencias en un solo sentido: `controller → service → repository → entity`.

- `controller/`: endpoints `/api/v1/{species,breeds,pets,messages}`. Solo trabajan con DTOs y llaman a un servicio; nunca usan repositorios ni devuelven entidades. Listados como `PagedModel` (`content` + `page`), orden por defecto con `@SortDefault` (no `@PageableDefault`, que fijaría el tamaño a 10 e ignoraría `default-page-size: 20`).
- `service/`: reglas de negocio y único sitio con `@Transactional` (`readOnly` a nivel de clase). Reciben y devuelven DTOs. Las reglas que dependen de datos (existencia, raza de la especie, unicidad, dependientes) van aquí, no en anotaciones. `MessageService` no es transaccional: genera el `id` del mensaje y publica a través de `messaging.MessagePublisher`.
- `repository/`: Spring Data JPA. Filtros opcionales con `Specification` (métodos estáticos en la propia interfaz) y `@EntityGraph` para cargar especie/raza sin consultas N+1.
- `entity/`: mapeo JPA del esquema existente.
- `dto/`: records `*Request` (validación con anotaciones que reflejan los tipos de columna; el constructor recorta los textos y pasa a null los opcionales en blanco, antes de validar; `OnCreate` es un grupo para campos obligatorios solo en el alta) y `*Response` con `from(entidad)`; `NamedRef(id, name)` incrusta especie/raza. `@JsonObjectNotEmpty` valida que un `JsonNode` sea un objeto con contenido (el error sale con el nombre del campo).
- `exception/`: `NotFoundException` (404), `InvalidReferenceException` (400), `ConflictException` (409) y `ApiExceptionHandler`, que devuelve todo error como Problem Details (RFC 9457) con `errors[]` (`field`, `message`) en los fallos de validación y de tipo (p. ej. enum inválido), y traduce a 503, sin exponer detalles, `MessagePublishException` y los fallos de conexión con la base de datos (`CannotCreateTransactionException`, `DataAccessResourceFailureException`). `ProblemDetailRequestIdAdvice` añade `requestId` a todo Problem Details (también a los errores propios de Spring MVC).
- `logging/`: `RequestIdFilter` (de los primeros filtros: asigna el requestId y escribe la línea de acceso) y `RequestIds`, **único sitio que conoce la clave `requestId` del MDC**; el resto lo lee con `RequestIds.current()`. Ver "Logging".
- `messaging/`: publicación de mensajes, independiente del dominio. El puerto `MessagePublisher`, `OutboundMessage` y la configuración (`MessagingProperties`, registrada en `MessagingConfig`) no usan tipos de RabbitMQ; **solo `messaging.rabbit` importa Spring AMQP** (`RabbitMessagePublisher`, `RabbitMessagingConfig`, `RabbitConnectionCheck`). Ver "Mensajería (RabbitMQ)".
- `config/`: `StartupVersionLogger`, `DatabaseStartupCheck` y `OpenApiConfig`.

Las especificaciones de comportamiento están en `openspec/` (ver más abajo).

## Base de datos

- MySQL corre en Docker según `compose.yaml`: `localhost:3306`, base de datos `pet`, usuario `pet`/`pet` (root: `root`). Datos persistidos en el volumen `pet-mysql-data`.
- **El esquema lo mandan los scripts de `db/init/`** (`01-schema.sql` tablas, `02-data.sql` datos de ejemplo), montados en `/docker-entrypoint-initdb.d`. Hibernate no crea ni modifica tablas. Un cambio de esquema se hace en `db/init/` y en la entidad a la vez.
- **La aplicación arranca aunque MySQL esté caído**: `ddl-auto: none` y Hibernate no lee los metadatos JDBC al arrancar (`hibernate.boot.allow_jdbc_metadata_access: false`, con producto y versión de MySQL fijos en `spring.jpa.properties`). Al terminar de arrancar, `DatabaseStartupCheck` conecta y valida el esquema con el `SchemaManager` de JPA: escribe `INFO` si todo va bien y `ERROR` si no conecta o el esquema no encaja, sin parar la aplicación. Mientras MySQL no responde, las peticiones que lo usan devuelven 503 (en unos 5 s como mucho: `hikari.connection-timeout` y `connectTimeout`), `/actuator/health` muestra `db` en `DOWN` y la conexión se reintenta en cada petición.
- En los tests sí se exige `ddl-auto: validate` (propiedad de Surefire en el `pom.xml`): un esquema que no encaja hace fallar el arranque del contexto.
- Los scripts **solo se ejecutan con el volumen vacío**: para aplicar cambios sobre una base existente hay que ejecutarlos a mano o recrear con `docker compose down -v`.
- Modelo: `species` 1→N `breed` 1→N `pet`. `pet` guarda `species_id` y un `breed_id` opcional (NULL = mestizo). La FK compuesta `pet(breed_id, species_id) → breed(id, species_id)` impide asignar una raza de otra especie; `PetService` lo comprueba antes para devolver un 400 claro.
- Las columnas `TINYINT UNSIGNED` se mapean como `Integer` con `@JdbcTypeCode(SqlTypes.TINYINT)`; las fechas que rellena MySQL, con `@Generated` e `insertable/updatable = false`.
- Zona horaria: `pet-mysql` corre en Europe/Madrid. El driver se fuerza a UTC (`spring.datasource.hikari.data-source-properties`: `connectionTimeZone=UTC`, `forceConnectionTimeZoneToSession=true`); sin ello los `Instant` salen desplazados. El MySQL de los tests usa la misma zona para detectarlo (`laFechaDeCreacionEsElInstanteReal`).
- La collation `utf8mb4_0900_ai_ci` hace que las comparaciones de nombres ignoren mayúsculas y acentos (unicidad de nombres y búsqueda de mascotas por nombre).
- Ids de los datos de ejemplo: las especies son fijas (Perro 1, Gato 2, Conejo 3), pero **los ids de razas y mascotas dependen del orden de inserción** y no coinciden entre bases. En tests y pruebas manuales, buscarlas por nombre.

### Acentos desde Windows

- Los scripts SQL empiezan con `SET NAMES utf8mb4;`: sin ello el entrypoint de Docker los carga como latin1 y los acentos quedan doblemente codificados.
- No canalizar ficheros SQL desde PowerShell hacia `docker exec -i ... mysql` (PowerShell recodifica el texto, `é` → `Ã©`). Ejecutarlos dentro del contenedor, donde ya están montados:

  ```bash
  docker exec pet-mysql sh -c 'cat /docker-entrypoint-initdb.d/01-schema.sql | mysql --default-character-set=utf8mb4 -upet -ppet pet'
  ```

- Con `curl` desde Git Bash, un cuerpo JSON con acentos pasado con `-d` llega mal codificado y la API responde 400. Enviarlo desde un fichero UTF-8 (`--data-binary @fichero.json`) o probar desde Swagger UI.

## Logging

- **Log4j2**, no Logback: `spring-boot-starter-logging` está excluido de `spring-boot-starter` (al ser dependencia directa, vale para todos los starters). La configuración es `src/main/resources/log4j2-spring.xml`, con el mismo formato que el proyecto `notification-consumer`. Se llama `-spring` para que la cargue Spring Boot tras leer `application.yaml` y sigan funcionando `logging.level.*`.
- Formato de línea: `2026-12-11T12:16:07.444-05:00 INFO  [hilo] [requestId] c.d.p.l.RequestIdFilter:48 - mensaje`, y la excepción en las líneas siguientes. `[]` fuera de una petición.
- Destinos: consola (nivel coloreado) y `logs/pet.log` (sin colores, en `.gitignore`), que rota cada día o a los 10 MB a `pet-<fecha>-<n>.log.gz`, conservando 7. La carpeta se cambia con `-DLOG_PATH=...` o `logging.file.path`. En el XML la propiedad interna se llama `LOG_DIR` y no `LOG_PATH` (con el mismo nombre Log4j2 avisa de una referencia circular), y el nombre del fichero `LOG_NAME` (Spring Boot usa `LOG_FILE` para `logging.file.name`).
- **requestId**: la cabecera `X-Request-Id` si vale (1-64 caracteres `[A-Za-z0-9._:-]`) o un UUID. Sale en cada línea de la petición, en la cabecera de respuesta, en `requestId` de los Problem Details y en la cabecera AMQP `x-request-id`.
- Una línea INFO de acceso por petición (`GET /api/v1/species -> 200 (12 ms)`, sin query string); `/actuator/**` no la escribe.
- Envío a RabbitMQ: INFO al publicar y al confirmar (con el tiempo de espera); WARN con la causa en cada fallo, sin traza, porque `ApiExceptionHandler` la escribe una sola vez al responder 503.
- Nunca se escriben cuerpos de petición ni el contenido (`description`, `detail`) de los mensajes.

## Mensajería (RabbitMQ)

- **RabbitMQ no está en `compose.yaml`**: la aplicación usa el contenedor `rabbitmq` (imagen `rabbitmq:4-management`) que ya corre en la máquina, en `localhost:5672`. Consola de gestión en `http://localhost:15672`. Credenciales por defecto `guest`/`guest`; otro usuario se pasa con las variables `RABBITMQ_USERNAME` y `RABBITMQ_PASSWORD`.
- **No usar `docker stop rabbitmq`** si el contenedor se creó con `--rm`: pararlo lo borra junto con sus datos. Para simular una caída, `docker pause rabbitmq` / `docker unpause rabbitmq`; para arrancar sin broker, `./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.rabbitmq.port=5999`.
- Destino en `pet.messaging.*` (`MessagingProperties`): exchange `notify.exchange` (direct), cola `notify.messages` y routing key `notify.message`, más `confirm-timeout` (5 s). La aplicación declara exchange, cola y binding al conectar (`RabbitAdmin`); no hace falta crearlos a mano.
- `POST /api/v1/messages` recibe `{description, detail}` y publica `{id, description, detail}` con un `id` UUID generado, que es también el `message-id` AMQP y lo que devuelve el 202. El mensaje es JSON UTF-8 y persistente.
- `spring.rabbitmq.connection-timeout: 5s`: sin él, un broker que no responde (en vez de rechazar la conexión) bloquea cada envío y el arranque hasta 60 s. El peor caso de un POST es `connection-timeout` + `confirm-timeout`.
- Solo se responde 202 si el broker confirma el mensaje y lo ha enrutado a una cola (`publisher-confirm-type: correlated`, `publisher-returns`, `template.mandatory`). Si no, 503. Si la confirmación llega tarde, el cliente recibe 503 aunque el mensaje esté en la cola: un reintento lo duplica (los consumidores pueden descartarlo por el `id`).
- La aplicación arranca sin RabbitMQ: `RabbitConnectionCheck` escribe un `ERROR` en el log, `/actuator/health` muestra `rabbit` en `DOWN` y la conexión se reintenta en cada envío.
- En Spring Boot 4 el starter es `spring-boot-starter-rabbitmq`: `spring-boot-starter-amqp` es el cliente genérico de AMQP 1.0 y no trae `RabbitTemplate`.
- Si se publica durante una petición HTTP, el mensaje lleva la cabecera `x-request-id` con su requestId, para que el consumidor continúe la traza.
- El mensaje publicado lleva dos cabeceras internas de Spring AMQP, `spring_returned_message_correlation` y `spring_listener_return_correlation`, que añade `RabbitTemplate` para correlacionar los returns. Los consumidores pueden ignorarlas.
- Para ver los mensajes: consola → *Queues* → `notify.messages` → *Get messages*. Muestra primero el más antiguo y, por defecto, solo uno; con *Ack Mode* "Nack message requeue true" no se consumen.

## Tests

Un test por capa para cada recurso (especies, razas, mascotas, mensajes; los mensajes no tienen repositorio):

| Capa | Clase | Tipo |
|---|---|---|
| repository | `*RepositoryTest` | Integración contra MySQL (Testcontainers) con los datos de `db/init/` |
| dto | `*RequestValidationTest` | Unitario: anotaciones de validación con un `Validator`, sin Spring |
| service | `*ServiceTest` | Unitario con Mockito (repositorios mockeados) |
| controller | `*ControllerTest` | `@WebMvcTest` + `@MockitoBean` del servicio: HTTP, JSON y errores |
| messaging | `RabbitMessagePublisherTest`, `RabbitMessagingConfigTest`, `RabbitConnectionCheckTest` | Unitario con la conexión mockeada (`RabbitTemplate`, o `ConnectionFactory`/`Connection`/`Channel`): sin broker |
| messaging | `RabbitMessagingTopologyTest` | Integración: topología declarada en un RabbitMQ real (Testcontainers) |
| logging | `RequestIdsTest`, `RequestIdFilterTest` | Unitario: petición y respuesta simuladas, sin Spring |
| api | `*ApiTest`, `OpenApiDocsTest` | Extremo a extremo: `@SpringBootTest` + MockMvc + MySQL y RabbitMQ reales (`LogFormatApiTest` y `RequestIdApiTest` comprueban el log real) |

- Los tests de integración importan `TestcontainersConfiguration` (`@ServiceConnection` para MySQL y RabbitMQ) y los de base de datos son `@Transactional`: cada test se deshace al terminar, así que pueden asumir los datos de ejemplo intactos. Los mensajes no se deshacen: `MessageApiTest` y `RabbitMessagingTopologyTest` vacían la cola antes de cada test.
- Los tests unitarios de RabbitMQ no abren conexiones reales: se mockea la conexión. Los de Testcontainers son un complemento.
- **Trazas en tests unitarios**: con `LogCapture` (`@RegisterExtension final LogCapture logs = LogCapture.of(Clase.class)`), que captura en memoria nivel, mensaje, MDC y excepción. Sin Spring, Log4j2 no carga `log4j2-spring.xml` y solo muestra ERROR, así que `OutputCaptureExtension` no vería INFO/WARN. En tests con `@SpringBootTest` sí se usa `OutputCaptureExtension` (la consola tiene `follow="true"`) y los códigos de color pueden aparecer en la salida. No hay `log4j2-test.xml` a propósito: Spring Boot lo usaría en lugar de la configuración real.
- Los tests escriben el log en `target/logs` (`LOG_PATH` en Surefire), no en `logs/`.
- Los de extremo a extremo se llaman `*ApiTest` y no `*IT` porque Surefire solo ejecuta `*Test`.
- En Spring Boot 4, MockMvc está en `spring-boot-starter-webmvc-test` y las anotaciones `@WebMvcTest`/`@AutoConfigureMockMvc` en `org.springframework.boot.webmvc.test.autoconfigure`.

## Versión y Actuator

- La versión sale del `pom.xml` vía el goal `build-info` de `spring-boot-maven-plugin`, que genera `META-INF/build-info.properties` (con `time = ${maven.build.timestamp}`, porque el parent fija `project.build.outputTimestamp` a 1980). Spring crea con él el bean `BuildProperties`, que usan el log de arranque (`StartupVersionLogger`), `/actuator/info` y el documento OpenAPI. Si el fichero no existe (p. ej. compilando solo con IntelliJ sin pasar por Maven), el log avisa y OpenAPI muestra la versión "desconocida", sin fallar.
- Actuator expone `/actuator/health` y `/actuator/info` (build, java, os) en el puerto 8080.
- Cambios de versión según SemVer, registrados en `CHANGELOG.md` (Keep a Changelog).

## Maven e IntelliJ

- El wrapper descarga Maven 3.10.2. Si IntelliJ usa el wrapper para importar el proyecto falla con `Guice/MissingImplementation ... ArtifactHandlerManager`; se resuelve configurando IntelliJ con *Maven home path = Bundled (Maven 3)*. Desde línea de comandos el wrapper funciona.
- Lombok se registra explícitamente como annotation processor en `maven-compiler-plugin` (compile y testCompile). Los warnings de `sun.misc.Unsafe` que emite Lombok con Java 25 son esperables. Si un error de compilación ajeno a Lombok aparece junto a muchos "cannot find symbol" de getters, arreglar primero ese error: los demás son consecuencia.

## OpenSpec

El proyecto usa OpenSpec (`openspec/`, schema `spec-driven`). Los artefactos se escriben en español, manteniendo en inglés los encabezados estructurales y las palabras SHALL/MUST (ver `openspec/config.yaml`). Los cambios se planifican en `openspec/changes/<nombre>/` antes de implementarlos; al archivarlos, sus specs pasan a `openspec/specs/`.
