# Guía de Defensa en Vivo EP3 — MesaTech Cloud

**Integrantes del equipo:** Jason Mancilla, Álvaro Marín, Felipe Pino  
**Duración sugerida de presentación:** 15 minutos + ronda de preguntas individuales

---

## 1. Reparto sugerido (15 minutos)

1. **Jason Mancilla (0:00 – 5:00) — Arquitectura, Continuidad EP2 y Producción Kafka:**
   - Explica el flujo completo `React (HTTPS nip.io) -> API Gateway (82amnqvqv5) -> Nginx -> BFF (JWT Entra v2 + roles) -> Catálogo (EC2 1) / Solicitudes (EC2 2)`.
   - Demuestra en vivo la creación de categoría por Administrador, su paso por `outbox_eventos` -> RabbitMQ (`mesatech.catalogo.exchange` -> `mesatech.solicitudes.categorias`) -> `categorias_locales`, y la creación de solicitud por Cliente con prioridad `Alta` (`ATENCION_PREFERENTE`) vs `Media` (`ATENCION_NORMAL`).
2. **Álvaro Marín (5:00 – 10:00) — Reglas en Services, Validación DTO y Afinidad de Key / Particiones:**
   - Muestra los 3 DTO (`SolicitudCreada`, `SolicitudEstado`, `PrioridadModificada`), sus anotaciones Jakarta Bean Validation y la validación previa en `KafkaListeners` (antes de invocar `ResultadoKafkaService`).
   - Explica el cambio de estado de una misma solicitud (`CREADA -> ASIGNADA -> EN_PROCESO -> RESUELTA -> CERRADA`), demostrando misma `key = solicitudId`, misma partición y offsets crecientes, más el cambio de prioridad (`Alta -> ALTA` `CORRECCION_FORMATO` vs `ALTA -> Urgente` `REQUIERE_REVISION`).
   - Ejecuta `validacion.sh` (inválido rechazado sin fila en RDS seguido de válido guardado con misma key `900001`).
3. **Felipe Pino (10:00 – 15:00) — Topología, Consumer Lag y Trazabilidad en Logs (`operacion.log`) + RDS:**
   - Muestra `topologia.sh` (3 tópicos × 3 particiones, 3 grupos con 3 miembros activos cada uno).
   - Explica el experimento de lag (`lag.py`: concurrencia 1 en `21.534 s` / `4.18 ev/s` vs concurrencia 3 en `7.644 s` / `11.775 ev/s` con lag pico 90), cómo calcular `LAG = LOG-END-OFFSET - CURRENT-OFFSET` y cómo los otros dos tópicos siguieron operando.
   - Toma un `eventId` real, lo busca en `operacion.log` (`ENVIO_CONFIRMADO` + `GUARDADO` o `RECHAZADO`) y verifica su fila en `kafka_resultados` del RDS propietario.

---

## 2. Comandos rápidos para la demostración en vivo

### Desde Windows PowerShell (equipo local)
```powershell
$PEM = "C:\Users\Jason\OneDrive\Escritorio\Cloud native\mesatech-ep3-key.pem"

# 1. Ver estado de contenedores en las 4 EC2
ssh -i $PEM ubuntu@184.193.105.51 "sudo docker ps"
ssh -i $PEM ubuntu@34.198.190.254 "sudo docker ps"
ssh -i $PEM ubuntu@184.193.102.173 "sudo docker ps"
ssh -i $PEM ubuntu@52.72.177.181 "sudo docker ps"

# 2. Probar 401 sin token y CORS en API Gateway
curl.exe -i https://82amnqvqv5.execute-api.us-east-1.amazonaws.com/v1/catalogo
curl.exe -i -X OPTIONS https://82amnqvqv5.execute-api.us-east-1.amazonaws.com/v1/catalogo -H "Origin: https://184.193.105.51.nip.io" -H "Access-Control-Request-Method: GET" -H "Access-Control-Request-Headers: authorization"

# 3. Buscar un eventId en el log exportado
Select-String -Path ".\evidencias\operacion\operacion.log" -Pattern "UUID_DEL_EVENTO"
```

### En EC2 Kafka (`52.72.177.181`)
```bash
cd ~/pruebas
bash topologia.sh
bash validacion.sh

# Ver lag en tiempo real por grupo y partición
sudo docker exec mesatech-kafka /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server 172.31.19.98:9092 --group mesatech-creadas-ep3 --describe
```

### En EC2 Catálogo (`184.193.105.51`) y Solicitudes (`34.198.190.254`)
```bash
# Buscar un eventId en logs en vivo (sin secretos)
sudo docker logs mesatech-solicitudes 2>&1 | grep "UUID_DEL_EVENTO"
sudo docker logs mesatech-catalogo 2>&1 | grep "UUID_DEL_EVENTO"

# Conectar a MySQL RDS (pedirá contraseña de forma interactiva, sin exponerla)
mysql -h mesatech-ep3-rds-solicitudes.c3yhdm0vubdm.us-east-1.rds.amazonaws.com -u admin -p --ssl-mode=REQUIRED solicitudes_db
mysql -h mesatech-ep3-rds-catalogo.c3yhdm0vubdm.us-east-1.rds.amazonaws.com -u admin -p --ssl-mode=REQUIRED catalogo_db
```

