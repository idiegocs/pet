# Tasks

Reglas de este plan:

- **Cada tarea es un commit y se puede probar.** Solo está terminada si `./mvnw verify` pasa completo (todos los tests más el umbral de cobertura de JaCoCo) y deja algo nuevo comprobable, con un test automático y, cuando aplica, a mano.
- **Cada tarea con código trae sus tests unitarios.** Las trazas se comprueban con el appender en memoria `LogCapture` (design, decisión 5), no con la configuración de Log4j2 cargada. Los tests unitarios de RabbitMQ no abren conexiones reales: se mockea `RabbitTemplate`. Los tests con Testcontainers son un complemento.
- **Al final**, se sube la versión según SemVer y se actualiza `CHANGELOG.md`. Lo último de todo es una revisión de código.

## 1. Log4j2 con el formato del otro proyecto

- [ ] 1.1 Cambiar Logback por Log4j2 en el `pom.xml`: excluir `spring-boot-starter-logging` de `spring-boot-starter` y añadir `spring-boot-starter-log4j2`. Crear `src/main/resources/log4j2-spring.xml` con la configuración de `notification-consumer` (consola con `follow="true"` y `%highlight`, `RollingFile` diario o de 10 MB comprimido con 7 ficheros, patrón `%d{yyyy-MM-dd'T'HH:mm:ss.SSSXXX} %-5level [%t] [%X{requestId}] %c{1.}:%L - %m%n%ex`, UTF-8), con `LOG_NAME = pet` y `LOG_PATH = ${sys:LOG_PATH:-logs}`. Añadir `logs/` al `.gitignore` y `LOG_PATH = ${project.build.directory}/logs` en `systemPropertyVariables` de Surefire.

  Verificar:
  - `./mvnw dependency:tree` no contiene `logback-classic` ni `log4j-to-slf4j`, y sí `log4j-slf4j2-impl`;
  - `LogFormatApiTest` (`@SpringBootTest` + `OutputCaptureExtension`): una línea escrita por un logger de la aplicación cumple el patrón (fecha ISO con desfase, nivel, `[hilo]`, `[]`, logger abreviado con línea, ` - mensaje`), y una excepción sale en las líneas siguientes;
  - tras `./mvnw verify` existe `target/logs/pet.log` y no se ha creado `logs/` en la raíz;
  - a mano, `./mvnw spring-boot:run`: el arranque se ve en consola con el nivel coloreado y en `logs/pet.log` sin colores; con `-Dspring-boot.run.jvmArguments=-DLOG_PATH=target/otra` el fichero va a `target/otra/pet.log`. Comprobar a mano la rotación bajando temporalmente el tamaño a `1 KB` (sin commit): se crean `pet-<fecha>-<n>.log.gz` y no quedan más de 7.

## 2. requestId por petición y log de acceso

- [ ] 2.1 Crear en test el helper `LogCapture` (extensión JUnit 5 que engancha un appender en memoria al logger indicado, con su nivel, y guarda nivel, mensaje formateado, MDC y excepción de cada evento; lo quita al terminar). Crear `com.dc.pet.logging.RequestIds` (`HEADER`, `MDC_KEY`, validación `[A-Za-z0-9._:-]{1,64}`, `current()` como `Optional`) y `logging.RequestIdFilter` (`OncePerRequestFilter`, máxima precedencia: requestId de la cabecera o UUID, MDC y cabecera de respuesta antes de la cadena; en `finally` log de acceso INFO `GET /ruta -> 200 (n ms)`, salvo `/actuator/**`, y limpieza del MDC). Añadir `com.dc.pet.logging` a la regla de JaCoCo.

  Verificar:
  - `RequestIdsTest`: valores válidos (`pedido-42`, UUID, 64 caracteres) y no válidos (vacío, 65 caracteres, espacios, `\n`, `;`); `current()` vacío sin MDC y con valor con MDC;
  - `RequestIdFilterTest` unitario (`MockHttpServletRequest`/`Response` y una `FilterChain` lambda que guarda el MDC): sin cabecera → UUID en MDC y en `X-Request-Id`; cabecera válida → se reutiliza; inválida → UUID; el MDC queda limpio después, también si la cadena lanza excepción; con `LogCapture`, un evento INFO de acceso con método, ruta sin query string, estado y duración, y con el requestId en el MDC; 500 si la cadena lanza excepción; ninguno para `/actuator/health`;
  - `RequestIdApiTest` (`@SpringBootTest` + MockMvc): `GET /api/v1/species` devuelve `X-Request-Id` (UUID, o `pedido-42` si se envía) y un 404 también la lleva; con `OutputCaptureExtension`, la línea de acceso contiene `[pedido-42]` y `GET /api/v1/species -> 200`;
  - a mano, `curl -i -H "X-Request-Id: prueba-1" localhost:8080/api/v1/species` devuelve la cabecera y `grep prueba-1 logs/pet.log` encuentra la línea de acceso.
