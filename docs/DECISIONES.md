# Decisiones Técnicas — MesaTech EP3

## 1. Arquitectura de tópicos y grupos de consumidores
- Se mantienen exactamente 3 tópicos de negocio activos simultáneamente con 3 particiones cada uno y factor de replicación 1 (limitación de broker único de laboratorio):
  - `mesatech.solicitudes.creadas` -> key `solicitudId` -> grupo `mesatech-creadas-ep3` -> `solicitudes-service` (`solicitudes_db`)
  - `mesatech.solicitudes.estados` -> key `solicitudId` -> grupo `mesatech-estados-ep3` -> `solicitudes-service` (`solicitudes_db`)
  - `mesatech.catalogo.prioridades` -> key `prioridadId` -> grupo `mesatech-prioridades-ep3` -> `catalogo-service` (`catalogo_db`)
- Cada servicio propietario de la entidad produce y consume sus propios eventos Kafka y escribe exclusivamente en su propia base RDS (`catalogo_db` o `solicitudes_db`).
- El flujo RabbitMQ de EP2 (`mesatech.catalogo.exchange` -> `mesatech.solicitudes.categorias`, routing key `categoria.creada`, vhost `mesatech`) se mantiene intacto con su tabla `outbox_eventos` independiente de `kafka_outbox`.

## 2. Confiabilidad, outbox y manejo de errores
- **Outbox transaccional Kafka:** las operaciones de dominio (`SolicitudService.crear`, `asignar`, `cambiarEstado` y `CatalogoService.actualizarPrioridad`) registran en `kafka_outbox` dentro de la misma transacción JPA. Se utiliza bloqueo pesimista (`PESSIMISTIC_WRITE`) en actualizaciones para preservar el orden de cambios de una entidad.
- **Publicación y reintentos:** `KafkaOutbox` publica en orden ascendente de `secuencia` con `acks=all`, `enable.idempotence=true` y `retries=3`. Si falla la confirmación del broker, detiene el lote y conserva el evento como no publicado para reintento posterior sin pérdida. Dado que una caída entre el `send().get()` confirmado y `marcarPublicado()` puede provocar reenvío (garantía *at-least-once*), el consumidor aplica deduplicación persistente por `eventId` (`kafka_resultados` PK).
- **Validación y rechazos:** `EventoDeserializer` deserializa al DTO tipado por tópico (`SolicitudCreada`, `SolicitudEstado`, `PrioridadModificada`) devolviendo `null` ante JSON malformado o tipo incompatible. `KafkaListeners` ejecuta `jakarta.validation.Validator` y reglas de consistencia (correspondencia `key == entidadId`, transición válida, cambio real de nombre) **antes** de invocar a `ResultadoKafkaService`. Los eventos inválidos emiten `WARN` en `OperacionLog` con campo y motivo, no generan fila en `kafka_resultados`, confirman el offset (`AckMode.RECORD`) y permiten procesar el siguiente evento válido con la misma key. No se implementa DLT; el destino del rechazo es el log operativo trazable.
- **Fallos transitorios:** `DefaultErrorHandler` aplica `FixedBackOff(1000L, 2L)` (2 reintentos separados por 1 segundo). Al agotarse los reintentos, registra `REINTENTOS_AGOTADOS` vía `OperacionLog.agotado` y avanza para evitar bloqueo permanente de la partición.

## 3. Reglas de negocio y normalización
- **Creación:** `ReglasKafka.creacion` normaliza con `strip()`, colapso de espacios y minúsculas (`Locale.ROOT`); `"alta"` resulta en `ATENCION_PREFERENTE`, el resto en `ATENCION_NORMAL`.
- **Cambio de estado:** `RESUELTA` o `CERRADA` resulta en `SALE_DE_ATENCION`; cualquier otra transición válida del dominio resulta en `CONTINUA_SEGUIMIENTO`, conservando `valorAnterior` y `valorNuevo`.
- **Cambio de nombre de prioridad:** `ReglasKafka.normalizar` en `catalogo-service` elimina espacios (`(?U)\s+` -> `""`) y convierte a minúsculas sin eliminar tildes ni caracteres alfabéticos: así un cambio solo de mayúsculas o espacios produce `CORRECCION_FORMATO`, mientras que cambios de acentos o palabras producen `REQUIERE_REVISION`. Asimismo, `CatalogoService.actualizarPrioridad` conserva el nombre tal como llega (sin `trim()`) para permitir detectar cambios reales de formato por espacios.

## 4. Concurrencia, control de lag y seguridad
- **Concurrencia por defecto:** `3` hilos por listener (`KAFKA_CONCURRENCY_*=3`) para alinear 1 miembro por partición (3 particiones por tópico).
- **Control interno de lag:** `ControlLag` (`/internal/ep3/lag`) está protegido por `@ConditionalOnProperty(name="mesatech.lag.enabled", havingValue="true")` (falso por defecto) y Nginx bloquea `/internal/` con HTTP 404. Se habilita únicamente durante el experimento de lag y se deshabilita al concluir.
- **Preflight CORS en Nginx tras API Gateway (`ANY /{proxy+}`):** al usar una ruta comodín `ANY /{proxy+}` en API Gateway HTTP API sin autorizador en Gateway, las peticiones `OPTIONS` se reenvían a Nginx/BFF y el BFF respondía `401`. Se agregó `if ($request_method = OPTIONS) { return 204; }` en el bloque `location ~ ^/v[12]/` de `nginx.conf` para que Nginx devuelva `204 No Content` y API Gateway adjunte las cabeceras CORS configuradas (`https://184.193.105.51.nip.io`).
- **Normalización LF en `deploy/aws/*.example` antes del build React:** al transferir archivos desde Windows con CRLF, cargar `frontend.env.example` en Bash introducía `\r` en las variables `VITE_*` e impedía la redirección MSAL (`loginRedirect`). Se normalizaron los saltos de línea a LF antes de compilar el bundle `index-D4xDEqjD.js`.
- **Versiones base:** Java 17 (compilación con JDK 21 local / Temurin 17 en Docker), Spring Boot `4.1.1`, Spring Kafka, MySQL Connector/J, React `19.2.8`, TypeScript `~6.0.2`, Vite `8.3.0`, MSAL Browser `5.22.0`.
