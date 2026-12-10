# Design

## Context

La aplicación está organizada en capas (`controller → service → repository → entity`, ver `docs/arquitectura.md`) y solo tiene una dependencia externa, MySQL. MySQL está en `compose.yaml`; RabbitMQ ya corre en la máquina como contenedor independiente (`rabbitmq`, imagen `rabbitmq:4-management`, puertos 5672 y 15672, usuario `guest` permitido desde fuera porque `loopback_users` está vacío, `max_message_size` de 16 MiB), y los tests de integración usan Testcontainers con `@ServiceConnection` (`TestcontainersConfiguration`). Los errores salen como Problem Details desde `ApiExceptionHandler`, y JaCoCo exige un 80 % de líneas en `service`, `controller` y `exception`.

El motivo y el alcance están en `proposal.md`, y el comportamiento exigido en `specs/message-publishing/spec.md` y `specs/api-conventions/spec.md`.

## Goals / Non-Goals

**Goals:**
- Que quien publica dependa de una interfaz propia, sin tipos de Spring AMQP ni de RabbitMQ, para poder cambiar de broker o probar sin él.
- Que un `202` signifique que el broker tiene el mensaje en una cola, no solo que se ha escrito en el socket.
- Mantener las reglas de capas actuales: el controller solo habla con un servicio y con DTOs.

**Non-Goals:**
- Consumidores, colas de mensajes muertos (DLX), reintentos o patrón outbox.
- Publicar eventos de dominio (alta de mascotas, etc.).
- Varios exchanges o destinos elegibles por el cliente.
- Límite propio de tamaño del cuerpo: se aplican los límites por defecto del servidor y del broker.

## Decisions

### 1. Puerto `MessagePublisher` y adaptador RabbitMQ en un paquete `messaging`

```
com.dc.pet.messaging
├── OutboundMessage            record (String id, String description, JsonNode detail)
├── MessagePublisher           interfaz: void publish(OutboundMessage message)
├── MessagePublishException    RuntimeException neutra (causa interna encadenada)
├── MessagingProperties        record @ConfigurationProperties("pet.messaging")
├── MessagingConfig            @EnableConfigurationProperties(MessagingProperties): del puerto, no del adaptador
└── rabbit
    ├── RabbitMessagingConfig  beans DirectExchange, Queue y Binding
    ├── RabbitConnectionCheck  comprueba la conexión al arrancar (INFO / ERROR)
    └── RabbitMessagePublisher implementa MessagePublisher con RabbitTemplate
```

Solo `messaging.rabbit` importa `org.springframework.amqp`. `OutboundMessage` es el mensaje tal como se publica (`{id, description, detail}`); usa `JsonNode` de Jackson, que ya usa la aplicación, como tipo neutro para el `detail` libre. El `id` lo pone quien construye el mensaje (el servicio), no el adaptador, para que el servicio pueda devolverlo sin depender de lo que haga el broker.

- *Alternativa*: usar `RabbitTemplate` desde el servicio. Se descarta porque acopla el servicio al broker y obliga a mockear una API grande en los tests.
- *Alternativa*: `ApplicationEventPublisher` de Spring y un listener que publique en Rabbit. Se descarta porque oculta el fallo del broker y la respuesta tiene que devolver 503 de forma síncrona.

### 2. Flujo REST: `MessageController → MessageService → MessagePublisher`

- `MessageController` (`POST /api/v1/messages`) recibe `@Valid @RequestBody MessageRequest`.
- `MessageRequest(String description, JsonNode detail)`, record en `dto/` como los demás:
  - `description`: `@NotBlank @Size(max = 255)`, recortada con `Text.strip` en el constructor;
  - `detail`: `@NotNull` y `@JsonObjectNotEmpty`, una anotación propia de `dto/` cuyo validador acepta solo un objeto JSON con al menos una propiedad. Con una anotación de campo, el error sale en `errors[]` como `detail`; con `@AssertTrue`, como en `BreedRequest`, saldría como `detailValid`;
  - un `id` enviado por el cliente se ignora: el record no tiene ese campo, y Jackson descarta las propiedades desconocidas.
- `MessageService`, en `service/` como los demás, genera el `id` (`UUID.randomUUID()`), construye el `OutboundMessage`, llama al puerto y devuelve `MessageAcceptedResponse(String id)` (record en `dto/`). No es `@Transactional`: no toca la base de datos, y una transacción no puede incluir la publicación.
- La respuesta es `202` sin `Location`, porque no existe un recurso consultable para el mensaje.

Toda la validación es de Bean Validation, así que el 400 con `errors[]` lo genera el `ApiExceptionHandler` actual sin cambios y no hace falta una excepción propia de validación.