- [ ] 2.2 Crear `exception/ProblemDetailRequestIdAdvice` (`ResponseBodyAdvice`: añade `requestId` a todo `ProblemDetail`).

  Verificar:
  - test unitario del advice: añade `requestId` a un `ProblemDetail` cuando hay requestId en el MDC, no lo añade si no hay, y no toca otros cuerpos;
  - en `PetControllerTest` (o el `*ControllerTest` que ya cubre cada caso), importando el filtro y el advice: 404 con `X-Request-Id: pedido-42` → `requestId` = "pedido-42"; 400 de validación con `errors` y `requestId`; 405 de Spring MVC con `requestId`;
  - `./mvnw verify` pasa sin cambios en los tests existentes de Problem Details.

## 3. Trazas y correlación en el envío a RabbitMQ

- [ ] 3.1 Añadir a `RabbitMessagePublisher` las trazas de la design (decisión 4): INFO al publicar (id, exchange, routing key), INFO al confirmar con el tiempo en ms, WARN sin traza en cada fallo con el mismo texto que la `MessagePublishException` (método privado que registra y crea la excepción). No escribir `description` ni `detail`.

  Verificar con `RabbitMessagePublisherTest` (`RabbitTemplate` mockeado) y `LogCapture`:
  - confirmado → dos INFO con el `id`, exchange y routing key, y el tiempo en el segundo;
  - `AmqpException`, nack, return, timeout e interrupción → un WARN cada uno con el `id` y su causa, sin excepción adjunta;
  - ningún evento contiene la `description` ni el `detail` del mensaje de prueba;
  - con `OutputCaptureExtension` en `MessageApiTest`, un 503 por binding eliminado deja la traza de la excepción una sola vez en el log.
- [ ] 3.2 Añadir la cabecera AMQP `x-request-id` con `RequestIds.current()` al construir el mensaje, solo si hay requestId.

  Verificar:
  - `RabbitMessagePublisherTest`: con requestId en el MDC el `Message` capturado lleva `x-request-id`; sin él no lleva la cabecera; el cuerpo no cambia;
  - `MessageApiTest`: con `X-Request-Id: pedido-42`, el mensaje leído de la cola tiene `x-request-id` = "pedido-42" y su cuerpo sigue siendo `{id, description, detail}`;
  - a mano, enviar un mensaje con `curl -H "X-Request-Id: prueba-2" ... --data-binary @mensaje.json`, ver la cabecera en la consola de gestión (*Get messages*) y `grep prueba-2 logs/pet.log` muestra acceso, publicación y confirmación.

## 4. Documentación, versión y revisión

- [ ] 4.1 Actualizar `CLAUDE.md`, sin perder lo que ya dice:
  - Log4j2 con `log4j2-spring.xml` (por qué `-spring`), formato de línea, consola y `logs/pet.log`, rotación, `LOG_PATH` / `logging.file.path`, y que los tests escriben en `target/logs`;
  - paquete `logging` (`RequestIds`, `RequestIdFilter`) en la arquitectura y la regla de que solo `RequestIds` conoce la clave del MDC;
  - cabecera `X-Request-Id`, `requestId` en Problem Details y `x-request-id` en los mensajes AMQP (junto a las cabeceras internas de Spring AMQP);
  - cómo buscar una petición en el log (`grep <requestId> logs/pet.log`);
  - en tests, `LogCapture` para comprobar trazas y por qué no hay `log4j2-test.xml`.

  Actualizar también `docs/arquitectura.md` (filtro de requestId delante de los controladores y la cabecera hacia RabbitMQ). Verificar que los comandos documentados funcionan tal como están escritos
- [ ] 4.2 Subir la versión del `pom.xml` de `0.2.0` a `0.3.0` y añadir a `CHANGELOG.md` la sección `[0.3.0]` con fecha:
  - `Added`: requestId por petición (cabecera `X-Request-Id`, en el log y en Problem Details), log de acceso, fichero de log rotativo, trazas del envío a RabbitMQ y cabecera `x-request-id` en los mensajes;
  - `Changed`: Log4j2 en lugar de Logback y nuevo formato de línea del log.

  Verificar que, tras `./mvnw verify`, `/actuator/info` muestra `0.3.0`
- [ ] 4.3 Revisión de código de toda la rama frente a `main` con el agente `code-dics-reviewer`:
  - errores (MDC limpio en todos los caminos, cabecera puesta antes de enviar la respuesta);
  - legibilidad;
  - reglas de capas (`messaging.rabbit` solo depende de `logging.RequestIds`, no de la capa web);
  - que no se escriba contenido de mensajes ni cuerpos en el log;
  - que los tests unitarios no abran conexiones reales.

  Corregir lo que se acepte en commits aparte. Verificar que `./mvnw verify` sigue pasando y que no quedan hallazgos importantes sin resolver o sin justificar

## Workflow follow-up

- Archivar el cambio con `/openspec-archive-change` tras revisarlo, para crear `openspec/specs/application-logging/` y actualizar `api-conventions` y `message-publishing`.
