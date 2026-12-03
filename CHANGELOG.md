# Changelog

Todos los cambios relevantes de este proyecto se documentan en este fichero.

El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/)
y el proyecto usa [Versionado Semántico](https://semver.org/lang/es/).

## [Unreleased]

## [0.1.0] - 2026-12-03

### Added

- Conexión a MySQL con Spring Data JPA. El esquema sigue definido en `db/init/` e Hibernate solo lo valida al arrancar (`ddl-auto: validate`).
- API REST de especies en `/api/v1/species`: alta, consulta, listado, modificación y borrado. Los nombres son únicos sin distinguir mayúsculas ni acentos, y no se puede borrar una especie con razas o mascotas.
- API REST de razas en `/api/v1/breeds`, con filtro por especie. Los nombres son únicos dentro de cada especie, la especie de una raza no se puede cambiar, la esperanza de vida mínima no puede superar a la máxima y no se puede borrar una raza con mascotas.
- API REST de mascotas en `/api/v1/pets`:
  - filtros combinables por especie, raza y nombre parcial;
  - valores por defecto para `sex` y `sterilized`;
  - la raza, si se indica, tiene que ser de la especie;
  - el microchip es único;
  - una mascota sí puede cambiar de especie.
- Errores en formato Problem Details (RFC 9457) con `errors[]` por campo inválido; también para valores de tipo incorrecto, como un enum desconocido o texto en un campo numérico.
- Listados paginados (`page`, `size` por defecto 20 y máximo 100, `sort`) con los metadatos de página.
- Documentación OpenAPI en `/v3/api-docs` y Swagger UI en `/swagger-ui.html`, con la versión de la aplicación.
- Tests por capa:
  - repositorios y extremo a extremo contra MySQL con Testcontainers;
  - servicios con Mockito;
  - controladores con `@WebMvcTest`;
  - validación de los DTOs.
- Cobertura con JaCoCo: `./mvnw verify` falla si `service`, `controller` o `exception` bajan del 80 % de líneas.
- `CHANGELOG.md`.

### Changed

- La aplicación necesita MySQL para arrancar (`docker compose up -d --wait`), y los tests de integración necesitan Docker.
- Las fechas con hora se devuelven en UTC y corresponden al instante real, aunque MySQL esté en otra zona horaria.
- Los textos de las peticiones se recortan antes de validarlos, y los opcionales en blanco se guardan como `null`.

### Fixed

- Los scripts de `db/init/` fijan `SET NAMES utf8mb4`: al crear una base nueva, los acentos ya no quedan doblemente codificados.
