# Informe de Aceptación EP3 — MesaTech Cloud

- **Asignatura:** DSY1107 · Desarrollo Cloud Native I (Duoc UC)
- **Integrantes:** Jason Mancilla, Álvaro Marín, Felipe Pino
- **Repositorio y ramas:** `JasonDuocuc/MesaTech-CloudNative` — base `develop` (`446e1fb47d1057fd678d592783e0e9b8c76cc734`), rama de trabajo `feature/ep3-kafka` integrada en `develop` y `main`
- **Fecha de ejecución:** 2026-12-02 UTC
- **Entorno verificado:**
  - Región AWS: `us-east-1` (`vpc-0fbb0f98e6ab3b2f8`)
  - **EC2 Catálogo + BFF + Frontend:** `184.193.105.51` (privada `172.31.19.201`, Ubuntu 24.04 LTS, Nginx 1.24.0, TLS Let's Encrypt válido hasta `2027-03-02`). Propietario de RDS `catalogo_db` (`mesatech-ep3-rds-catalogo.c3yhdm0vubdm.us-east-1.rds.amazonaws.com:3306`, MySQL `8.4.11`).
  - **EC2 Solicitudes:** `34.198.190.254` (privada `172.31.31.77`, Ubuntu 24.04 LTS). Propietario de RDS `solicitudes_db` (`mesatech-ep3-rds-solicitudes.c3yhdm0vubdm.us-east-1.rds.amazonaws.com:3306`, MySQL `8.4.11`).
  - **EC2 RabbitMQ:** `184.193.102.173` (privada `172.31.24.189`, `rabbitmq:4.1.8-management`, vhost `mesatech`).
  - **EC2 Kafka:** `52.72.177.181` (privada `172.31.19.98`, `apache/kafka:4.1.1` en modo KRaft, broker 1, RF 1, 3 tópicos × 3 particiones).
  - **API Gateway HTTP API:** `mesatech-ep3-api-http` (`https://82amnqvqv5.execute-api.us-east-1.amazonaws.com`, ruta `ANY /{proxy+}`, etapa `$default`, CORS para `https://184.193.105.51.nip.io`).
  - **Frontend SPA:** `https://184.193.105.51.nip.io` (React 19.2.8, Vite 8.3.0, TypeScript 6.0.2, MSAL Browser 5.22.0, Microsoft Entra ID tenant `b879f371-18ff-493d-bab2-fa8858c6b64f`).
  - **Backend:** Java 17 (Temurin 17 en Docker / compilado y probado en local con JDK 21.0.13.1 release 17), Spring Boot `4.1.1`, Spring Kafka `4.1.1`, Kafka Clients `4.2.1`, Spring AMQP.

---

## 1. Matriz de pruebas de aceptación (CP01–CP14)

| ID | Entrada / actividad | Resultado esperado | Resultado obtenido | Evidencia y hora UTC |
|---|---|---|---|---|
| **CP01** | Administrador crea categoría `Redes EP3` (id=1) y prioridades `Alta` (1), `Media` (2), `Baja` (3), `Critica` (4), `Normal` (5) desde React | Persistencia en `catalogo_db`, evento `CATEGORIA_CREADA` publicado por RabbitMQ y replicado en `solicitudes_db.categorias_locales` | **Aprobado:** `outbox_eventos` muestra `8ab37224-4b73-4cb6-b2bb-a3c0bbc22f5e` en estado `PUBLICADO`; `solicitudes_db.categorias_locales` contiene `categoria_id=1`, `nombre=Redes EP3` | `evidencias/f5-aceptacion-rds.txt` (`2026-12-02T04:42:17Z`) |
| **CP02** | Cliente crea 6 solicitudes con `Redes EP3` desde React hacia API Gateway -> BFF -> Solicitudes | HTTP 201, filas en `solicitudes_db.solicitudes`, eventos en `kafka_outbox` y tópico `mesatech.solicitudes.creadas` | **Aprobado:** 6 solicitudes creadas (`id` 1 a 6), 6 eventos publicados en `kafka_outbox` y confirmados (`ENVIO_CONFIRMADO`) | `evidencias/f5-aceptacion-rds.txt`, `evidencias/operacion/operacion.log` (`04:44:21Z–04:44:47Z`) |
| **CP03** | Continuidad v1/v2, rechazo sin token (401) y rechazo por rol insuficiente (403) | `GET /v1/catalogo` sin token -> 401; `OPTIONS` CORS -> 204; `/v2/solicitudes/mias` -> 200 desde React; `/v1/solicitudes/mias` -> 200 y rutas Admin con rol `CLIENTE` -> 403 | **Aprobado:** Gateway `GET /v1/catalogo` sin token -> `401`, `OPTIONS` -> `204` (`access-control-allow-origin: https://184.193.105.51.nip.io`); en SPA `/v2/solicitudes/mias` -> `200`; en `BffSecurityTests` (`MockMvc` JWT `CLIENTE`) `/v1/solicitudes/mias` -> `200`, `/v2/solicitudes/mias` -> `200`, `POST /v1/catalogo/categorias` y `GET /v1/seguimiento/prioridades` -> `403` *(el endpoint directo `/v1/solicitudes/mias` y 403 sobre Gateway no se ejecutaron con token CLI por MFA/bloqueo ROPC en Entra, verificados mediante `BffSecurityTests`)* | `evidencias/f4-gateway-cors.txt`, `evidencias/f5-cp03-api-gateway.txt`, `backend/bff/src/test/java/cl/mesatech/bff/BffSecurityTests.java` (`04:18Z–04:56Z`) |
| **CP04** | Regla de creación en `solicitudes-service`: solicitudes con prioridad `Alta` (`id` 1, 2) y no `Alta` (`Media`/`Baja`/`Normal`, `id` 3–6) | `Alta` -> `ATENCION_PREFERENTE`; demás válidas -> `ATENCION_NORMAL` en `solicitudes_db.kafka_resultados` | **Aprobado:** `id=1` (`eventId=f9182e1a-...`, P0 offset 124) y `id=2` (`3f3183c0-...`, P2 offset 124) -> `ATENCION_PREFERENTE`; `id` 3, 4, 5, 6 -> `ATENCION_NORMAL` | `evidencias/f5-aceptacion-rds.txt`, `evidencias/operacion/reconstruccion-eventid.txt` (`04:44:22Z–04:44:48Z`) |
| **CP05** | Operador asigna solicitud `id=1`, pasa a `EN_PROCESO`, registra atención, pasa a `RESUELTA` y `CERRADA`; además avanza solicitudes `2`, `3`, `4`, `5` | `CREADA->ASIGNADA` y `ASIGNADA->EN_PROCESO` -> `CONTINUA_SEGUIMIENTO`; `EN_PROCESO->RESUELTA` y `RESUELTA->CERRADA` -> `SALE_DE_ATENCION`. Misma key en misma partición con offsets crecientes | **Aprobado:** solicitud `id=1` (`clave=1`) procesada íntegramente en **P0** con offsets **`0 -> 2 -> 3 -> 4`** (`CONTINUA_SEGUIMIENTO`, `CONTINUA_SEGUIMIENTO`, `SALE_DE_ATENCION`, `SALE_DE_ATENCION`); solicitud `id=2` (`clave=2`) en **P2** con offsets **`3 -> 5 -> 7`** (`7458a9be-5daf-47f7-b153-9f62d4772a7a`) | `evidencias/f5-aceptacion-rds.txt`, `evidencias/operacion/operacion.log` (`04:45:29Z–04:47:41Z`) |
| **CP06** | Administrador renombra prioridades desde React: `Alta -> ALTA -> Urgente`, `Media -> MEDIA`, `Baja -> Baja Prioridad`, `Critica -> CRITICA`, `Normal -> Estandar` | Cambio solo de mayúsculas/espacios -> `CORRECCION_FORMATO`; cambio sustantivo -> `REQUIERE_REVISION` en `catalogo_db.kafka_resultados` | **Aprobado:** `id=1` `Alta->ALTA` (`bbb49b65-...`, P0 offset 0) -> `CORRECCION_FORMATO`; `ALTA->Urgente` (`781faae8-...`, P0 offset 1) -> `REQUIERE_REVISION`; `id=2` `MEDIA` -> `CORRECCION_FORMATO`; `id=3` `Baja Prioridad` -> `REQUIERE_REVISION`; `id=4` `CRITICA` -> `CORRECCION_FORMATO`; `id=5` `Estandar` (`1047ad2a-...`, P0 offset 2) -> `REQUIERE_REVISION` | `evidencias/f5-aceptacion-rds.txt`, `evidencias/operacion/operacion.log` (`04:48:57Z–04:52:16Z`) |
| **CP07** | Publicar JSON inválido (`creadas-invalido.json`) seguido de JSON válido (`creadas-valido.json`) con la misma key `900001` | Rechazo con `prioridadNombre:NotBlank`, cero escritura en `solicitudes_db`, y procesamiento posterior del válido con misma key | **Aprobado:** inválido `8d6d7bb1-a5e2-4403-b51c-fdb9bcc19775` (P1 offset 128) -> `RECHAZADO detalle=prioridadNombre:NotBlank` (0 filas en RDS); válido `b6a50e9f-d77d-48c5-8d4f-76fc7146f5f8` (P1 offset 129) -> `GUARDADO detalle=ATENCION_PREFERENTE` | `evidencias/validacion-publicacion-final.log`, `evidencias/validacion-verificacion-rds.txt`, `evidencias/operacion/operacion.log` (`04:55:38Z`) |
| **CP08** | Publicar JSON inválido (`estados-invalido.json`) seguido de JSON válido (`estados-valido.json`) con la misma key `900001` | Rechazo con `estadoNuevo:Pattern`, cero escritura en RDS, y procesamiento posterior del válido | **Aprobado:** inválido `e9f59446-8f2d-4796-8fba-6dc8df31d579` (P1 offset 4) -> `RECHAZADO detalle=estadoNuevo:Pattern`; válido `d5bd082b-646b-4c3d-b9bd-815dfdc1ac1a` (P1 offset 5) -> `GUARDADO detalle=SALE_DE_ATENCION` | `evidencias/validacion-publicacion-final.log`, `evidencias/validacion-verificacion-rds.txt`, `evidencias/operacion/operacion.log` (`04:55:40Z`) |
| **CP09** | Publicar JSON inválido (`prioridades-invalido.json`) seguido de JSON válido (`prioridades-valido.json`) con la misma key `900001` | Rechazo con `nombreNuevo:NotBlank`, cero escritura en `catalogo_db`, y procesamiento posterior del válido | **Aprobado:** inválido `d35ce39f-cfee-448d-afcb-e6991d3af14c` (P1 offset 3) -> `RECHAZADO detalle=nombreNuevo:NotBlank`; válido `0bcb34b5-a07f-4ee4-8ffc-999739f4b226` (P1 offset 4) -> `GUARDADO detalle=REQUIERE_REVISION` | `evidencias/validacion-publicacion-final.log`, `evidencias/validacion-verificacion-rds.txt`, `evidencias/operacion/operacion.log` (`04:55:43Z`) |
| **CP10** | Topología de 3 tópicos × 3 particiones, asignaciones reales de los 3 grupos y distribución en P0, P1, P2 con entidades de dominio (`entidad_id < 900000`) | 3 miembros por grupo (1 partición c/u) y actividad real en P0, P1 y P2 de los 3 tópicos | **Aprobado:** `mesatech-creadas-ep3` (P0=2, P1=2, P2=2), `mesatech-estados-ep3` (P0=6, P1=2, P2=5) y `mesatech-prioridades-ep3` (P0=3, P1=1, P2=2), cada grupo con 3 miembros activos asignados | `evidencias/topologia-grupos.txt`, `evidencias/topologia-post-lag.txt`, `evidencias/f5-aceptacion-rds.txt` |
| **CP11** | Experimento de lag en `mesatech.solicitudes.creadas` con lote de 90 eventos (30 por partición), `demoraMs=200` y **concurrencia 1** | Lag pico 90 (`LOG-END-OFFSET - CURRENT-OFFSET`), 1 miembro asignado a P0, P1, P2, recuperación a lag 0 | **Aprobado:** 1 consumidor (`consumer-mesatech-creadas-ep3-7`) con particiones `0,1,2`; lag inicial `90` (30+30+30), recuperación observada en **21.534 s**, tasa observada **4.18 eventos/s**, lag final `0` | `evidencias/lag-20261202-040325/lag.csv`, `resumen.csv`, `asignacion-1.txt` (`04:03:36Z–04:04:11Z`) |
| **CP12** | Lote equivalente de 90 eventos (mismas keys, 30 por partición), `demoraMs=200` y **concurrencia 3** | Lag pico 90, 3 miembros (1 partición c/u), recuperación a lag 0 más rápida que concurrencia 1 | **Aprobado:** 3 consumidores (`-8`, `-9`, `-10`) con 1 partición c/u (`1`, `2`, `0`); lag inicial `90` (30+30+30), recuperación observada en **7.644 s**, tasa observada **11.775 eventos/s**, lag final `0` | `evidencias/lag-20261202-040325/lag.csv`, `resumen.csv`, `asignacion-3.txt` (`04:04:21Z–04:04:41Z`) |
| **CP13** | Otros 2 tópicos activos (`mesatech.solicitudes.estados` y `mesatech.catalogo.prioridades`) mientras `creadas` está pausado | Los otros 2 tópicos siguen consumiendo y guardando en sus RDS sin esperar a `creadas` | **Aprobado:** eventos `ad818308-...`, `9c5cca6b-...` (`SALE_DE_ATENCION` en `solicitudes_db`) y `c42b0a72-...`, `72c26a95-...` (`REQUIERE_REVISION` en `catalogo_db`) procesados durante la pausa | `evidencias/lag-20261202-040325/otros-topicos-1.jsonl`, `otros-topicos-3.jsonl`, `evidencias/lag-verificacion-rds.txt` |
| **CP14** | Archivo `operacion.log` sanitizado y búsqueda por `eventId` reconstruyendo un éxito y un rechazo | `operacion.log` con campos UTC, nivel, servicio, grupo, tópico, partición, offset, key, eventId y resultado; reconstrucción completa sin secretos | **Aprobado:** `operacion.log` (61 líneas, 0 fugas de tokens/contraseñas/emails) y reconstrucción verificada para `f9182e1a-...`, `7458a9be-...`, `1047ad2a-...` (éxitos) y `8d6d7bb1-...` (rechazo sin fila en RDS) | `evidencias/operacion/operacion.log`, `evidencias/operacion/reconstruccion-eventid.txt` |

---

## 2. Justificación de contratos JSON y validaciones Jakarta Bean Validation

Cada tópico recibe un DTO Java tipado mediante `EventoDeserializer`, y `KafkaListeners` ejecuta `jakarta.validation.Validator` más reglas de consistencia **antes** de invocar a `ResultadoKafkaService`.

| DTO / Tópico | Campo | Anotaciones Jakarta | Dominio permitido y justificación |
|---|---|---|---|
| `SolicitudCreada` (`mesatech.solicitudes.creadas`) | `eventId` | `@NotBlank`, `@Pattern(UUID)` | Identificador único obligatorio (36 chars hex+guiones) para trazabilidad en logs y deduplicación en `kafka_resultados` |
| `SolicitudCreada` | `tipoEvento` | `@NotBlank`, `@Pattern("SOLICITUD_CREADA")` | Fija exactamente el contrato esperado para evitar procesar mensajes cruzados |
| `SolicitudCreada` | `fechaEvento` | `@NotNull` | Marca temporal ISO-8601 UTC obligatoria de origen del evento |
| `SolicitudCreada` | `solicitudId` | `@NotNull`, `@Positive` | ID entero positivo (> 0) de la entidad propietaria y `key` del mensaje |
| `SolicitudCreada` | `prioridadNombre` | `@NotBlank`, `@Size(max=100)` | Texto no vacío de hasta 100 caracteres para evaluar si es `Alta` (`ATENCION_PREFERENTE`) o `ATENCION_NORMAL` |
| `SolicitudEstado` (`mesatech.solicitudes.estados`) | `eventId`, `tipoEvento`, `fechaEvento`, `solicitudId` | Mismas reglas base (`SOLICITUD_ESTADO_CAMBIADO`) | Identificación, momento UTC, clave positiva y tipo estricto |
| `SolicitudEstado` | `estadoAnterior`, `estadoNuevo` | `@NotBlank`, `@Pattern(CREADA\|ASIGNADA\|EN_PROCESO\|RESUELTA\|CERRADA\|CANCELADA)` | Solo admite los 6 estados oficiales del enum EP2; además `KafkaListeners` exige transición válida del flujo (`ReglasKafka.transicion`) |
| `PrioridadModificada` (`mesatech.catalogo.prioridades`) | `eventId`, `tipoEvento`, `fechaEvento`, `prioridadId` | Mismas reglas base (`PRIORIDAD_MODIFICADA`, `@Positive`) | Identificación, momento UTC y clave positiva de la prioridad |
| `PrioridadModificada` | `nombreAnterior`, `nombreNuevo` | `@NotBlank`, `@Size(max=100)` | Ambos obligatorios no vacíos (máx. 100 chars); `KafkaListeners` rechaza si son idénticos (`sin_cambio`) y valida `record.key == entidadId` en los 3 DTO |

---

## 3. Comparación de concurrencia y análisis de Consumer Lag

### Resumen comparativo medido (`evidencias/lag-20261202-040325/resumen.csv`)

| Concurrencia | Miembros activos en `mesatech-creadas-ep3` | Volumen del lote | Distribución por partición | Lag pico total | Tiempo observado de recuperación (s) | Tasa observada (eventos/s) | Lag total final |
|---:|---|---:|---|---:|---:|---:|---:|
| **1** | 1 miembro (`consumer-...-7` -> P0, P1, P2) | 90 | 30 en P0, 30 en P1, 30 en P2 | 90 (30+30+30) | **21.534** | **4.18** | 0 |
| **3** | 3 miembros (`-10`->P0, `-8`->P1, `-9`->P2) | 90 | 30 en P0, 30 en P1, 30 en P2 | 90 (30+30+30) | **7.644** | **11.775** | 0 |

### Cálculo por partición (`LAG = LOG-END-OFFSET - CURRENT-OFFSET`)
- **Concurrencia 1 (en acumulación, `2026-12-02T04:03:43.405790Z`):**
  - P0: `93 - 63 = 30`, P1: `95 - 65 = 30`, P2: `93 - 63 = 30` -> Total = `30 + 30 + 30 = 90`.
  - Durante la recuperación (`04:03:53Z` a `04:04:07Z`), la lectura es secuencial entre particiones sobre un único hilo (`P0 -> 0` primero, luego `P1 -> 0` y `P2 -> 0` al `04:04:11Z`).
- **Concurrencia 3 (en acumulación, `2026-12-02T04:04:27.860838Z`):**
  - P0: `124 - 94 = 30`, P1: `126 - 96 = 30`, P2: `124 - 94 = 30` -> Total = `30 + 30 + 30 = 90`.
  - A las `04:04:37.689730Z`, las **tres particiones avanzan en paralelo exactamente al mismo ritmo** (`P0: 18`, `P1: 18`, `P2: 18`, total `54`), llegando las tres a `lag = 0` simultáneamente a las `04:04:41.988690Z`.

### Interpretación y diagnóstico operativo
1. **Por qué cambió el rendimiento:** con `demoraMs=200` por evento (simulando latencia de procesamiento/persistencia), 1 solo consumidor requiere mínimo `90 * 0.2 s = 18.0 s` más commits, transacciones RDS y polling (`21.534 s` reales). Con 3 consumidores y 3 particiones equilibradas (30 eventos cada una), los 3 hilos procesan `30 * 0.2 s = 6.0 s` en paralelo (`7.644 s` reales incluyendo el intervalo de muestreo de 1 s de `lag.py` y transacciones en RDS), logrando una aceleración observada de **2.82x** (`11.775 / 4.18`). No es exactamente 3.0x debido al overhead de rebalanceo inicial, commits por registro, pool de conexiones a MySQL y latencia de muestreo CLI.
2. **Qué revisaría un operador si el lag de una sola partición permanece alto:**
   - **Sesgo de keys (*hot key*):** verificar si la mayoría de los eventos usan la misma `key` (por ejemplo una sola entidad muy activa que cae siempre en esa partición).
   - **Estado del miembro asignado:** inspeccionar `kafka-consumer-groups.sh --describe --members --verbose` para detectar si un consumidor está caído, en rebalanceo continuo o atascado.
   - **Errores o lentitud de base de datos / bloqueos:** revisar `operacion.log` en busca de `REINTENTOS_AGOTADOS`, excepciones JPA/MySQL, deadlocks o saturación de conexiones en RDS.
   - **Diferencia con KRaft:** no confundir el *consumer lag* (`LOG-END-OFFSET - CURRENT-OFFSET` de un grupo consumidor) con `MaxFollowerLag` de replicación KRaft del broker.

---

## 4. Correspondencia con la pauta (100 puntos)

| Criterio | Puntos máx. | Evidencia verificable |
|---|---:|---|
| Continuidad EP2 | 10 | `evidencias/f2-preflight-aws.txt`, `evidencias/f3-despliegue-backends.txt`, `evidencias/f4-gateway-cors.txt`, `evidencias/f5-aceptacion-rds.txt`, `BffSecurityTests` |
| Producción Kafka | 15 | `evidencias/f5-aceptacion-rds.txt`, `evidencias/operacion/operacion.log`, `pruebas/json/*.json` |
| Validación DTO | 15 | `evidencias/validacion-publicacion-final.log`, `evidencias/validacion-verificacion-rds.txt`, `KafkaListenersTest.java` |
| Services y RDS | 15 | `evidencias/f5-aceptacion-rds.txt` (6 decisiones en `solicitudes_db` y `catalogo_db`), `ReglasKafkaTest.java` |
| Particiones y grupos | 10 | `evidencias/topologia-grupos.txt`, `evidencias/topologia-post-lag.txt`, `evidencias/f5-aceptacion-rds.txt` |
| Consumer lag | 15 | `evidencias/lag-20261202-040325/` (`lag.csv`, `resumen.csv`, `asignacion-1.txt`, `asignacion-3.txt`, `otros-topicos-*.jsonl`), `evidencias/lag-verificacion-rds.txt` |
| Operación y logs | 10 | `evidencias/operacion/operacion.log`, `evidencias/operacion/reconstruccion-eventid.txt` |
| Defensa individual | 10 | Preparación en `docs/GUIA_DEFENSA.md` (evaluación en vivo del docente a Jason, Álvaro y Felipe) |