### 3. Topología declarada por la aplicación

Se declaran beans `DirectExchange`, `Queue` y `Binding` (durables, sin auto-delete). El `RabbitAdmin` que autoconfigura Spring Boot los declara en la primera conexión y cada vez que se reconecta, así que el exchange y la cola se recrean si alguien los borra estando la aplicación conectada.

Valores por defecto en `application.yaml`:

```yaml
pet:
  messaging:
    exchange: notify.exchange
    queue: notify.messages
    routing-key: notify.message
    confirm-timeout: 5s
```

- *Alternativa*: crear la topología con un fichero `definitions.json` en el contenedor de RabbitMQ. Se descarta porque el contenedor de RabbitMQ no es del proyecto y los tests no la tendrían; declarar es idempotente.
- *Alternativa*: exchange `topic` o `fanout`. Se descarta porque el usuario eligió `direct` con una clave fija.

### 4. Confirmación síncrona con publisher confirms y returns

Configuración de Spring Boot:

```yaml
spring:
  rabbitmq:
    host: localhost
    port: 5672
    username: ${RABBITMQ_USERNAME:guest}
    password: ${RABBITMQ_PASSWORD:guest}
    connection-timeout: 5s
    publisher-confirm-type: correlated
    publisher-returns: true
    template:
      mandatory: true
```

`RabbitMessagePublisher.publish`:
1. Serializa el `OutboundMessage` a JSON con el `JsonMapper` de la aplicación y construye el `Message` con esos bytes UTF-8, `contentType=application/json`, `contentEncoding=UTF-8`, `messageId` = `id` del mensaje, `timestamp` y `deliveryMode=PERSISTENT`. No usa un `MessageConverter`, para controlar exactamente el cuerpo y las propiedades.
2. Envía con `CorrelationData(id)` y espera `correlation.getFuture().get(confirmTimeout)`.
3. Lanza `MessagePublishException` en cualquiera de estos casos:
   - `AmqpException` al enviar (broker caído, credenciales);
   - `nack`;
   - `correlation.getReturned() != null` (mensaje no enrutable; Spring AMQP garantiza que el return se rellena antes de completar el future);
   - timeout o interrupción (en ese caso se restaura el flag de interrupción).

`ApiExceptionHandler` traduce `MessagePublishException` a 503 con un `detail` genérico ("No se ha podido enviar el mensaje; inténtelo más tarde") y registra la causa en el log con nivel `warn`.

- *Alternativa*: `RabbitTemplate.invoke(... waitForConfirmsOrDie)` con `publisher-confirm-type: simple`. Se descarta porque no detecta los mensajes no enrutables sin un callback aparte, y el modo `correlated` es el recomendado.
- *Alternativa*: responder 202 sin confirmar. Se descarta por la decisión del usuario.

Riesgo de duplicado: si la confirmación llega tarde, el cliente recibe 503 aunque el mensaje esté en la cola, y al reintentar lo duplica. Se documenta (ver Risks); el `message-id` permite a los consumidores descartar duplicados.

### 5. Arranque y health sin RabbitMQ

`CachingConnectionFactory` conecta de forma perezosa, en el primer envío, así que la aplicación arranca sin el broker. El `RabbitHealthIndicator` autoconfigurado añade el componente `rabbit` a `/actuator/health`; con el broker caído, el estado global pasa a `DOWN`. Se acepta porque refleja la realidad, y no hay orquestador que reinicie la aplicación por ello. El arranque no necesita cambios.

### 6. Infraestructura local: el RabbitMQ existente

No se añade RabbitMQ a `compose.yaml`: la aplicación se conecta al contenedor `rabbitmq` que ya existe en la máquina (decisión del usuario, para no tener dos brokers peleando por los puertos 5672 y 15672).

- Conexión en `application.yaml`: `localhost:5672`, vhost `/`, credenciales `${RABBITMQ_USERNAME:guest}` y `${RABBITMQ_PASSWORD:guest}`. No se guardan credenciales personales en el repositorio; quien use otro usuario lo pasa por variables de entorno.
- La consola de gestión del contenedor (`http://localhost:15672`) sirve para ver la cola `notify.messages` y sus mensajes.
- *Alternativa*: un servicio `pet-rabbitmq` en `compose.yaml`. Se descarta porque chocaría en los puertos con el contenedor existente.

### 7. Tests

