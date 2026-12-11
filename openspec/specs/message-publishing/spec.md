# message-publishing Specification

## Purpose

Permite publicar mensajes JSON en un exchange de RabbitMQ, para que otros sistemas los consuman de forma asíncrona, a través de una entrada REST y de un componente de publicación independiente del dominio de mascotas.

## Requirements

### Requirement: Topología de mensajería
Al conectar con RabbitMQ, la aplicación SHALL declarar, si no existen, un exchange de tipo `direct` durable y una cola durable, enlazados con una routing key. Los nombres del exchange, de la cola y de la routing key MUST ser configurables y tener valores por defecto (`notify.exchange`, `notify.messages` y `notify.message`).

#### Scenario: Broker vacío
- **WHEN** la aplicación publica su primer mensaje en un RabbitMQ sin el exchange ni la cola
- **THEN** existen el exchange `notify.exchange` (direct, durable), la cola `notify.messages` (durable) y un binding entre ambos con la routing key `notify.message`

#### Scenario: Topología ya existente
- **WHEN** la aplicación se conecta a un RabbitMQ donde el exchange, la cola y el binding ya existen con la misma definición
- **THEN** los reutiliza sin error y sin perder los mensajes que ya hay en la cola

#### Scenario: Nombres configurados
- **WHEN** se configuran otro exchange, otra cola y otra routing key
- **THEN** la aplicación declara y usa esos nombres en lugar de los valores por defecto

### Requirement: Estructura del mensaje
Todo mensaje publicado SHALL ser un objeto JSON con tres propiedades: `id` (identificador único generado por la aplicación, un UUID), `description` (texto) y `detail` (objeto JSON con los datos del mensaje).

#### Scenario: Mensaje publicado
- **WHEN** se publica un mensaje con `description` "Vacuna pendiente" y `detail` `{"mascota": "Toby"}`
- **THEN** el cuerpo del mensaje de la cola es `{"id": "<uuid>", "description": "Vacuna pendiente", "detail": {"mascota": "Toby"}}`

### Requirement: Envío de un mensaje por REST
`POST /api/v1/messages` SHALL aceptar un cuerpo con `description` y `detail`, asignar al mensaje un `id` nuevo y publicarlo en el exchange configurado con la routing key configurada. Cuando el broker confirma el mensaje, la respuesta MUST ser `202 Accepted` con un cuerpo que contiene ese `id`.

#### Scenario: Mensaje entregado en la cola
- **WHEN** el cliente envía `POST /api/v1/messages` con `{"description": "hola", "detail": {"prioridad": 1}}`
- **THEN** recibe 202 con un `id`, y la cola `notify.messages` contiene un mensaje con ese `id`, `description` "hola" y `detail` `{"prioridad": 1}`

#### Scenario: Detalle anidado y acentos
- **WHEN** el cliente envía un `detail` con objetos y listas anidados y textos con acentos (`{"mascota": {"nombre": "Canela"}, "etiquetas": ["perro", "pequeño"]}`)
- **THEN** el mensaje publicado conserva la estructura y los acentos sin alterarlos

#### Scenario: El cliente no elige el identificador
- **WHEN** el cliente envía un cuerpo que incluye `"id": "mio"`
- **THEN** recibe 202 y el mensaje publicado lleva un `id` generado por la aplicación, no "mio"

#### Scenario: Identificadores distintos
- **WHEN** el cliente envía dos veces el mismo cuerpo
- **THEN** recibe dos `id` distintos y la cola contiene dos mensajes

### Requirement: Propiedades AMQP del mensaje publicado
Cada mensaje publicado MUST ser persistente, ir codificado en UTF-8 con `content-type` `application/json`, y tener como `message-id` el mismo `id` del mensaje y como `timestamp` el momento de la publicación.

#### Scenario: Propiedades del mensaje
- **WHEN** el cliente envía un mensaje y recibe el `id` "X"
- **THEN** el mensaje de la cola tiene `content-type` `application/json`, `message-id` "X", `timestamp` informado y modo de entrega persistente

### Requirement: Validación del cuerpo
El endpoint MUST rechazar con 400 en formato Problem Details, sin publicar nada, un cuerpo en el que `description` falte, quede en blanco o supere 255 caracteres tras recortar sus espacios, o en el que `detail` falte o no sea un objeto JSON con al menos una propiedad. Cada campo inválido MUST aparecer en `errors`.

#### Scenario: Descripción en blanco
- **WHEN** el cliente envía `{"description": "   ", "detail": {"a": 1}}`
- **THEN** recibe 400 y `errors` contiene una entrada para `description`, y no se publica ningún mensaje

#### Scenario: Descripción demasiado larga
- **WHEN** el cliente envía una `description` de 256 caracteres
- **THEN** recibe 400 y `errors` contiene una entrada para `description`

#### Scenario: Detalle que no es un objeto
- **WHEN** el cliente envía `detail` como `["a", "b"]`, `"hola"`, `{}` o sin `detail`
- **THEN** recibe 400 y `errors` contiene una entrada para `detail`, y no se publica ningún mensaje

#### Scenario: Descripción con espacios
- **WHEN** el cliente envía `description` "  hola  "
- **THEN** el mensaje publicado tiene `description` "hola"

#### Scenario: JSON mal formado
- **WHEN** el cliente envía un cuerpo que no es JSON válido
- **THEN** recibe 400 en formato Problem Details y no se publica ningún mensaje

