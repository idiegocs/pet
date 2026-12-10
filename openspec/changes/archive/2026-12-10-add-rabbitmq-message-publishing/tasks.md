# Tasks

Reglas de este plan:

- **Cada tarea es un commit y se puede probar.** Solo está terminada si `./mvnw verify` pasa completo (todos los tests más el umbral de cobertura de JaCoCo) y deja algo nuevo comprobable, con un test automático y, cuando aplica, a mano.
- **Cada tarea con código trae sus tests unitarios.** Los tests unitarios de RabbitMQ no abren conexiones reales: se mockean `ConnectionFactory`, `Connection` y `Channel`, o `RabbitTemplate`. Los tests de integración con Testcontainers son un complemento, nunca el único test de una tarea.
- **Al final**, se sube la versión según SemVer y se actualiza `CHANGELOG.md`. Lo último de todo es una revisión de código.

## 1. Infraestructura de RabbitMQ

- [x] 1.1 Usar el contenedor `rabbitmq` existente (`rabbitmq:4-management`, puertos 5672 y 15672), sin cambiar `compose.yaml`. Sin código ni commit. Verificar a mano que el contenedor está en marcha y que la API de gestión responde con `guest`/`guest` (`curl -u guest:guest http://localhost:15672/api/whoami` → 200)
- [x] 1.2 Añadir al `pom.xml` `spring-boot-starter-rabbitmq` (no `spring-boot-starter-amqp`, que en Spring Boot 4 es AMQP 1.0 sin `RabbitTemplate`) y, en test, `spring-boot-starter-rabbitmq-test` y `testcontainers-rabbitmq`; configurar en `application.yaml` `spring.rabbitmq` (host, puerto, credenciales `${RABBITMQ_USERNAME:guest}`/`${RABBITMQ_PASSWORD:guest}`, `publisher-confirm-type: correlated`, `publisher-returns: true`, `template.mandatory: true`) y añadir a `TestcontainersConfiguration` un `RabbitMQContainer("rabbitmq:4-management")` con `@ServiceConnection`, comprobando el paquete de la clase en Testcontainers 2.x. Mostrar el estado de los componentes en `/actuator/health` (`management.endpoint.health.show-components: always`) y crear `messaging.rabbit.RabbitConnectionCheck`: al terminar de arrancar intenta conectar; si lo consigue escribe un `INFO` y, si no, un `ERROR` con el broker y la causa, sin impedir el arranque.

  Verificar:
  - `RabbitConnectionCheckTest` unitario con `ConnectionFactory` mockeado: conexión correcta → `INFO` y cierra la conexión; `AmqpConnectException` → `ERROR` sin lanzar excepción;
  - `PetApplicationTests` abre una conexión contra el RabbitMQ de Testcontainers;
  - `./mvnw verify` pasa con todos los tests;
  - a mano, con el contenedor `rabbitmq`, el log muestra "Conectado con RabbitMQ" y `/actuator/health` muestra `rabbit` en `UP`;
  - a mano, sin broker (`--spring.rabbitmq.port=5999`), la aplicación arranca, el log muestra el `ERROR`, `GET /api/v1/species` responde 200 y `rabbit` está en `DOWN`.

## 2. Componente de publicación (`messaging`)

- [x] 2.1 Crear en `com.dc.pet.messaging` el record `MessagingProperties` (`@ConfigurationProperties("pet.messaging")`: `exchange`, `queue`, `routingKey`, `confirmTimeout`) con sus valores por defecto en `application.yaml` (`notify.exchange`, `notify.messages`, `notify.message`, `5s`), y `messaging.rabbit.RabbitMessagingConfig` con los beans `DirectExchange`, `Queue` y `Binding` durables.

  Verificar:
  - con `RabbitMessagingConfigTest` unitario y la conexión mockeada (`ConnectionFactory`, `Connection` y `Channel` de Mockito, más un `RabbitAdmin` real sobre ellos): al inicializar, se llama a `exchangeDeclare` (direct, durable), `queueDeclare` (durable, no exclusiva, sin auto-delete) y `queueBind` con la routing key, con los nombres por defecto y con nombres configurados;
  - con un test de integración (contexto con Testcontainers): el broker real tiene la topología, y una segunda declaración no falla ni vacía la cola (escenarios de "Topología de mensajería").
- [x] 2.2 Crear el record `OutboundMessage(String id, String description, JsonNode detail)`, el puerto `MessagePublisher` (`void publish(OutboundMessage)`), `MessagePublishException` y `messaging.rabbit.RabbitMessagePublisher` (cuerpo `{id, description, detail}` serializado a JSON UTF-8 sin conversor, `message-id` = `id`, `application/json`, `timestamp`, `PERSISTENT`, `CorrelationData` y espera del confirm con `confirmTimeout`; ack → id; nack, return, timeout, interrupción o `AmqpException` → `MessagePublishException`, restaurando el flag de interrupción). Verificar con `RabbitMessagePublisherTest` unitario (`RabbitTemplate` mockeado, sin conexión real; futures de `CorrelationData` completados a mano) cada caso y las propiedades del `Message` capturado; añadir `com.dc.pet.messaging*` a la regla de JaCoCo y comprobar que `./mvnw verify` pasa con el 80 %

## 3. Entrada REST

