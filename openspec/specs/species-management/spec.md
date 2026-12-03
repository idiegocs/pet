# species-management Specification

## Purpose

Permite a los clientes de la API mantener el catálogo de especies de animales (perro, gato, conejo...) que clasifica a razas y mascotas.

## Requirements

### Requirement: Representación de una especie
Toda respuesta que devuelva una especie SHALL incluir `id`, `name` y `createdAt` (ISO 8601).

#### Scenario: Consultar la especie Perro
- **WHEN** el cliente consulta la especie Perro
- **THEN** la respuesta incluye su `id`, `name` = "Perro" y `createdAt`

### Requirement: Listar especies
`GET /api/v1/species` SHALL devolver 200 con las especies paginadas según las convenciones de listado de la API, ordenadas por `name` por defecto.

#### Scenario: Listado por defecto
- **WHEN** el cliente llama a `GET /api/v1/species`
- **THEN** recibe 200 con Conejo, Gato y Perro, en ese orden

### Requirement: Consultar una especie
`GET /api/v1/species/{id}` SHALL devolver 200 con la especie, o 404 si no existe.

#### Scenario: Especie inexistente
- **WHEN** el cliente pide un id de especie que no existe
- **THEN** recibe 404

### Requirement: Crear una especie
`POST /api/v1/species` SHALL crear una especie a partir de `name` y responder 201 con la especie creada y la cabecera `Location` apuntando a su URL.

#### Scenario: Alta correcta
- **WHEN** el cliente envía `{"name":"Hurón"}`
- **THEN** recibe 201, la cabecera `Location` con `/api/v1/species/{id}` y la especie creada

### Requirement: Actualizar una especie
`PUT /api/v1/species/{id}` SHALL cambiar el `name` de la especie y responder 200 con la especie actualizada, o 404 si no existe.

#### Scenario: Renombrar una especie
- **WHEN** el cliente envía `{"name":"Gato doméstico"}` a la especie Gato
- **THEN** recibe 200 con el nombre nuevo y sus razas y mascotas siguen asociadas a ella

#### Scenario: Actualizar especie inexistente
- **WHEN** el cliente envía un `PUT` a un id de especie que no existe
- **THEN** recibe 404

### Requirement: Validación de una especie
Al crear o actualizar, la API MUST rechazar con 400 un `name` ausente, vacío o de más de 50 caracteres.

#### Scenario: Nombre vacío
- **WHEN** el cliente crea una especie con `name` = ""
- **THEN** recibe 400 y el error indica el campo `name`

### Requirement: Nombre de especie único
Dos especies MUST NOT tener el mismo nombre, sin distinguir mayúsculas ni acentos. Crear o renombrar una especie con un nombre ya usado por otra SHALL responder 409.

#### Scenario: Especie duplicada
- **WHEN** el cliente crea una especie con `name` = "perro"
- **THEN** recibe 409 indicando que la especie ya existe

#### Scenario: Mantener su propio nombre
- **WHEN** el cliente actualiza una especie enviando el mismo nombre que ya tiene
- **THEN** recibe 200

### Requirement: Eliminar una especie
`DELETE /api/v1/species/{id}` SHALL borrar la especie y responder 204 si no tiene razas ni mascotas asociadas, o 404 si no existe.

#### Scenario: Borrar especie sin dependientes
- **WHEN** el cliente borra una especie recién creada sin razas ni mascotas
- **THEN** recibe 204 y una consulta posterior a ese id devuelve 404

### Requirement: No borrar especies en uso
Si la especie tiene razas o mascotas asociadas, `DELETE /api/v1/species/{id}` MUST NOT borrarla y SHALL responder 409 indicando cuántas razas y mascotas dependen de ella.

#### Scenario: Borrar especie con razas y mascotas
- **WHEN** el cliente borra la especie Perro
- **THEN** recibe 409, el mensaje indica el número de razas y mascotas asociadas, y la especie sigue existiendo
