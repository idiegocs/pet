# breed-management Specification

## Purpose

Permite a los clientes de la API mantener el catálogo de razas de cada especie, con sus datos descriptivos (tamaño, origen, esperanza de vida).

## Requirements

### Requirement: Representación de una raza
Toda respuesta que devuelva una raza SHALL incluir `id`, `species` (con `id` y `name`), `name`, `size`, `originCountry`, `lifeExpectancyMin`, `lifeExpectancyMax`, `description` y `createdAt` (ISO 8601). Los campos opcionales sin valor MUST ir como `null`.

#### Scenario: Consultar la raza Beagle
- **WHEN** el cliente consulta la raza Beagle
- **THEN** la respuesta incluye `species` = Perro, `size` = `MEDIUM` y `originCountry` = "Reino Unido"

### Requirement: Listar razas
`GET /api/v1/breeds` SHALL devolver 200 con las razas paginadas según las convenciones de listado de la API, ordenadas por `name` por defecto. Acepta el filtro opcional `speciesId`.

#### Scenario: Todas las razas
- **WHEN** el cliente llama a `GET /api/v1/breeds`
- **THEN** recibe 200 con las razas de todas las especies

#### Scenario: Razas de una especie
- **WHEN** el cliente llama a `GET /api/v1/breeds?speciesId=<id de Gato>`
- **THEN** recibe 200 solo con Maine Coon, Persa y Siamés

### Requirement: Consultar una raza
`GET /api/v1/breeds/{id}` SHALL devolver 200 con la raza, o 404 si no existe.

#### Scenario: Raza inexistente
- **WHEN** el cliente pide un id de raza que no existe
- **THEN** recibe 404

### Requirement: Crear una raza
`POST /api/v1/breeds` SHALL crear una raza a partir de `speciesId` y `name` (obligatorios) y de `size`, `originCountry`, `lifeExpectancyMin`, `lifeExpectancyMax` y `description` (opcionales), y responder 201 con la raza creada y la cabecera `Location`.

#### Scenario: Alta correcta
- **WHEN** el cliente envía `{"speciesId":<Perro>,"name":"Bulldog Francés","size":"SMALL"}`
- **THEN** recibe 201, la cabecera `Location` con `/api/v1/breeds/{id}` y la raza creada

#### Scenario: Especie inexistente
- **WHEN** el cliente crea una raza con un `speciesId` que no existe
- **THEN** recibe 400 indicando que la especie no existe

### Requirement: Actualizar una raza
`PUT /api/v1/breeds/{id}` SHALL reemplazar `name`, `size`, `originCountry`, `lifeExpectancyMin`, `lifeExpectancyMax` y `description`, y responder 200 con la raza actualizada, o 404 si no existe. Los campos opcionales omitidos MUST quedar a `null`.

#### Scenario: Actualización correcta
- **WHEN** el cliente envía un cuerpo válido para una raza existente
- **THEN** recibe 200 con los datos nuevos

### Requirement: Especie de una raza inmutable
La especie de una raza MUST NOT cambiar después de crearla. Si el cuerpo de `PUT /api/v1/breeds/{id}` incluye un `speciesId` distinto del actual, la API SHALL responder 400 sin modificar la raza.

#### Scenario: Intentar mover una raza a otra especie
- **WHEN** el cliente envía `PUT` a la raza Beagle con `speciesId` de Gato
- **THEN** recibe 400 indicando que la especie de una raza no se puede cambiar, y Beagle sigue siendo de Perro

#### Scenario: Enviar la misma especie
- **WHEN** el cliente envía `PUT` a una raza con su mismo `speciesId`
- **THEN** recibe 200

### Requirement: Validación de una raza
Al crear o actualizar, la API MUST rechazar con 400 (indicando cada campo inválido): `name` ausente, vacío o de más de 100 caracteres; `speciesId` ausente al crear; `size` distinto de `TOY`, `SMALL`, `MEDIUM`, `LARGE`, `GIANT`; `originCountry` de más de 100 caracteres; esperanza de vida fuera de 1–50 años; `lifeExpectancyMin` mayor que `lifeExpectancyMax`; `description` de más de 16.000 caracteres.

#### Scenario: Descripción demasiado larga
- **WHEN** el cliente envía una `description` de más de 16.000 caracteres
- **THEN** recibe 400 y el error indica el campo `description`, no 409

#### Scenario: Esperanza de vida incoherente
- **WHEN** el cliente envía `lifeExpectancyMin` = 15 y `lifeExpectancyMax` = 10
- **THEN** recibe 400 indicando que el mínimo no puede superar al máximo

#### Scenario: Tamaño inválido
- **WHEN** el cliente envía `size` = "HUGE"
- **THEN** recibe 400 indicando el campo `size`

### Requirement: Nombre de raza único por especie
Dos razas de la misma especie MUST NOT tener el mismo nombre (sin distinguir mayúsculas ni acentos); sí pueden repetirlo razas de especies distintas. Crear o renombrar una raza con un nombre ya usado en su especie SHALL responder 409.

#### Scenario: Raza duplicada en la especie
- **WHEN** el cliente crea en Perro una raza llamada "beagle"
- **THEN** recibe 409 indicando que la raza ya existe en esa especie

### Requirement: Eliminar una raza
`DELETE /api/v1/breeds/{id}` SHALL borrar la raza y responder 204 si ninguna mascota la usa, o 404 si no existe.

#### Scenario: Borrar raza sin mascotas
- **WHEN** el cliente borra la raza Persa, que no tiene mascotas
- **THEN** recibe 204 y una consulta posterior a ese id devuelve 404

### Requirement: No borrar razas en uso
Si alguna mascota tiene asignada la raza, `DELETE /api/v1/breeds/{id}` MUST NOT borrarla y SHALL responder 409 indicando cuántas mascotas dependen de ella.

#### Scenario: Borrar raza con mascotas
- **WHEN** el cliente borra la raza Labrador Retriever, que tiene asignado a Toby
- **THEN** recibe 409, el mensaje indica 1 mascota asociada y la raza sigue existiendo
