# application-logging Specification

## Purpose

Define el formato y los destinos del log de la aplicación y cómo se identifica cada petición HTTP en él, para poder filtrar, correlacionar y diagnosticar lo ocurrido en una petición concreta.

## Requirements

### Requirement: Formato de línea del log
Cada evento de log SHALL escribirse en una línea con, en este orden: fecha y hora ISO-8601 con milisegundos y desfase horario, nivel, `[hilo]`, `[requestId]` (vacío fuera de una petición), logger abreviado con el número de línea, ` - ` y el mensaje. Si hay excepción, su traza MUST ir en las líneas siguientes.

#### Scenario: Evento durante una petición
- **WHEN** se atiende una petición con requestId "R" y un componente escribe "Hola" a nivel INFO
- **THEN** la línea tiene la forma `2026-12-11T10:15:00.123+01:00 INFO  [hilo] [R] c.d.p.x.Clase:42 - Hola`

#### Scenario: Evento fuera de una petición
- **WHEN** la aplicación escribe un evento al arrancar
- **THEN** la línea lleva `[]` en el lugar del requestId

#### Scenario: Error con excepción
- **WHEN** la aplicación registra un error con una excepción
- **THEN** tras la línea del evento aparecen el tipo, el mensaje y la traza de la excepción

### Requirement: Destinos del log
La aplicación SHALL escribir cada evento en la consola, con el nivel coloreado, y en el fichero `pet.log` de la carpeta indicada por la propiedad de sistema `LOG_PATH` (por defecto `logs`, relativa al directorio de trabajo), sin colores. Ambos MUST usar UTF-8.

#### Scenario: Arranque sin configurar
- **WHEN** la aplicación arranca sin `LOG_PATH`
- **THEN** los eventos aparecen en la consola y en `logs/pet.log`

#### Scenario: Carpeta configurada
- **WHEN** la aplicación arranca con `-DLOG_PATH=/var/log/pet`
- **THEN** el fichero es `/var/log/pet/pet.log`

#### Scenario: Acentos
- **WHEN** se escribe un evento con el texto "Mascota pequeña"
- **THEN** el fichero contiene "Mascota pequeña" codificado en UTF-8

### Requirement: Rotación del fichero de log
El fichero de log SHALL rotar al cambiar de día o al superar 10 MB; el rotado MUST comprimirse como `pet-<aaaa-mm-dd>-<n>.log.gz` en la misma carpeta, y se MUST conservar como máximo los 7 ficheros rotados más recientes.

#### Scenario: Cambio de día
- **WHEN** la aplicación escribe el primer evento de un día nuevo
- **THEN** el log del día anterior queda en `pet-<fecha anterior>-1.log.gz` y `pet.log` empieza de nuevo

#### Scenario: Límite de ficheros
- **WHEN** se produce una rotación y ya hay 7 ficheros rotados
- **THEN** se borra el más antiguo

### Requirement: Identificador de petición
Cada petición HTTP SHALL tener un identificador (requestId). Si la petición trae la cabecera `X-Request-Id` con un valor válido (de 1 a 64 caracteres entre letras, dígitos, `-`, `_`, `.` y `:`), se MUST usar ese valor; si no la trae o no es válido, se MUST generar un UUID nuevo.

#### Scenario: Sin cabecera
- **WHEN** el cliente llama a `GET /api/v1/species` sin cabecera `X-Request-Id`
- **THEN** la petición recibe un requestId con formato UUID

#### Scenario: Cabecera válida
- **WHEN** el cliente envía `X-Request-Id: pedido-42`
- **THEN** el requestId de la petición es "pedido-42"

#### Scenario: Cabecera inválida
- **WHEN** el cliente envía un `X-Request-Id` de más de 64 caracteres, vacío o con espacios, saltos de línea u otros caracteres no permitidos
- **THEN** se ignora y la petición recibe un UUID generado

### Requirement: requestId en el log
Todo evento de log escrito mientras se atiende una petición HTTP MUST llevar el requestId de esa petición. Los eventos ajenos a una petición (arranque, tareas en segundo plano) MUST NOT llevar el requestId de una petición anterior.

#### Scenario: Log durante una petición
- **WHEN** se atiende una petición con requestId "R" y algún componente escribe en el log
- **THEN** esa línea contiene `[R]`

#### Scenario: Sin fugas entre peticiones
- **WHEN** termina una petición con requestId "R" y el mismo hilo escribe después un evento ajeno a ella
- **THEN** ese evento no contiene `[R]`

### Requirement: Log de acceso
Al terminar cada petición HTTP, la aplicación SHALL escribir un evento INFO con el método, la ruta (sin la query string), el código de estado y la duración en milisegundos. Las peticiones a `/actuator/**` MUST NOT generar este evento.

#### Scenario: Petición correcta
- **WHEN** el cliente llama a `GET /api/v1/species?page=0` con `X-Request-Id: pedido-42`
- **THEN** el log contiene una línea INFO con `[pedido-42]` y el mensaje `GET /api/v1/species -> 200 (<n> ms)`

#### Scenario: Petición con error
- **WHEN** el cliente llama a `GET /api/v1/pets/999999`
- **THEN** el evento de acceso indica el estado 404

#### Scenario: Comprobación de salud
- **WHEN** se llama a `/actuator/health`
- **THEN** no se escribe evento de acceso

### Requirement: Datos sensibles fuera del log
El log de acceso y las trazas de la aplicación MUST NOT incluir cuerpos de petición o respuesta, la query string, cabeceras de autenticación ni el contenido (`description`, `detail`) de los mensajes enviados.

#### Scenario: Envío de un mensaje
- **WHEN** el cliente envía un mensaje con `description` "Vacuna pendiente"
- **THEN** ninguna línea de log de esa petición contiene "Vacuna pendiente"
