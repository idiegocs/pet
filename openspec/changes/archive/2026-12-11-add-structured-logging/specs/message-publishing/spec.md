# Spec Delta

## ADDED Requirements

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