- [x] 3.1 Crear `dto/MessageRequest(description, detail)` (`@NotBlank @Size(max = 255)` y recorte de `description`; `@NotNull @JsonObjectNotEmpty` en `detail`), la anotación `dto/JsonObjectNotEmpty` con su validador, `dto/MessageAcceptedResponse(String id)` y `service/MessageService` (genera el `id` UUID, publica `OutboundMessage` y devuelve el `id`; sin `@Transactional`).

  Verificar:
  - `MessageRequestValidationTest`: `description` ausente, en blanco o de 256 caracteres → error en `description`; recorte de espacios; `detail` ausente, array, texto, número o `{}` → error en `detail`; un cuerpo válido no tiene errores;
  - `MessageServiceTest` (Mockito): publica `{id, description, detail}` con un `id` UUID y devuelve ese `id`; dos envíos dan `id` distintos; `MessagePublishException` se propaga.
- [x] 3.2 Crear `controller/MessageController` (`POST /api/v1/messages`, `@Valid @RequestBody MessageRequest`, 202 con `MessageAcceptedResponse`, descripción en OpenAPI de los 202, 400 y 503) y traducir en `ApiExceptionHandler` `MessagePublishException` a 503 con `detail` genérico y log `warn`. Verificar con `MessageControllerTest` (`@WebMvcTest` + `@MockitoBean MessageService`): 202 y JSON de respuesta con `id`, 400 con `errors[]` en `description` y en `detail`, JSON mal formado → 400 Problem Details, 503 Problem Details sin detalles internos
- [x] 3.3 Crear `MessageApiTest` de extremo a extremo (`@SpringBootTest` + MockMvc + RabbitMQ de Testcontainers, purgando la cola antes de cada test) con los escenarios de `specs/message-publishing`: mensaje entregado (cuerpo `{id, description, detail}` leído con `RabbitTemplate.receive`, con el `id` devuelto), `detail` anidado y acentos (cuerpo desde UTF-8), un `id` enviado por el cliente se ignora, dos envíos → dos `id` y dos mensajes, propiedades del mensaje (`content-type`, `message-id` = `id`, `timestamp`, persistente), cuerpos inválidos → 400 sin mensajes en la cola, binding eliminado con `RabbitAdmin` → 503 (restaurándolo al terminar). Ampliar `OpenApiDocsTest` para exigir `/api/v1/messages`. Verificar `./mvnw verify` y, a mano, `curl -X POST localhost:8080/api/v1/messages -H "Content-Type: application/json" --data-binary @mensaje.json`, con `mensaje.json` = `{"description": ..., "detail": {...}}` en UTF-8, y ver el mensaje en la cola `notify.messages` desde la consola de gestión

## 4. Integración, documentación y versión

- [x] 4.1 Con la aplicación arrancada, comprobar a mano los escenarios que no automatiza ningún test. No usar `docker stop` sobre el contenedor `rabbitmq`: está creado con `--rm` y pararlo lo borra. Para simular la caída se usa `docker pause`/`docker unpause` (o, para arrancar sin broker, `--spring.rabbitmq.port=5999`).

  Verificar:
  - arrancar sin broker: la aplicación arranca y el log muestra el `ERROR` de `RabbitConnectionCheck`;
  - con el broker caído o en pausa: `POST /api/v1/messages` responde 503 Problem Details (en pausa, tras el `confirm-timeout` de 5 s), `GET /api/v1/species` responde 200 y `/actuator/health` muestra `rabbit` en `DOWN`;
  - al reanudar el broker, el siguiente envío responde 202 sin reiniciar la aplicación.
- [x] 4.2 Actualizar `CLAUDE.md`, sin perder lo que ya dice:
  - la aplicación usa el contenedor `rabbitmq` existente (no está en compose): cómo arrancarlo, consola en `:15672`, credenciales por defecto `guest`/`guest` y variables `RABBITMQ_USERNAME`/`RABBITMQ_PASSWORD`;
  - paquete `messaging` con su puerto y su adaptador, y la regla de que solo `messaging.rabbit` importa Spring AMQP;
  - propiedades `pet.messaging.*`;
  - los tests de integración levantan RabbitMQ;
  - cómo enviar un mensaje con `curl` y verlo en la cola.

  Actualizar también `docs/arquitectura.md` (diagrama de capas con `MessageController → MessageService → MessagePublisher ← RabbitMessagePublisher → RabbitMQ`, y una fila en la tabla de verificación). Verificar que los comandos documentados funcionan tal como están escritos
- [x] 4.3 Subir la versión del `pom.xml` de `0.1.0` a `0.2.0` y añadir a `CHANGELOG.md` la sección `[0.2.0]` con fecha:
  - `Added`: publicación de mensajes en RabbitMQ con confirmación, `POST /api/v1/messages`, exchange y cola declarados por la aplicación;
  - `Changed`: la publicación de mensajes necesita RabbitMQ en `localhost:5672`, los tests de integración necesitan también la imagen de RabbitMQ, y `/actuator/health` incluye `rabbit`.

  Verificar que, tras `./mvnw verify`, `/actuator/info` muestra `0.2.0`
- [x] 4.4 Revisión de código de toda la rama frente a `main` con el agente `code-dics-reviewer`:
  - errores;
  - legibilidad;
  - reglas de capas;
  - que solo `messaging.rabbit` importe Spring AMQP;
  - que los tests unitarios no abran conexiones reales.

  Corregir lo que se acepte en commits aparte. Verificar que `./mvnw verify` sigue pasando y que no quedan hallazgos importantes sin resolver o sin justificar

## Workflow follow-up

- Archivar el cambio con `/openspec-archive-change` tras revisarlo, para crear `openspec/specs/message-publishing/` y actualizar `openspec/specs/api-conventions/`.
