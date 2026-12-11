# Spec Delta

## ADDED Requirements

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
