# Design

## Context

- La aplicación usa Logback (lo trae `spring-boot-starter-logging` a través de todos los starters) con su formato por defecto y sin fichero. Solo escriben en el log `StartupVersionLogger`, `RabbitConnectionCheck` y `ApiExceptionHandler` (WARN en los 503 y en los conflictos no anticipados).
- El formato de línea, los destinos y la rotación se copian de la configuración de Log4j2 del proyecto `notification-consumer` (ver proposal.md), para que ambos logs se lean y se busquen igual.
- `RabbitMessagePublisher` (en `messaging.rabbit`, único paquete que conoce Spring AMQP) lanza `MessagePublishException` en cada fallo; `ApiExceptionHandler` la traduce a 503 y la registra con su traza.
- Hay dos correcciones SOLID de la mensajería aplazadas (mover `MessagingProperties` a `messaging.rabbit` y envolver el error de serialización). Este cambio no las incluye, pero toca `RabbitMessagePublisher`: si se aplican antes, solo cambia el import de las propiedades.

## Goals / Non-Goals

**Goals:**
- Mismo formato de línea en consola y fichero, con el requestId en cada línea de una petición.
- Trazar una petición de principio a fin, incluido el envío a RabbitMQ y su continuación en el consumidor (`x-request-id`).
- Tests que comprueben las trazas sin depender de la configuración de Log4j2 que esté cargada.

**Non-Goals:**
- Log en JSON / ECS o envío a un agregador (Elastic, Loki...). Si se necesita más adelante, se añade otro appender sin tocar el código.
- Trazas distribuidas (Micrometer Tracing / OpenTelemetry, `traceparent`).
- Log de acceso del contenedor (Tomcat access log): se usa un evento de la aplicación para que lleve el requestId y vaya al mismo fichero.
- Configuración por perfiles (p. ej. sin fichero en desarrollo).

## Decisions

### 1. Log4j2 con `log4j2-spring.xml`

`spring-boot-starter-log4j2` y exclusión de `spring-boot-starter-logging` en la dependencia directa `spring-boot-starter`. Por la mediación de Maven, esa declaración directa gana a las transitivas de los demás starters (incluido `spring-boot-starter-test`), así que basta una exclusión; se comprueba con `./mvnw dependency:tree` que no queda `logback-classic`.

El fichero se llama `log4j2-spring.xml` y no `log4j2.xml` para que lo cargue Spring Boot (después de leer `application.yaml`) y sigan funcionando `logging.level.*`. Contenido: el del otro proyecto, cambiando el nombre del fichero a `pet` y renombrando la propiedad `LOG_FILE` a `LOG_NAME` (Spring Boot usa la propiedad de sistema `LOG_FILE` para `logging.file.name`, y conviene no mezclarlas). La propiedad de sistema `LOG_PATH` sí se aprovecha (Spring Boot la rellena desde `logging.file.path`, así que la carpeta se puede fijar también así), pero la propiedad interna que la lee se llama `LOG_DIR`: si se llamara `LOG_PATH`, Log4j2 2.26 avisa al arrancar de una referencia circular (`Infinite loop in property interpolation of LOG_PATH->sys:LOG_PATH`).

- `follow="true"` en la consola, para que `OutputCaptureExtension` vea lo que se escribe en los tests de Spring.
- `%L` (número de línea) obliga a Log4j2 a calcular la ubicación de cada evento. El coste es asumible con el volumen de esta API y se mantiene por coherencia con el otro proyecto.
- Los tests escriben en `target/logs` (`LOG_PATH` en `systemPropertyVariables` de Surefire), no en `logs/`. `logs/` va al `.gitignore`.

Alternativa descartada: formato estructurado nativo de Spring Boot (`logging.structured.format.console: ecs`). Da JSON en vez del formato de línea del otro proyecto, que es el que se quiere.

### 2. requestId: filtro + MDC, en un paquete `logging`

Nuevo paquete `com.dc.pet.logging`, transversal como `config`:

- `RequestIds`: constantes (`HEADER = "X-Request-Id"`, `MDC_KEY = "requestId"`), validación del valor entrante (`[A-Za-z0-9._:-]{1,64}`) y `current()`, que devuelve el requestId del MDC como `Optional`. Es el único punto que conoce la clave del MDC; lo usan el filtro, el advice de errores y el publicador de RabbitMQ.
- `RequestIdFilter extends OncePerRequestFilter`, `@Order(Ordered.HIGHEST_PRECEDENCE)` para que el requestId exista antes que cualquier otro filtro (seguridad, si llega) y su log:
  1. Toma la cabecera si es válida o genera un UUID.
  2. Lo pone en el MDC y en la cabecera `X-Request-Id` de la respuesta **antes** de llamar a la cadena (después la respuesta puede estar ya enviada).
  3. Llama a la cadena y, en un `finally`, escribe el log de acceso (`{} {} -> {} ({} ms)` con método, `getRequestURI()`, estado y duración medida con `System.nanoTime()`) y quita la clave del MDC.
  - Si la cadena lanza una excepción no tratada (no debería: `ApiExceptionHandler` captura `Exception`), el log de acceso indica 500.
  - `/actuator/**` pasa por el filtro (lleva requestId y cabecera) pero no genera log de acceso, para no llenar el log con las comprobaciones de salud.
