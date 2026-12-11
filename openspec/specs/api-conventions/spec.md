# api-conventions Specification

## Purpose

Define el comportamiento común a todos los endpoints de la API REST (formato de errores, paginación de listados y documentación), para que los clientes lo traten de forma uniforme.

## Requirements

### Requirement: Formato de errores
Toda respuesta de error de la API (4xx y 5xx) SHALL usar el formato Problem Details (RFC 9457) con `Content-Type: application/problem+json` e incluir al menos `status`, `title` y `detail`.

#### Scenario: Recurso inexistente
- **WHEN** el cliente pide `GET /api/v1/pets/999999`
- **THEN** recibe 404 con `Content-Type: application/problem+json` y un `detail` que identifica el recurso no encontrado

#### Scenario: JSON mal formado
- **WHEN** el cliente envía un cuerpo que no es JSON válido a `POST /api/v1/pets`
- **THEN** recibe 400 en formato Problem Details

#### Scenario: Método no permitido
- **WHEN** el cliente envía `PATCH /api/v1/pets/{id}`
- **THEN** recibe 405 en formato Problem Details

### Requirement: Detalle de errores de validación
Cuando una petición se rechaza con 400 por datos inválidos, el Problem Details MUST incluir una propiedad `errors` con un elemento por cada campo inválido, con `field` y `message`.

#### Scenario: Varios campos inválidos
- **WHEN** el cliente crea una mascota sin `name` y con `weightKg` = -1
- **THEN** recibe 400 y `errors` contiene una entrada para `name` y otra para `weightKg`

### Requirement: Códigos de estado
La API SHALL usar: 200 en consultas y actualizaciones correctas, 201 en creaciones (con cabecera `Location`), 204 en borrados, 400 para datos inválidos o referencias inexistentes en el cuerpo, 404 cuando el recurso de la ruta no existe y 409 cuando la operación choca con datos existentes (duplicados o registros dependientes).

#### Scenario: Conflicto por dependientes
- **WHEN** el cliente borra una especie que tiene mascotas
- **THEN** recibe 409, no 400 ni 500

### Requirement: Códigos de estado de operaciones asíncronas
Además de los códigos generales, la API SHALL responder 202 cuando acepta una petición que se completa de forma asíncrona (envío de mensajes) y 503 cuando un servicio externo necesario (el broker de mensajería) no está disponible o no confirma la operación.

#### Scenario: Mensaje aceptado
- **WHEN** el cliente envía un mensaje válido a `POST /api/v1/messages` y el broker lo confirma
- **THEN** recibe 202, no 200 ni 201

#### Scenario: Broker no disponible
- **WHEN** el cliente envía un mensaje válido con el broker de mensajería parado
- **THEN** recibe 503 en formato Problem Details, no 500

### Requirement: Paginación de listados
Los endpoints de listado SHALL aceptar `page` (desde 0, por defecto 0), `size` (por defecto 20, máximo 100) y `sort` (`campo,asc|desc`), y devolver `content` con los elementos y `page` con `number`, `size`, `totalElements` y `totalPages`.

#### Scenario: Metadatos de página
- **WHEN** el cliente llama a `GET /api/v1/breeds?page=0&size=3`
- **THEN** recibe 3 razas en `content` y `page` con `size` = 3, `number` = 0, `totalElements` = 8 y `totalPages` = 3

#### Scenario: Tamaño de página excesivo
- **WHEN** el cliente pide `size=500`
- **THEN** recibe como máximo 100 elementos

#### Scenario: Página fuera de rango
- **WHEN** el cliente pide una página posterior a la última
- **THEN** recibe 200 con `content` vacío y los totales correctos

### Requirement: Documentación interactiva
La aplicación SHALL publicar la especificación OpenAPI de la API en `/v3/api-docs` y una interfaz Swagger UI en `/swagger-ui.html` que liste todos los endpoints de especies, razas, mascotas y mensajes y permita probarlos.

#### Scenario: Abrir Swagger UI
- **WHEN** el usuario abre `/swagger-ui.html` en el navegador
- **THEN** ve los endpoints de `/api/v1/species`, `/api/v1/breeds`, `/api/v1/pets` y `/api/v1/messages`, con sus esquemas de petición y respuesta

### Requirement: Normalización de textos
Los textos de las peticiones MUST recortarse (espacios de los extremos) antes de validarlos y guardarlos, de modo que los límites de longitud se apliquen al valor guardado. Los textos opcionales que queden en blanco MUST guardarse como `null`.

#### Scenario: Nombre con espacios
- **WHEN** el cliente crea una mascota con `name` = "  Kira  "
- **THEN** recibe 201 y la mascota se llama "Kira"

#### Scenario: Microchip en blanco
- **WHEN** el cliente crea una mascota con `microchip` formado solo por espacios
- **THEN** recibe 201 y la mascota tiene `microchip` = `null`

### Requirement: Fechas en UTC
Las fechas con hora de las respuestas (`createdAt`, `updatedAt`) MUST expresarse en UTC (ISO 8601 con `Z`) y corresponder al instante real del cambio, sea cual sea la zona horaria de MySQL o de la aplicación.

#### Scenario: Alta reciente
- **WHEN** el cliente crea un recurso
- **THEN** su `createdAt` coincide con la hora UTC actual

### Requirement: Cabecera X-Request-Id
Toda respuesta de la API, correcta o de error, SHALL incluir la cabecera `X-Request-Id` con el identificador de la petición: el que envió el cliente en `X-Request-Id` si era válido, o uno generado por la aplicación.

#### Scenario: Identificador generado
- **WHEN** el cliente llama a `GET /api/v1/species` sin cabecera `X-Request-Id`
- **THEN** recibe 200 con una cabecera `X-Request-Id` que contiene un UUID

#### Scenario: Identificador del cliente
- **WHEN** el cliente llama a `GET /api/v1/species` con `X-Request-Id: pedido-42`
- **THEN** la respuesta trae `X-Request-Id: pedido-42`

#### Scenario: Respuesta de error
- **WHEN** el cliente pide `GET /api/v1/pets/999999`
- **THEN** recibe 404 con cabecera `X-Request-Id`

### Requirement: requestId en los errores
Todo Problem Details que devuelva la API SHALL incluir la propiedad `requestId` con el mismo valor que la cabecera `X-Request-Id` de la respuesta, para que el cliente pueda citarlo al reportar el error.

#### Scenario: Recurso inexistente
- **WHEN** el cliente pide `GET /api/v1/pets/999999` con `X-Request-Id: pedido-42`
- **THEN** recibe 404 en formato Problem Details con `requestId` = "pedido-42"

#### Scenario: Error de validación
- **WHEN** el cliente crea una mascota sin `name`
- **THEN** el Problem Details incluye `errors` y `requestId`

#### Scenario: Error de Spring MVC
- **WHEN** el cliente envía `PATCH /api/v1/pets/{id}`
- **THEN** recibe 405 en formato Problem Details con `requestId`