### Requirement: Fallo del broker
Si el mensaje no puede publicarse porque RabbitMQ no está disponible, lo rechaza, no lo enruta a ninguna cola o no lo confirma dentro del tiempo máximo configurado, el endpoint MUST responder `503 Service Unavailable` en formato Problem Details, sin exponer detalles internos del broker.

#### Scenario: RabbitMQ caído
- **WHEN** el cliente envía un mensaje válido con RabbitMQ parado
- **THEN** recibe 503 en formato Problem Details con un `detail` que indica que el mensaje no se ha podido enviar

#### Scenario: Mensaje no enrutable
- **WHEN** el cliente envía un mensaje válido y el binding entre el exchange y la cola ha desaparecido del broker
- **THEN** recibe 503 en formato Problem Details y no recibe un `id`

#### Scenario: Sin confirmación a tiempo
- **WHEN** el broker no confirma el mensaje dentro del tiempo máximo configurado
- **THEN** el cliente recibe 503 en formato Problem Details

### Requirement: Arranque sin RabbitMQ
La aplicación SHALL arrancar y atender el resto de la API aunque RabbitMQ no esté disponible. En ese caso MUST registrar en el log, al terminar de arrancar, un error que indique el broker al que no ha podido conectar, y `/actuator/health` MUST indicar que el componente de RabbitMQ está caído.

#### Scenario: Arranque con el broker parado
- **WHEN** la aplicación arranca con MySQL disponible y RabbitMQ parado
- **THEN** el log muestra un error "No se puede conectar con RabbitMQ en <host>:<puerto>", `GET /api/v1/species` responde 200 y `/actuator/health` informa del componente `rabbit` con estado `DOWN`

#### Scenario: Arranque con el broker disponible
- **WHEN** la aplicación arranca con RabbitMQ disponible
- **THEN** el log muestra "Conectado con RabbitMQ en <host>:<puerto>" y `/actuator/health` informa del componente `rabbit` con estado `UP`

### Requirement: Publicación independiente del dominio
La publicación de mensajes SHALL estar disponible para el resto de la aplicación a través de un componente que no dependa de especies, razas ni mascotas, ni exponga tipos propios de RabbitMQ. Cambiar el broker o la topología MUST NOT obligar a cambiar el endpoint REST ni a quienes publican.

#### Scenario: Publicar desde otra parte de la aplicación
- **WHEN** otro componente de la aplicación publica un mensaje (`id`, `description`, `detail`) a través del componente de publicación
- **THEN** el mensaje llega a la cola configurada con el mismo formato y las mismas garantías que los enviados por REST

### Requirement: Trazas de la publicación
Cada publicación SHALL dejar en el log un evento al empezar, con el `id` del mensaje, el exchange y la routing key, y otro al terminar, con el `id`. Si el broker lo confirma, el evento final MUST ser INFO e indicar el tiempo de espera de la confirmación en milisegundos; si falla, MUST ser WARN e indicar la causa.

#### Scenario: Mensaje confirmado
- **WHEN** se publica el mensaje con `id` "X" y el broker lo confirma
- **THEN** el log contiene un evento que indica que se publica "X" en el exchange y la routing key configurados, y un evento INFO que indica que "X" ha sido confirmado y el tiempo de espera

#### Scenario: Broker caído
- **WHEN** se publica el mensaje "X" con RabbitMQ parado
- **THEN** el log contiene un evento WARN que indica que "X" no se ha podido enviar porque no hay conexión con el broker

#### Scenario: Mensaje rechazado
- **WHEN** el broker rechaza (nack) el mensaje "X"
- **THEN** el log contiene un evento WARN con "X" y el motivo del rechazo

#### Scenario: Mensaje no enrutable
- **WHEN** el broker devuelve el mensaje "X" por no poder enrutarlo
- **THEN** el log contiene un evento WARN con "X", el exchange, la routing key y la respuesta del broker

#### Scenario: Sin confirmación a tiempo
- **WHEN** el broker no confirma el mensaje "X" en el tiempo máximo configurado
- **THEN** el log contiene un evento WARN con "X" y el tiempo máximo esperado

#### Scenario: Sin contenido del mensaje
- **WHEN** se publica un mensaje con `description` "Vacuna pendiente"
- **THEN** ningún evento de la publicación contiene "Vacuna pendiente" ni el `detail`

### Requirement: Un único registro del fallo por petición
Un fallo de publicación que acaba en 503 MUST quedar registrado con su causa y la traza de la excepción una sola vez, no repetido en cada capa que lo atraviesa.

#### Scenario: RabbitMQ caído
- **WHEN** el cliente envía un mensaje con RabbitMQ parado y recibe 503
- **THEN** la traza de la excepción aparece una sola vez en el log de esa petición

### Requirement: Correlación del mensaje con la petición
Un mensaje publicado mientras se atiende una petición HTTP SHALL llevar la cabecera AMQP `x-request-id` con el requestId de esa petición. Un mensaje publicado fuera de una petición MUST NOT llevar esa cabecera. El cuerpo del mensaje MUST NOT cambiar.

#### Scenario: Envío por REST
- **WHEN** el cliente envía `POST /api/v1/messages` con `X-Request-Id: pedido-42`
- **THEN** el mensaje de la cola tiene la cabecera `x-request-id` = "pedido-42" y su cuerpo sigue siendo `{id, description, detail}`

#### Scenario: Publicación fuera de una petición
- **WHEN** otro componente publica un mensaje sin estar atendiendo una petición HTTP
- **THEN** el mensaje no tiene cabecera `x-request-id`
