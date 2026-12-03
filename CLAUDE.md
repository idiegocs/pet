# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Proyecto

API REST de gestión de mascotas (`com.dc.pet`): CRUD de especies, razas y mascotas sobre MySQL. Java 25, Spring Boot 4.2, Spring Data JPA (Hibernate 7), Bean Validation, springdoc-openapi, Maven (wrapper), Lombok, MySQL 8.4.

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
./mvnw spring-boot:run                           # arrancar la aplicación (necesita pet-mysql levantado)

docker compose up -d --wait                      # levantar MySQL (contenedor pet-mysql)
docker compose down -v                           # borrar MySQL y sus datos (vuelve a ejecutar db/init al levantarlo)
docker exec -it pet-mysql mysql -upet -ppet pet  # consola SQL
```

En PowerShell usar `.\mvnw.cmd` en lugar de `./mvnw`, con el argumento `-D` completo entre comillas: `.\mvnw.cmd test "-Dtest=*ServiceTest"`.

- **Docker es obligatorio** para arrancar la aplicación (usa `pet-mysql`) y para los tests de integración (Testcontainers levanta su propio MySQL 8.4 con `db/init/`, independiente de `pet-mysql`). Los tests unitarios (`*ServiceTest`, `*ControllerTest`, `*ValidationTest`) no lo necesitan.
- Swagger UI: `http://localhost:8080/swagger-ui.html` (especificación en `/v3/api-docs`).
- Cobertura: tras `./mvnw verify`, informe en `target/site/jacoco/index.html`. El build falla si los paquetes `service`, `controller` o `exception` bajan del 80 % de líneas (`jacoco.line.minimum` en el `pom.xml`).
- Si `./mvnw package` falla al reempaquetar el jar en Windows, suele ser porque hay una instancia de la aplicación usando `target/*.jar`: pararla.

## Arquitectura

Capas en `com.dc.pet`, con dependencias en un solo sentido: `controller → service → repository → entity`.

- `controller/`: endpoints `/api/v1/{species,breeds,pets}`. Solo trabajan con DTOs y llaman a un servicio; nunca usan repositorios ni devuelven entidades. Listados como `PagedModel` (`content` + `page`), orden por defecto con `@SortDefault` (no `@PageableDefault`, que fijaría el tamaño a 10 e ignoraría `default-page-size: 20`).
- `service/`: reglas de negocio y único sitio con `@Transactional` (`readOnly` a nivel de clase). Reciben y devuelven DTOs. Las reglas que dependen de datos (existencia, raza de la especie, unicidad, dependientes) van aquí, no en anotaciones.
- `repository/`: Spring Data JPA. Filtros opcionales con `Specification` (métodos estáticos en la propia interfaz) y `@EntityGraph` para cargar especie/raza sin consultas N+1.
- `entity/`: mapeo JPA del esquema existente.
- `dto/`: records `*Request` (validación con anotaciones que reflejan los tipos de columna; el constructor recorta los textos y pasa a null los opcionales en blanco, antes de validar; `OnCreate` es un grupo para campos obligatorios solo en el alta) y `*Response` con `from(entidad)`; `NamedRef(id, name)` incrusta especie/raza.
- `exception/`: `NotFoundException` (404), `InvalidReferenceException` (400), `ConflictException` (409) y `ApiExceptionHandler`, que devuelve todo error como Problem Details (RFC 9457) con `errors[]` (`field`, `message`) en los fallos de validación y de tipo (p. ej. enum inválido).
- `config/`: `StartupVersionLogger` y `OpenApiConfig`.

Las especificaciones de comportamiento están en `openspec/` (ver más abajo).

## Base de datos

- MySQL corre en Docker según `compose.yaml`: `localhost:3306`, base de datos `pet`, usuario `pet`/`pet` (root: `root`). Datos persistidos en el volumen `pet-mysql-data`.
- **El esquema lo mandan los scripts de `db/init/`** (`01-schema.sql` tablas, `02-data.sql` datos de ejemplo), montados en `/docker-entrypoint-initdb.d`. Hibernate usa `ddl-auto: validate`: no crea ni modifica tablas, solo comprueba al arrancar que las entidades encajan. Un cambio de esquema se hace en `db/init/` y en la entidad a la vez.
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

## Tests

Un test por capa para cada recurso (especies, razas, mascotas):

| Capa | Clase | Tipo |
|---|---|---|
| repository | `*RepositoryTest` | Integración contra MySQL (Testcontainers) con los datos de `db/init/` |
| dto | `*RequestValidationTest` | Unitario: anotaciones de validación con un `Validator`, sin Spring |
| service | `*ServiceTest` | Unitario con Mockito (repositorios mockeados) |
| controller | `*ControllerTest` | `@WebMvcTest` + `@MockitoBean` del servicio: HTTP, JSON y errores |
| api | `*ApiTest`, `OpenApiDocsTest` | Extremo a extremo: `@SpringBootTest` + MockMvc + MySQL real |

- Los tests de integración importan `TestcontainersConfiguration` (`@ServiceConnection`) y son `@Transactional`: cada test se deshace al terminar, así que pueden asumir los datos de ejemplo intactos.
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