| Capa | Clase | Qué cubre |
|---|---|---|
| messaging | `RabbitMessagingConfigTest` | Unitario con `ConnectionFactory`/`Connection`/`Channel` mockeados y un `RabbitAdmin` real: declara exchange, cola y binding con los nombres configurados, sin broker |
| messaging | `RabbitMessagePublisherTest` | Unitario con `RabbitTemplate` mockeado: cuerpo JSON `{id, description, detail}` y propiedades del `Message`, ack, nack, return, timeout y `AmqpException` → `MessagePublishException` |
| dto | `MessageRequestValidationTest` | Unitario con un `Validator`: `description` obligatoria, recortada y de 255 como máximo; `detail` obligatorio y objeto con contenido (array, texto, número y `{}` → error en `detail`) |
| service | `MessageServiceTest` | Mockito con `MessagePublisher` mockeado: genera un `id` UUID distinto en cada envío, publica `{id, description, detail}` y devuelve ese `id`; `MessagePublishException` se propaga |
| controller | `MessageControllerTest` | `@WebMvcTest` + `@MockitoBean MessageService`: 202 y su cuerpo, 400 con `errors[]` (`description`, `detail`, JSON mal formado), 503 |
| api | `MessageApiTest` | `@SpringBootTest` + RabbitMQ real (Testcontainers): recorre los escenarios de la spec leyendo la cola con `RabbitTemplate.receive`; no enrutable (borrando el binding con `RabbitAdmin`) → 503; topología declarada |

- `TestcontainersConfiguration` añade un `RabbitMQContainer("rabbitmq:4-management")` con `@ServiceConnection`. El paquete de la clase en Testcontainers 2.x (previsiblemente `org.testcontainers.rabbitmq`) se comprueba al añadir la dependencia `testcontainers-rabbitmq`.
- Como los mensajes no se deshacen con `@Transactional`, `MessageApiTest` purga la cola antes de cada test (`RabbitAdmin.purgeQueue`).
- El escenario "RabbitMQ caído" se cubre a nivel de controller y publisher, y a mano parando el contenedor `rabbitmq`. Pararlo en un test de integración haría lento y frágil el contexto compartido.
- JaCoCo añade `com.dc.pet.messaging*` a los paquetes con mínimo del 80 %. `RabbitMessagingConfig` y `MessagingProperties` solo tienen declaraciones; si bajan la media, se excluyen como `config`.

## Risks / Trade-offs

- [503 con el mensaje ya entregado (confirmación tardía) → duplicado si el cliente reintenta] → Se documenta en Swagger; el `message-id` es único para que los consumidores puedan descartar duplicados. El timeout es configurable.
- [Un hilo HTTP queda bloqueado hasta `confirm-timeout` (5 s) si el broker va lento] → Timeout corto y configurable; la carga prevista es baja. Si hiciera falta, se pasaría a un modelo asíncrono.
- [`/actuator/health` en `DOWN` por RabbitMQ aunque la API CRUD funcione] → Aceptado y documentado. Si molesta, se puede desactivar con `management.health.rabbit.enabled=false` sin cambiar el código.
- [La cola acumula mensajes sin límite porque nadie consume] → Aceptado para este alcance, ya que la cola es durable y está pensada para un consumidor externo. Se puede purgar desde la consola de gestión.
- [Los tests de integración tardan más en arrancar por el segundo contenedor] → Spring reutiliza el contexto entre clases con la misma configuración. Hay dos: el de los `*ApiTest` y `OpenApiDocsTest` (con `@AutoConfigureMockMvc`) y el del resto (`*RepositoryTest`, `RabbitMessagingTopologyTest`, `PetApplicationTests`). Como los contenedores son beans, cada contexto levanta su propio MySQL y su propio RabbitMQ: dos de cada por ejecución, no uno.
- [Cuerpos muy grandes] → Sin límite propio en este cambio, y Tomcat no lo pone: `maxPostSize` solo se aplica a formularios, no a JSON. Un mensaje que supere `max_message_size` de RabbitMQ (16 MiB en el contenedor actual) hace que el broker cierre el canal, y el cliente recibe un 503 que no se arregla reintentando. Riesgo aceptado para este alcance; si hiciera falta, se limitaría el tamaño en la aplicación con una respuesta 413.
- [Un broker que no responde (en lugar de rechazar la conexión)] → `spring.rabbitmq.connection-timeout: 5s`: sin él, el cliente espera hasta 60 s para abrir la conexión, bloqueando cada envío y el arranque. El peor caso de un POST es `connection-timeout` + `confirm-timeout`.

## Migration Plan

1. Tener levantado el contenedor `rabbitmq` (`docker start rabbitmq`). Los datos de MySQL no cambian.
2. Despliegue sin migración de datos. Rollback: volver a la versión 0.1.0. El exchange y la cola pueden quedarse en el broker o borrarse desde la consola sin efecto en la aplicación.
