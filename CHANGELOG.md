# Changelog

Todos los cambios relevantes de este proyecto se documentan en este fichero.

El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/)
y el proyecto usa [Versionado Semántico](https://semver.org/lang/es/).

## [Unreleased]

## [0.4.0] - 2026-12-14

### Added

- Comprobación de la base de datos al arrancar: `INFO` con el producto, la versión y la URL si conecta, y validación del esquema contra las entidades. Si MySQL no responde o el esquema no encaja se escribe un `ERROR` en el log, sin impedir el arranque.

### Changed

- La aplicación arranca aunque MySQL esté caído: Hibernate ya no se conecta al arrancar para elegir el dialecto ni valida el esquema con `ddl-auto: validate` (lo hace la comprobación anterior; los tests siguen usando `validate`). La conexión se reintenta en cada petición y `/actuator/health` muestra `db` en `DOWN` mientras tanto.
- Con la base de datos caída, las peticiones que la usan responden `503` en formato Problem Details, sin detalles internos, en lugar de `500`. La espera máxima para obtener una conexión baja de 30 s a 5 s.

## [0.3.0] - 2026-12-11

### Added

- Identificador de petición (requestId): se toma de la cabecera `X-Request-Id` si es válida (1-64 caracteres entre letras, dígitos, `.`, `_`, `:` y `-`) o se genera un UUID. Aparece en cada línea de log de la petición y se devuelve en la cabecera `X-Request-Id` de toda respuesta.
- Los errores Problem Details incluyen la propiedad `requestId`.
- Una línea de log por petición con método, ruta, estado y duración (`GET /api/v1/species -> 200 (12 ms)`), salvo en `/actuator/**`.
- Log del envío a RabbitMQ: inicio de la publicación y confirmación con su tiempo de espera, o un `WARN` con la causa del fallo. El contenido del mensaje no se escribe en el log.
- Los mensajes publicados durante una petición llevan la cabecera AMQP `x-request-id` con su requestId; el cuerpo no cambia.
- Fichero de log `logs/pet.log` (carpeta configurable con `LOG_PATH` o `logging.file.path`), que rota cada día o a los 10 MB y conserva 7 ficheros comprimidos.

### Changed

- Log4j2 en lugar de Logback, con un formato de línea nuevo, igual que el de `notification-consumer`: `fecha NIVEL [hilo] [requestId] logger:línea - mensaje`.

## [0.2.0] - 2026-12-10

### Added

- Envío de mensajes a RabbitMQ con `POST /api/v1/messages`:
  - el cuerpo es `{description, detail}`: `description` obligatoria (se recorta, máximo 255 caracteres) y `detail` un objeto JSON libre con al menos una propiedad;
  - se publica `{id, description, detail}` como JSON UTF-8 persistente, con un `id` (UUID) generado por la aplicación que es también el `message-id` AMQP;
  - responde `202 Accepted` con el `id` solo cuando el broker confirma el mensaje y lo ha llevado a una cola; si no, `503` en formato Problem Details;
  - un cuerpo inválido responde `400` con `errors[]` en `description` o `detail`.
- La aplicación crea al conectar el exchange `notify.exchange` (direct), la cola `notify.messages` (ambos durables) y su binding con la routing key `notify.message`. Los nombres y la espera máxima de confirmación (5 s) se configuran en `pet.messaging.*`.
- Componente de publicación desacoplado: el resto de la aplicación publica a través de `MessagePublisher`, sin depender de RabbitMQ.
- Aviso en el log al arrancar: `INFO` si conecta con RabbitMQ y `ERROR` si no, sin impedir el arranque.
- Tests de la mensajería: unitarios con la conexión a RabbitMQ mockeada, e integración y extremo a extremo con RabbitMQ en Testcontainers.

### Changed

- Enviar mensajes requiere RabbitMQ en `localhost:5672` (credenciales `guest`/`guest` por defecto, o `RABBITMQ_USERNAME` y `RABBITMQ_PASSWORD`). La aplicación arranca y el resto de la API funciona sin él.
- Los tests de integración necesitan también la imagen de RabbitMQ.
- `/actuator/health` muestra el estado de cada componente, incluido `rabbit`; con RabbitMQ caído el estado global es `DOWN`.
- La cobertura mínima del 80 % se exige también en los paquetes `messaging`.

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