- La validación evita la inyección en el log (saltos de línea que falsifiquen líneas) y que un cliente meta valores enormes.

Alternativas: un `HandlerInterceptor` no ve las peticiones que no llegan a un controlador (404 de recursos estáticos, errores de filtros); Micrometer Tracing da `traceId` pero es otra dependencia y otro formato (Non-Goal).

### 3. `requestId` en Problem Details con un `ResponseBodyAdvice`

`ProblemDetailRequestIdAdvice` (`@RestControllerAdvice`, en `exception/`) implementa `ResponseBodyAdvice<Object>`: si el cuerpo es un `ProblemDetail`, le añade la propiedad `requestId` desde `RequestIds.current()`. Cubre de una vez los `@ExceptionHandler` propios y los errores de Spring MVC que resuelve `ResponseEntityExceptionHandler` (405, 404 de rutas, JSON mal formado), sin tocar cada método de `ApiExceptionHandler`.

Alternativa: sobrescribir `handleExceptionInternal` y añadirlo en cada handler propio. Más puntos que recordar al añadir un handler nuevo.

### 4. Trazas de `RabbitMessagePublisher`

- Antes de enviar: INFO `Publicando mensaje {id} en exchange {} con routing key {}`.
- Confirmado y enrutado: INFO `Mensaje {id} confirmado por RabbitMQ en {} ms` (desde antes del `send` hasta la confirmación).
- Cada fallo: WARN con el `id` y la causa (sin conexión, rechazo con su motivo, no enrutable con exchange, routing key y `replyText`, sin confirmación en `confirmTimeout`, interrumpido). **Sin traza de excepción**: la escribe una sola vez `ApiExceptionHandler` al traducir a 503 (spec: un único registro del fallo). Para no duplicar texto, el WARN usa el mismo mensaje que la `MessagePublishException` que se lanza a continuación (un método privado `fail(...)` que registra y crea la excepción).
- Nunca se escriben `description` ni `detail`.
- Cabecera AMQP `x-request-id` = `RequestIds.current()` si hay requestId; si no, no se añade. Así `messaging.rabbit` depende de `logging`, no del filtro ni de la capa web, y el puerto `MessagePublisher` / `OutboundMessage` no cambia (la correlación es un detalle del transporte, como el `message-id`).

`MessageService` no se toca: el requestId ya está en el MDC del hilo de la petición, y la publicación es síncrona en ese hilo.

### 5. Tests de trazas con un appender en memoria

En los tests unitarios (sin Spring) Log4j2 no carga `log4j2-spring.xml` y usa su configuración por defecto, que solo muestra ERROR: `OutputCaptureExtension` no vería los INFO/WARN. Se añade en tests un helper `LogCapture` (extensión JUnit 5) que engancha un appender en memoria al logger de la clase probada, fija su nivel y guarda los eventos (nivel, mensaje formateado, MDC, excepción); al terminar lo quita. Así los tests de `RequestIdFilter` y `RabbitMessagePublisher` comprueban nivel, texto y requestId sin depender de la configuración cargada.

El formato de línea real (patrón de `log4j2-spring.xml`) se comprueba en un `*ApiTest` con `OutputCaptureExtension`: ahí sí lo carga Spring Boot.

Alternativa descartada: `log4j2-test.xml` en `src/test/resources`. Spring Boot también lo detecta y lo usaría en lugar de `log4j2-spring.xml` en los tests de Spring, que dejarían de probar la configuración real.

## Risks / Trade-offs

- [Alguna dependencia vuelve a traer Logback y hay dos bindings de SLF4J] → `dependency:tree` en las tareas; Spring Boot falla al arrancar si detecta ambos.
- [`%highlight` muestra códigos ANSI en consolas que no los interpretan (p. ej. la de Windows antigua)] → solo afecta a la consola; el fichero va sin colores. Igual que en el otro proyecto.
- [Una petición con `X-Request-Id` repetido o elegido por el cliente puede mezclar trazas] → es intencionado para correlacionar con el llamante; el formato restringido evita abusos. No se usa para nada de seguridad.
- [Log de acceso con un nivel INFO por petición más dos por mensaje enviado] → volumen bajo para esta API; se puede subir el nivel de `com.dc.pet.logging` con `logging.level`.
- [El WARN del publicador y el WARN de `ApiExceptionHandler` dicen lo mismo en un fallo] → el primero da contexto en el momento (exchange, tiempos) y el segundo la traza; se asume a cambio de que el publicador también traza cuando lo usa otro componente sin pasar por el handler.

## Migration Plan

Sin migración de datos. Al desplegar, la aplicación crea `logs/` en el directorio de trabajo (o usa `LOG_PATH` / `logging.file.path`). Rollback: volver a la versión anterior; los ficheros de `logs/` se pueden borrar.