### Consultas SQL rápidas en RDS
```sql
-- Trazar un evento exacto
SELECT * FROM kafka_resultados WHERE event_id = 'UUID_DEL_EVENTO';
SELECT * FROM kafka_outbox WHERE event_id = 'UUID_DEL_EVENTO';

-- Ver orden por misma key y partición
SELECT entidad_id, particion, kafka_offset, clave, decision, valor_anterior, valor_nuevo
FROM kafka_resultados
WHERE entidad_id = 1
ORDER BY topico, kafka_offset;

-- Ver distribución en P0, P1, P2
SELECT topico, particion, COUNT(*) AS total
FROM kafka_resultados
WHERE entidad_id < 900000
GROUP BY topico, particion
ORDER BY topico, particion;
```

---

## 3. Cómo seguir un evento de extremo a extremo (para los 3 integrantes)

1. **Productor (operación real):** al crear/modificar la entidad en `SolicitudService` o `CatalogoService`, la misma transacción guarda la fila de negocio y un registro en `kafka_outbox` con `clave = entidadId`.
2. **Publicación confirmada:** el scheduler `KafkaOutbox` envía el JSON con `acks=all` e idempotencia; al recibir el `RecordMetadata` registra en `operacion.log`: `resultado=ENVIO_CONFIRMADO`, `topico`, `particion`, `offset`, `key`, `eventId`.
3. **Consumo y validación:** el `EventoDeserializer` mapea el tópico a su DTO tipado (`SolicitudCreada`, `SolicitudEstado` o `PrioridadModificada`); `KafkaListeners` valida con Jakarta Bean Validation + coincidencia `key == entidadId` + transición válida **antes** de llamar al service.
   - Si falla: registra `nivel=WARN ... resultado=RECHAZADO detalle=campo:Restriccion`, no escribe en RDS, confirma el offset y permite continuar al siguiente mensaje con la misma key.
   - Si pasa: `ResultadoKafkaService` verifica deduplicación por `eventId`, ejecuta `ReglasKafka` y persiste en `kafka_resultados` del RDS propietario; luego registra `resultado=GUARDADO detalle=DECISION`.

---

## 4. Preguntas frecuentes de defensa individual y respuestas verificadas

1. **¿Por qué eligieron esa `key` y qué garantiza?**
   - Usamos `solicitudId` (tópicos de solicitudes) y `prioridadId` (tópico de prioridades). Como Kafka asigna la partición mediante hash de la key (`murmur2`), todos los eventos de la misma entidad caen siempre en la **misma partición** y se leen en orden estricto de `offset` creciente (por ejemplo, solicitud `1` en P0 offsets `0, 2, 3, 4`).
2. **¿Cómo evitan perder eventos o duplicar resultados si cae un servicio?**
   - En producción usamos **outbox transaccional** (`kafka_outbox`) y envío síncrono con `acks=all` y `enable.idempotence=true`. Si falla después de confirmar el envío y antes de marcar `publicado=true`, puede reenviar (*at-least-once*); por eso el consumidor deduplica de forma persistente por `eventId` (PK de `kafka_resultados`), registrando `DUPLICADO` sin insertar segunda fila.
3. **¿Cómo manejan fallos de contrato vs fallos transitorios?**
   - **Fallo de contrato (dato inválido o JSON malformado):** se rechaza antes del service con `RECHAZADO` y `campo:motivo` en `operacion.log` sin escritura en RDS, y el offset se confirma para no bloquear la partición. No hay DLT separado; el destino del rechazo es el log estructurado.
   - **Fallo transitorio (ej. caída temporal de RDS):** `DefaultErrorHandler` aplica `FixedBackOff(1000L, 2L)` (2 reintentos separados por 1 s); si se agotan, registra `REINTENTOS_AGOTADOS` en `operacion.log`.
4. **¿Por qué concurrencia 3 mejoró el tiempo de recuperación de 21.534 s a 7.644 s y qué revisaría un operador si el lag de una partición no baja?**
   - Con 3 particiones equilibradas (30 mensajes c/u) y 3 miembros en `mesatech-creadas-ep3`, cada hilo procesa 1 partición en paralelo (aceleración de **2.82x**). Si una sola partición mantiene lag alto, el operador revisaría: sesgo de `key` (*hot key*), estado del consumidor asignado (`--members --verbose`), rebalances constantes o errores/bloqueos en RDS (`REINTENTOS_AGOTADOS` en `operacion.log`). Recordar que `MaxFollowerLag` de KRaft mide replicación del broker y no *consumer lag*.
5. **¿Dónde se guarda cada decisión y por qué?**
   - Respetando la propiedad de datos de microservicios: `mesatech.solicitudes.creadas` y `mesatech.solicitudes.estados` persisten en `solicitudes_db` (EC2 Solicitudes); `mesatech.catalogo.prioridades` persiste en `catalogo_db` (EC2 Catálogo).
