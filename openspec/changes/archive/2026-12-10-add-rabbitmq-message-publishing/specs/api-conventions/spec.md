# Spec Delta

## ADDED Requirements

### Requirement: Códigos de estado de operaciones asíncronas
Además de los códigos generales, la API SHALL responder 202 cuando acepta una petición que se completa de forma asíncrona (envío de mensajes) y 503 cuando un servicio externo necesario (el broker de mensajería) no está disponible o no confirma la operación.

#### Scenario: Mensaje aceptado
- **WHEN** el cliente envía un mensaje válido a `POST /api/v1/messages` y el broker lo confirma
- **THEN** recibe 202, no 200 ni 201

#### Scenario: Broker no disponible
- **WHEN** el cliente envía un mensaje válido con el broker de mensajería parado
- **THEN** recibe 503 en formato Problem Details, no 500

## MODIFIED Requirements

### Requirement: Documentación interactiva
La aplicación SHALL publicar la especificación OpenAPI de la API en `/v3/api-docs` y una interfaz Swagger UI en `/swagger-ui.html` que liste todos los endpoints de especies, razas, mascotas y mensajes y permita probarlos.

#### Scenario: Abrir Swagger UI
- **WHEN** el usuario abre `/swagger-ui.html` en el navegador
- **THEN** ve los endpoints de `/api/v1/species`, `/api/v1/breeds`, `/api/v1/pets` y `/api/v1/messages`, con sus esquemas de petición y respuesta
