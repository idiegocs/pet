# Proposal

## Why

Hoy la aplicación solo se comunica por su API REST síncrona y no tiene forma de enviar información a otros sistemas de forma asíncrona. Un componente de mensajería sobre RabbitMQ permite publicar mensajes en un exchange para que otros servicios los consuman a su ritmo. Si se diseña desacoplado del dominio y del broker, la aplicación (o futuras funcionalidades, como eventos de mascotas) podrá publicar sin depender de RabbitMQ directamente.

## What Changes

- Nuevo componente de publicación de mensajes, desacoplado:
  - un puerto (interfaz) neutro, sin tipos de RabbitMQ ni del dominio de mascotas;
  - un adaptador RabbitMQ que lo implementa.
- Declaración automática de la topología al conectar con el broker: un exchange `direct` durable y una cola durable, enlazados con una routing key. Los nombres son configurables y tienen valores por defecto.
- Publicación con confirmación del broker (publisher confirms) y detección de mensajes no enrutables: un mensaje solo se da por enviado si el broker lo acepta y llega a una cola.
- Nuevo endpoint REST `POST /api/v1/messages`:
  - recibe `description` (texto, máx. 255) y `detail` (objeto JSON libre);
  - publica en el exchange (`application/json`) un mensaje `{id, description, detail}`, con un `id` (UUID) generado por la aplicación;
  - responde `202 Accepted` con el `id`;
  - responde `400` con `errors[]` si falta la descripción o el detalle no es un objeto JSON con contenido;
  - responde `503` (Problem Details) si RabbitMQ no está disponible o no confirma el mensaje.
- En desarrollo se usa el RabbitMQ que ya corre en Docker en la máquina (contenedor `rabbitmq`, imagen `rabbitmq:4-management`, puertos 5672 y 15672), sin añadirlo a `compose.yaml`. Los tests de integración levantan su propio RabbitMQ con Testcontainers.

Decisiones de alcance:
- Solo publicación. La aplicación no consume la cola; los mensajes se ven en la consola de gestión de RabbitMQ o los lee otro servicio.
- El cliente REST no elige exchange ni routing key: el destino es el configurado.
- No se publican eventos de especies, razas o mascotas en este cambio. El componente queda listo para hacerlo más adelante.
- Sin reintentos ni almacenamiento local de los mensajes que fallan: el error se devuelve al cliente para que reintente.
- Sin autenticación en el endpoint, igual que el resto de la API.

## Capabilities

### New Capabilities
- `message-publishing`: publicación de mensajes (`id`, `description`, `detail`) en RabbitMQ a través de un puerto desacoplado. Incluye la topología (exchange, cola y binding), la confirmación de entrega y la entrada REST `POST /api/v1/messages`.

### Modified Capabilities
- `api-conventions`:
  - nuevo requisito de códigos de estado para operaciones asíncronas: `202` (aceptado para envío) y `503` (dependencia externa no disponible);
  - la documentación interactiva incluye el endpoint de mensajes.

## Impact

- **Dependencias nuevas**: `spring-boot-starter-rabbitmq` (en Spring Boot 4, `spring-boot-starter-amqp` es el cliente genérico de AMQP 1.0); en tests, `spring-boot-starter-rabbitmq-test` y el módulo RabbitMQ de Testcontainers.
- **Infraestructura**: `compose.yaml` no cambia; se usa el contenedor `rabbitmq` existente (AMQP en 5672, consola de gestión en 15672). Para publicar mensajes hace falta RabbitMQ levantado. La aplicación arranca sin él, pero `/actuator/health` lo refleja.
- **Configuración**: `application.yaml` gana la conexión a RabbitMQ y las propiedades `pet.messaging.*` (exchange, cola, routing key, tiempo máximo de confirmación).
- **Código**: nuevo paquete `com.dc.pet.messaging`, más `MessageController`, `MessageService`, `MessageRequest`/`MessageAcceptedResponse` con una validación propia para `detail`, y una excepción traducida a 503 en `ApiExceptionHandler`.
- **Tests**: `TestcontainersConfiguration` levanta también RabbitMQ, así que los tests de integración tardan algo más en arrancar.
- **API pública nueva**: `POST /api/v1/messages`.
- **Base de datos**: sin cambios.
- **Versión**: 0.2.0 (MINOR, funcionalidad nueva compatible).
