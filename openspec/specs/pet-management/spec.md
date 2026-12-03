# pet-management Specification

## Purpose

Permite a los clientes de la API dar de alta, consultar, buscar, modificar y dar de baja mascotas, garantizando que su especie y raza sean coherentes con el catálogo.

## Requirements

### Requirement: Representación de una mascota
Toda respuesta que devuelva una mascota SHALL incluir `id`, `name`, `species` (con `id` y `name`), `breed` (con `id` y `name`, o `null` si es mestiza), `sex`, `birthDate`, `color`, `weightKg`, `microchip`, `sterilized`, `notes`, `createdAt` y `updatedAt`. Las fechas MUST ir en ISO 8601 y los campos opcionales sin valor como `null`.

#### Scenario: Mascota con raza
- **WHEN** el cliente consulta a Toby
- **THEN** la respuesta incluye `species` = Perro y `breed` = Labrador Retriever, cada uno con `id` y `name`

#### Scenario: Mascota mestiza
- **WHEN** el cliente consulta a Canela
- **THEN** la respuesta incluye `species` = Perro y `breed` = `null`

### Requirement: Listar mascotas
`GET /api/v1/pets` SHALL devolver 200 con las mascotas paginadas según las convenciones de listado de la API, ordenadas por `id` ascendente por defecto.

#### Scenario: Listado por defecto
- **WHEN** el cliente llama a `GET /api/v1/pets` sin parámetros
- **THEN** recibe 200 con las mascotas y los metadatos de página

### Requirement: Filtrar mascotas
`GET /api/v1/pets` SHALL aceptar los filtros opcionales y combinables `speciesId`, `breedId` y `name`. `name` MUST encontrar coincidencias parciales sin distinguir mayúsculas ni acentos.

#### Scenario: Filtrar por especie
- **WHEN** el cliente llama a `GET /api/v1/pets?speciesId=<id de Perro>`
- **THEN** solo recibe mascotas cuya especie es Perro (Toby, Rocky, Canela)

#### Scenario: Filtrar por nombre parcial
- **WHEN** el cliente llama a `GET /api/v1/pets?name=LU`
- **THEN** recibe a Luna

#### Scenario: Filtros combinados sin resultados
- **WHEN** el cliente filtra por la especie Gato y la raza Beagle
- **THEN** recibe 200 con una lista vacía y total de elementos 0

### Requirement: Consultar una mascota
`GET /api/v1/pets/{id}` SHALL devolver 200 con la mascota, o 404 si no existe.

#### Scenario: Mascota inexistente
- **WHEN** el cliente pide un id de mascota que no existe
- **THEN** recibe 404

### Requirement: Crear una mascota
`POST /api/v1/pets` SHALL crear una mascota a partir de `name` y `speciesId` (obligatorios) y de `breedId`, `sex`, `birthDate`, `color`, `weightKg`, `microchip`, `sterilized` y `notes` (opcionales), y responder 201 con la mascota y la cabecera `Location`. Si no se indican, `sex` MUST ser `UNKNOWN` y `sterilized` MUST ser `false`.

#### Scenario: Alta correcta
- **WHEN** el cliente envía `{"name":"Kira","speciesId":<Perro>,"breedId":<Beagle>}`
- **THEN** recibe 201, la cabecera `Location` con `/api/v1/pets/{id}`, `sex` = `UNKNOWN` y `sterilized` = `false`

#### Scenario: Alta de mestizo
- **WHEN** el cliente crea una mascota sin `breedId`
- **THEN** recibe 201 y la mascota tiene `breed` = `null`

### Requirement: Actualizar una mascota
`PUT /api/v1/pets/{id}` SHALL reemplazar todos los datos editables de la mascota (mismos campos y reglas que al crear) y responder 200 con la mascota actualizada, o 404 si no existe. Los campos opcionales omitidos MUST quedar a `null` o a su valor por defecto. A diferencia de las razas, una mascota sí puede cambiar de especie.

#### Scenario: Actualización correcta
- **WHEN** el cliente envía un cuerpo válido para una mascota existente
- **THEN** recibe 200 con los datos nuevos y un `updatedAt` igual o posterior al anterior

#### Scenario: Quitar la raza
- **WHEN** el cliente actualiza a Toby sin `breedId`
- **THEN** recibe 200 y Toby pasa a tener `breed` = `null`

### Requirement: Eliminar una mascota
`DELETE /api/v1/pets/{id}` SHALL borrar definitivamente la mascota y responder 204, o 404 si no existe.

#### Scenario: Borrado correcto
- **WHEN** el cliente borra una mascota existente
- **THEN** recibe 204 y una consulta posterior a ese id devuelve 404

### Requirement: Validación de una mascota
Al crear o actualizar, la API MUST rechazar con 400 (indicando cada campo inválido): `name` ausente, vacío o de más de 100 caracteres; `speciesId` ausente; `sex` distinto de `MALE`, `FEMALE`, `UNKNOWN`; `birthDate` futura; `weightKg` no positivo, mayor que 999.99 o con más de 2 decimales; `color` de más de 50 caracteres; `microchip` de más de 20 caracteres; `notes` de más de 16.000 caracteres.

#### Scenario: Peso con más de dos decimales
- **WHEN** el cliente envía `weightKg` = 0.001
- **THEN** recibe 400 y el error indica el campo `weightKg`, en lugar de que MySQL lo redondee

#### Scenario: Falta el nombre
- **WHEN** el cliente crea una mascota sin `name`
- **THEN** recibe 400 y el error indica el campo `name`

#### Scenario: Fecha de nacimiento futura
- **WHEN** el cliente envía una `birthDate` posterior a hoy
- **THEN** recibe 400 y el error indica el campo `birthDate`

#### Scenario: Peso cero
- **WHEN** el cliente envía `weightKg` = 0
- **THEN** recibe 400 y el error indica el campo `weightKg`

### Requirement: Coherencia con especies y razas
Al crear o actualizar, la especie indicada MUST existir y la raza, si se indica, MUST existir y pertenecer a esa especie. Si no se cumple, la API SHALL responder 400 explicando el motivo.

#### Scenario: Especie inexistente
- **WHEN** el cliente envía un `speciesId` que no existe
- **THEN** recibe 400 indicando que la especie no existe

#### Scenario: Raza de otra especie
- **WHEN** el cliente envía el `speciesId` de Gato y el `breedId` de Labrador Retriever
- **THEN** recibe 400 indicando que la raza no pertenece a la especie

### Requirement: Microchip único
Dos mascotas MUST NOT compartir número de microchip. Crear o actualizar una mascota con un microchip ya asignado a otra SHALL responder 409.

#### Scenario: Microchip duplicado
- **WHEN** el cliente crea una mascota con el microchip de Toby
- **THEN** recibe 409 indicando que el microchip ya está registrado

#### Scenario: Conservar su propio microchip
- **WHEN** el cliente actualiza a Toby manteniendo su microchip
- **THEN** recibe 200
