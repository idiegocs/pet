# Proposal

## Why

La base de datos MySQL ya contiene el modelo de mascotas (`species`, `breed`, `pet`) con datos de ejemplo, pero la aplicación no está conectada a ella ni ofrece ninguna forma de gestionarla: hoy solo se puede modificar con SQL a mano. Una API REST con CRUD completo para las tres tablas permite que clientes y pruebas manuales trabajen con los datos de forma segura, con validaciones coherentes con las reglas que ya impone el esquema.

## What Changes

- Conectar la aplicación a la base de datos MySQL existente sin modificar su esquema (el esquema sigue definido en `db/init/`).
- API REST de especies bajo `/api/v1/species`: listar, consultar, crear, actualizar y eliminar.
- API REST de razas bajo `/api/v1/breeds`: listar (filtrable por especie), consultar, crear, actualizar y eliminar.
- API REST de mascotas bajo `/api/v1/pets`: listar (filtrable por especie, raza y nombre), consultar, crear, actualizar y eliminar.
- Validación de entrada y errores uniformes en formato Problem Details (RFC 9457): 400 datos inválidos, 404 recurso inexistente, 409 conflicto (duplicados o borrado de un registro con dependientes).
- Documentación interactiva de la API con Swagger UI.

Decisiones de alcance:
- Borrar una especie o raza que tiene registros dependientes se rechaza con 409; no hay borrado en cascada ni desvinculación.
- La especie de una raza se fija al crearla y no puede cambiarse al actualizarla.
- Los listados son paginados (20 elementos por defecto, máximo 100).
- Actualización completa con `PUT`; no hay `PATCH`.
- Borrado definitivo (sin borrado lógico).
- Sin autenticación ni autorización.

## Capabilities

### New Capabilities
- `species-management`: alta, consulta, modificación y baja de especies vía API REST.
- `breed-management`: alta, consulta, búsqueda por especie, modificación y baja de razas vía API REST.
- `pet-management`: alta, consulta, búsqueda, modificación y baja de mascotas vía API REST, coherentes con especies y razas.
- `api-conventions`: comportamiento común a toda la API: formato de errores, paginación de listados y documentación interactiva.

### Modified Capabilities
<!-- Ninguna: no existen specs previas. -->

## Impact

- **Dependencias nuevas**: persistencia JPA, Bean Validation, springdoc-openapi (Swagger UI); en tests, Testcontainers con MySQL.
- **Configuración**: `application.yaml` gana la conexión a MySQL. La aplicación pasa a necesitar MySQL levantado (`docker compose up -d`) para arrancar, y los tests necesitan Docker.
- **Código**: nuevos paquetes `controller`, `service`, `entity`, `repository`, `dto` y `exception` en `com.dc.pet`.
- **API pública nueva**: `/api/v1/species`, `/api/v1/breeds`, `/api/v1/pets`, `/swagger-ui.html` y `/v3/api-docs`.
- **Base de datos**: sin cambios de esquema.
