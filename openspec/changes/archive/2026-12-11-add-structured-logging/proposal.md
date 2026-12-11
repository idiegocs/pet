# Proposal

## Why

Hoy la aplicación escribe con el formato por defecto de Logback, solo en consola, y casi no deja trazas: no hay forma de saber qué líneas de log pertenecen a la misma petición HTTP, ni de seguir un mensaje desde que llega a `POST /api/v1/messages` hasta que RabbitMQ lo confirma o lo rechaza, y el log se pierde al cerrar la consola. Un formato de línea fijo con un identificador por petición, también en un fichero rotativo, permite filtrar por petición con `grep` y diagnosticar los 503 de la mensajería. Se sigue la misma configuración que el otro proyecto del equipo (`notification-consumer`), para que los logs de ambos se lean igual.

## What Changes

- Sustituir Logback por **Log4j2** (`spring-boot-starter-log4j2`, excluyendo `spring-boot-starter-logging`) con un `log4j2-spring.xml` propio.
- **Formato de línea fijo** en consola y fichero: `fecha ISO-8601 con zona  NIVEL [hilo] [requestId] logger:línea - mensaje` y la excepción debajo. En consola el nivel va coloreado.
- **Fichero rotativo** `logs/pet.log` (carpeta configurable con `LOG_PATH`): rota cada día o al llegar a 10 MB, comprimido, y se conservan los 7 más recientes.
- **requestId por petición**: un filtro asigna a cada petición HTTP un identificador; reutiliza la cabecera `X-Request-Id` del cliente si es válida o genera un UUID. Aparece en cada línea de log de esa petición, se devuelve en la cabecera `X-Request-Id` de la respuesta y se incluye como propiedad `requestId` en los errores Problem Details.
- **Log de acceso**: una línea por petición al terminar, con método, ruta, estado y duración.
- **Más log en el envío a RabbitMQ**: inicio de la publicación, confirmación (con el tiempo de espera del broker) y cada tipo de fallo (no conecta, rechazado, no enrutable, sin confirmación a tiempo), con el `id` del mensaje, el exchange y la routing key. El contenido del mensaje no se escribe en el log.
- **Correlación con RabbitMQ**: el mensaje publicado lleva la cabecera AMQP `x-request-id` con el requestId de la petición que lo originó, para que el consumidor pueda continuar la traza. El cuerpo del mensaje no cambia.

## Capabilities

### New Capabilities
- `application-logging`: formato y destinos del log de la aplicación, identificador de petición (requestId) en el log y log de acceso de cada petición HTTP.

### Modified Capabilities
- `api-conventions`: toda respuesta lleva la cabecera `X-Request-Id` y los errores Problem Details incluyen `requestId`.
- `message-publishing`: trazas de la publicación (inicio, confirmación y fallos) y cabecera AMQP `x-request-id` en los mensajes publicados.

## Impact

- **Dependencias** (`pom.xml`): fuera Logback (`spring-boot-starter-logging`), entra `spring-boot-starter-log4j2`. Afecta también a los tests.
- **Configuración**: nuevo `src/main/resources/log4j2-spring.xml`; `logs/` en `.gitignore`.
- **Código**: nuevo filtro de requestId y log de acceso; `ProblemDetailRequestIdAdvice` (propiedad `requestId` en todo Problem Details); `RabbitMessagePublisher` (trazas y cabecera `x-request-id`).
- **API**: cabecera de respuesta nueva y propiedad nueva en Problem Details; ambos aditivos, sin romper clientes.
- **Mensajes AMQP**: cabecera nueva `x-request-id`; aditiva, los consumidores pueden ignorarla.
- **Operación**: la aplicación escribe en disco (`logs/` junto al directorio de trabajo, o `LOG_PATH`).
- **Versión**: 0.3.0 (funcionalidad nueva compatible), con su entrada en `CHANGELOG.md`.
