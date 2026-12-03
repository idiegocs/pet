# Tasks

Regla de este plan: cada tarea es un commit. Al terminarla, `./mvnw test` pasa completo y hay algo nuevo que se puede probar (con un test automático y, cuando aplica, a mano).

## 1. Conexión a la base de datos

- [x] 1.1 Añadir al `pom.xml` `spring-boot-starter-data-jpa`, `spring-boot-starter-validation` y `springdoc-openapi-starter-webmvc-ui` (compatible con Spring Boot 4.2), y en test `spring-boot-starter-webmvc-test`, `spring-boot-testcontainers`, `testcontainers-mysql` y `testcontainers-junit-jupiter`; configurar en `application.yaml` `spring.datasource` (`jdbc:mysql://localhost:3306/pet`, `pet`/`pet`), `ddl-auto: validate` y `open-in-view: false`; crear `TestcontainersConfiguration` (MySQL 8.4 con `@ServiceConnection`, inicializado con `db/init/01-schema.sql` y `02-data.sql`) y aplicarla a `PetApplicationTests`. Verificar: `./mvnw test` pasa sin depender de `pet-mysql`, y a mano la aplicación arranca contra `pet-mysql` (`docker compose up -d --wait` + `./mvnw spring-boot:run`) y `/actuator/health` responde `UP`

## 2. Especies (incluye la base común de errores y paginación)

- [x] 2.1 Crear `entity/Species` y `repository/SpeciesRepository` (con comprobación de nombre duplicado excluyendo un id). Verificar con un test de repositorio que lee las 3 especies de los datos de ejemplo y que detecta "perro" como duplicado de "Perro"
- [ ] 2.2 Crear en `exception/` `NotFoundException`, `InvalidReferenceException` y `ConflictException`; `dto/SpeciesRequest` (anotaciones de validación), `dto/SpeciesResponse` y `dto/NamedRef`; y `service/SpeciesService` (listar, consultar, crear, actualizar, eliminar; nombre único → conflicto; borrado con razas o mascotas → conflicto con los recuentos). Verificar con un test de servicio: id inexistente → `NotFoundException`, "perro" duplicado → `ConflictException`, borrar Perro → `ConflictException` con los recuentos, y renombrar manteniendo su propio nombre funciona
- [ ] 2.3 Crear `exception/ApiExceptionHandler` (ProblemDetail; propiedad `errors` en validación; 409 genérico para `DataIntegrityViolationException`), la configuración de páginas como `PagedModel` con `default-page-size: 20` y `max-page-size: 100`, y `controller/SpeciesController` en `/api/v1/species`. Verificar con tests HTTP todos los escenarios de `specs/species-management` y los de formato de errores de `specs/api-conventions` (404, JSON mal formado, 405); a mano, `curl localhost:8080/api/v1/species`

## 3. Razas

- [ ] 3.1 Crear el enum `entity/BreedSize`, `entity/Breed` (`species` lazy y `updatable = false`) y `repository/BreedRepository` con `JpaSpecificationExecutor`, ajustando el tipo del `ENUM` sin tocar el SQL si `validate` lo pide. Verificar con un test de repositorio que lee Beagle con `size` = `MEDIUM` y su especie Perro, y que filtra las razas de Gato
- [ ] 3.2 Crear `dto/BreedRequest` (anotaciones, incluido `@AssertTrue` mínimo ≤ máximo), `dto/BreedResponse` y `service/BreedService` (especie inexistente → referencia inválida; cambio de especie → referencia inválida; nombre único por especie → conflicto; borrado con mascotas → conflicto con el recuento). Verificar con un test de servicio cada una de esas reglas
- [ ] 3.3 Crear `controller/BreedController` en `/api/v1/breeds` con filtro `speciesId`. Verificar con tests HTTP todos los escenarios de `specs/breed-management` y los de paginación de `specs/api-conventions` (`size=3`, `size=500`, página fuera de rango); a mano, `curl "localhost:8080/api/v1/breeds?speciesId=2"`

## 4. Mascotas

- [ ] 4.1 Crear el enum `entity/Sex`, `entity/Pet` (`species` y `breed` lazy; `createdAt`/`updatedAt` generados por MySQL) y `repository/PetRepository` con `JpaSpecificationExecutor` y `@EntityGraph`. Verificar con un test de repositorio que lee a Toby con su especie y raza, a Canela sin raza, y que la búsqueda por microchip duplicado funciona
- [ ] 4.2 Crear `dto/PetRequest` (anotaciones), `dto/PetResponse` y `service/PetService` (listar con filtros `speciesId`, `breedId` y `name` parcial; consultar; crear con valores por defecto de `sex` y `sterilized`; actualizar; eliminar; especie inexistente o raza de otra especie → referencia inválida; microchip duplicado → conflicto). Verificar con un test de servicio los filtros, los valores por defecto y cada regla
- [ ] 4.3 Crear `controller/PetController` en `/api/v1/pets`. Verificar con tests HTTP todos los escenarios de `specs/pet-management` y el de varios campos inválidos de `specs/api-conventions`; a mano, `curl "localhost:8080/api/v1/pets?name=lu"`

## 5. Documentación e integración

- [ ] 5.1 Añadir en `config/` un bean `OpenAPI` con título y versión (de `BuildProperties`). Verificar con un test que `/v3/api-docs` responde 200 e incluye `/api/v1/species`, `/api/v1/breeds` y `/api/v1/pets`; a mano, abrir `http://localhost:8080/swagger-ui.html`
- [ ] 5.2 Con `pet-mysql` y la aplicación arrancada, recorrer con `curl` o Swagger UI un ciclo completo (crear especie, raza y mascota; consultar; actualizar; intentar borrar la especie y recibir 409; borrar mascota, raza y especie) y verificar que las respuestas coinciden con las specs
- [ ] 5.3 Actualizar `CLAUDE.md`: estructura en capas y regla de dependencias, que arranque y tests requieren MySQL/Docker, `ddl-auto: validate` con el esquema en `db/init/`, URL de Swagger UI y cómo ejecutar los tests de una capa; eliminar la nota de que la aplicación no está conectada a MySQL. Verificar que los comandos documentados funcionan tal como están escritos
- [ ] 5.4 Subir la versión del `pom.xml` según SemVer de `0.0.1-SNAPSHOT` a `0.1.0` (MINOR: funcionalidad nueva compatible) y crear `CHANGELOG.md` con formato Keep a Changelog: sección `[Unreleased]` vacía y sección `[0.1.0]` con fecha y las novedades de este cambio en `Added` (conexión a MySQL, API REST de especies, razas y mascotas, errores Problem Details, paginación, Swagger UI) y `Changed` (la aplicación y los tests requieren MySQL/Docker). Verificar que tras `./mvnw package` el log de arranque y `/actuator/info` muestran la versión `0.1.0`

## Workflow follow-up

- Archivar el cambio con `/openspec-archive-change` tras revisarlo, para pasar las specs `species-management`, `breed-management`, `pet-management` y `api-conventions` a `openspec/specs/`.
