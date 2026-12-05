# MesaTech Cloud Native — EP3

**DSY1107 · Desarrollo Cloud Native I · Duoc UC**  
**Integrantes:** Jason Mancilla, Álvaro Marín, Felipe Pino  
Continuidad de EP2 con RabbitMQ y seguimiento operativo asíncrono con Apache Kafka.

## 1. Arquitectura y responsabilidades

```mermaid
flowchart LR
  U[React + Microsoft Entra ID] --> G[AWS API Gateway HTTP API]
  G --> N[Nginx HTTPS]
  N --> B[BFF JWT / roles]
  B --> C[Catálogo EC2]
  B --> S[Solicitudes EC2]
  C --> DC[(RDS catalogo_db)]
  S --> DS[(RDS solicitudes_db)]
  C --> R[RabbitMQ categoría creada]
  R --> S
  C --> K[Kafka prioridades]
  S --> K2[Kafka solicitudes creadas y estados]
  K --> C
  K2 --> S
```

| Componente | Dirección | Responsabilidad |
|---|---|---|
| Catálogo, BFF y frontend | 184.193.105.51 / 172.31.19.201 | Catálogo 8082 y BFF 8080 en loopback; Nginx 80/443 |
| Solicitudes | 34.198.190.254 / 172.31.31.77 | Microservicio privado 8081 |
| RabbitMQ 4.1.8 | 184.193.102.173 / 172.31.24.189 | AMQP 5672; gestión 15672 |
| Kafka 4.1.1 | 52.72.177.181 / 172.31.19.98 | KRaft, broker 1, 9092 privado |
| RDS Catálogo | mesatech-ep3-rds-catalogo.c3yhdm0vubdm.us-east-1.rds.amazonaws.com | MySQL 8.4.11, catalogo_db, 3306 |
| RDS Solicitudes | mesatech-ep3-rds-solicitudes.c3yhdm0vubdm.us-east-1.rds.amazonaws.com | MySQL 8.4.11, solicitudes_db, 3306 |
| API Gateway | https://82amnqvqv5.execute-api.us-east-1.amazonaws.com | HTTP API, etapa `$default` |
| Frontend previsto | https://184.193.105.51.nip.io | SPA HTTPS; debe registrarse en Entra |

Tecnologías del repositorio: Java 17, Spring Boot 4.1.1, Maven, Spring Kafka, Spring AMQP, JPA/Hibernate, React 19, TypeScript, Vite, MSAL, Docker Compose. Se conserva la base original de EP2, incluidos v1/v2, usuarios/roles y el flujo RabbitMQ de creación de categoría.

## 2. Eventos y decisiones

| Tópico (3 particiones, RF=1) | Key | Consumer group | RDS | Decisión |
|---|---|---|---|---|
| `mesatech.solicitudes.creadas` | solicitudId | `mesatech-creadas-ep3` | solicitudes_db | `ATENCION_PREFERENTE` si prioridad Alta (sin distinción de mayúsculas y espacios exteriores); `ATENCION_NORMAL` en los demás casos |
| `mesatech.solicitudes.estados` | solicitudId | `mesatech-estados-ep3` | solicitudes_db | `SALE_DE_ATENCION` si RESUELTA o CERRADA; `CONTINUA_SEGUIMIENTO` en los demás cambios válidos |
| `mesatech.catalogo.prioridades` | prioridadId | `mesatech-prioridades-ep3` | catalogo_db | `CORRECCION_FORMATO` si solo cambia el espacio o la capitalización; `REQUIERE_REVISION` si el nombre cambia sustancialmente |

La creación, asignación y cambio explícito de estado de una solicitud generan el evento dentro de la transacción de negocio. La modificación efectiva del nombre de una prioridad genera un evento; una actualización idéntica no genera cambio. RabbitMQ continúa usando `mesatech.catalogo.exchange`, `mesatech.solicitudes.categorias`, routing key `categoria.creada`, vhost `mesatech`. Su outbox es independiente de Kafka.

La tabla `kafka_outbox` registra los eventos pendientes en la misma transacción de negocio. Un publicador programado envía con key de entidad, `acks=all`, productor idempotente y hasta tres reintentos por envío; conserva los pendientes si falla. Una confirmación seguida de una caída antes de marcar publicado puede causar reenvío, por eso el consumidor deduplica por `eventId`. Se emplea bloqueo de fila en las operaciones de actualización para mantener el orden de cambios de una entidad. El publicador usa secuencia ascendente y un único publicador por servicio; no se garantiza orden entre tópicos diferentes.

Los listeners reciben `ConsumerRecord<String, DTO>` mediante un deserializador que selecciona el contrato por tópico. Validan con Jakarta Bean Validation antes de invocar el service. El resultado se guarda en `kafka_resultados` del RDS propietario, con eventId como PK, ID de entidad, key, tópico, grupo, partición, offset, valores anterior/nuevo, decisión y timestamps. El log de éxito se emite después de retornar la transacción. El offset se confirma por registro. El historial es una proyección operativa, no reejecuta las operaciones de dominio; un JSON de laboratorio no crea/modifica las entidades originales.

Contratos: UUID obligatorio, tipo fijo, fecha ISO-8601 UTC, ID positivo y key decimal igual al ID, nombres no vacíos de hasta 100 caracteres, estados del enum EP2 y transiciones válidas. Los DTO inválidos se rechazan y registran con campo y restricción sin guardar resultado; el siguiente registro puede continuar. Los errores transitorios del listener tienen dos reintentos adicionales, separados por 1 segundo; si se agotan se registra `REINTENTOS_AGOTADOS`, se permite avanzar y el operador debe corregir y reproducir el evento desde Kafka con el mismo UUID si no fue guardado. No se creó DLT; el destino de rechazo es el log operativo, y el original permanece en Kafka según retención. El broker privado usa PLAINTEXT y un solo nodo; esto es un laboratorio, no un clúster de alta disponibilidad.

Concurrencia por defecto: 3 por grupo; cada grupo consume un solo tópico. Se puede ajustar mediante `KAFKA_CONCURRENCY_CREADAS`, `KAFKA_CONCURRENCY_ESTADOS`, `KAFKA_CONCURRENCY_PRIORIDADES`. La key establece afinidad por partición; múltiples entidades pueden compartir partición. La concurrencia no cambia las particiones ni la garantía de orden dentro de una partición.

## 3. Estructura

- `backend/bff`: API pública protegida JWT, roles y scope `access_as_user`.
- `backend/catalogo-service`: CRUD, outbox RabbitMQ, productor/consumidor Kafka de prioridades.
- `backend/solicitudes-service`: solicitudes, atenciones, réplica de categorías, dos flujos Kafka.
- `frontend`: SPA React, inicio MSAL y seguimiento Kafka por eventId para operador/administrador.
- `deploy/aws`: Compose, variables de ejemplo y Nginx adaptados al ambiente EP3.
- `deploy/local`: infraestructura opcional para desarrollo local.
- `pruebas`: seis JSON, topología, validación, comparación de lag, SQL y exportación de logs.
- `docs/INFORME_PRUEBAS.md`: matriz de aceptación EP3 (CP01–CP14) con evidencias reales ejecutadas en AWS.
- `docs/GUIA_DEFENSA.md`: guion de 15 minutos, comandos rápidos y respuestas de defensa para los 3 integrantes.
- `docs/MATRIZ_RUBRICA.md`: correspondencia completa con los 20 subcriterios de la pauta.
- `docs/DECISIONES.md` y `docs/PROGRESO_EP3.md`: bitácora de arquitectura, hallazgos y progreso por fase.

## 4. Despliegue AWS

### 4.1. Preparación

Las cuatro EC2, los dos RDS, RabbitMQ y Kafka ya fueron configurados previamente. No recrear ni eliminar volúmenes existentes. Verificar que `docker compose ps` en RabbitMQ/Kafka muestre `Up`; los tres tópicos deben existir. Los endpoints privados y la conectividad MySQL fueron verificados en la sesión previa; todavía falta probar el código de esta entrega en AWS.

Descomprimir este ZIP en Windows. Desde PowerShell, ubicado en la carpeta que contiene `MesaTech-CloudNative`, copiar a las EC2 (ajustar la ruta de la llave):

```powershell
scp -i "C:\ruta\mesatech-ep3-key.pem" -r .\MesaTech-CloudNative ubuntu@184.193.105.51:~
scp -i "C:\ruta\mesatech-ep3-key.pem" -r .\MesaTech-CloudNative ubuntu@34.198.190.254:~
scp -i "C:\ruta\mesatech-ep3-key.pem" -r .\MesaTech-CloudNative\pruebas ubuntu@52.72.177.181:~
```

En las EC2 Catálogo y Solicitudes, instalar el complemento de compilación Docker si no está instalado:

```bash
sudo apt update && sudo apt install -y docker-buildx
```

### 4.2. Solicitudes (primero)

En EC2 Solicitudes:

```bash
cd ~/MesaTech-CloudNative/deploy/aws
cp solicitudes.env.example solicitudes.env
chmod 600 solicitudes.env
nano solicitudes.env
```

Sustituir los dos valores `REEMPLAZAR` por la contraseña de RDS Solicitudes y la de RabbitMQ. No modificar el resto salvo necesidad. Para ejecutar el experimento de lag, cambiar temporalmente `LAG_DEMO_ENABLED=true`. La interfaz de control permanece interna y deshabilitada por defecto.

```bash
sudo docker compose -f compose.solicitudes.yaml up -d --build
sudo docker compose -f compose.solicitudes.yaml ps
sudo docker logs --tail 80 mesatech-solicitudes
curl -fsS http://172.31.31.77:8081/internal/solicitudes
```

### 4.3. Catálogo y BFF

En EC2 Catálogo:

```bash
cd ~/MesaTech-CloudNative/deploy/aws
cp catalogo.env.example catalogo.env
cp bff.env.example bff.env
chmod 600 catalogo.env bff.env
nano catalogo.env
```

Completar las dos contraseñas reales; la configuración BFF ya contiene los IDs públicos de las aplicaciones Entra de EP3, sin secretos.

```bash
sudo docker compose -f compose.catalogo.yaml up -d --build
sudo docker compose -f compose.catalogo.yaml ps
sudo docker logs --tail 80 mesatech-catalogo
sudo docker logs --tail 80 mesatech-bff
curl -fsS http://127.0.0.1:8082/internal/catalogo
curl -i http://127.0.0.1:8080/v1/catalogo
curl -fsS http://172.31.31.77:8081/internal/solicitudes
```

La segunda petición debe devolver 401 porque no lleva JWT. No publicar 8080/8082 en Internet. Solicitudes 8081 solo acepta el grupo de seguridad de Catálogo. RDS y puertos AMQP/Kafka solo desde los SG autorizados. La gestión de RabbitMQ debe restringirse a una IP o accederse por túnel SSH; el puerto 15672 es HTTP sin TLS. Para una conexión cifrada al RDS con validación del certificado/identidad, instalar el CA de AWS y utilizar `sslMode=VERIFY_IDENTITY` con truststore; la plantilla usa `REQUIRED` para el laboratorio.

### 4.4. Frontend, Nginx y HTTPS

En la EC2 Catálogo:

```bash
cd ~/MesaTech-CloudNative
sed -i 's/\r$//' deploy/aws/*.example deploy/aws/*.conf deploy/aws/*.yaml
set -a
. deploy/aws/frontend.env.example
set +a
sudo docker build -t mesatech-frontend:ep3 \
  --build-arg VITE_TENANT_ID="$VITE_TENANT_ID" \
  --build-arg VITE_FRONTEND_CLIENT_ID="$VITE_FRONTEND_CLIENT_ID" \
  --build-arg VITE_API_CLIENT_ID="$VITE_API_CLIENT_ID" \
  --build-arg VITE_REDIRECT_URI="$VITE_REDIRECT_URI" \
  --build-arg VITE_API_BASE_URL="$VITE_API_BASE_URL" frontend
sudo docker create --name mesatech-frontend-build mesatech-frontend:ep3
sudo mkdir -p /var/www/mesatech
sudo docker cp mesatech-frontend-build:/usr/share/nginx/html/. /var/www/mesatech/
sudo docker rm mesatech-frontend-build
sudo cp deploy/aws/nginx.conf /etc/nginx/sites-available/mesatech
sudo ln -sf /etc/nginx/sites-available/mesatech /etc/nginx/sites-enabled/mesatech
sudo rm -f /etc/nginx/sites-enabled/default
sudo nginx -t && sudo systemctl reload nginx
sudo apt install -y certbot python3-certbot-nginx
sudo certbot --nginx -d 184.193.105.51.nip.io
```

La emisión de TLS depende de DNS público y disponibilidad de Let's Encrypt. Si falla, utilizar un dominio propio apuntado a la EIP y actualizar Nginx, frontend, Entra y Gateway de forma consistente. No usar certificados autofirmados como integración HTTPS pública.

En Microsoft Entra ID, registro `MesaTech-Frontend-EP3`, Autenticación → SPA, agregar `https://184.193.105.51.nip.io` como redirect URI y conservar `http://localhost:3000`. Mantener permiso delegado `api://81245f34-1937-4324-9b5c-01e527febf14/access_as_user` con consentimiento. API con token v2, roles `ADMINISTRADOR`, `OPERADOR`, `CLIENTE`. No se necesita client secret para SPA o BFF resource server.

En API Gateway HTTP API `mesatech-ep3-api-http`, crear ruta `ANY /{proxy+}`, integrar con HTTP proxy `https://184.193.105.51.nip.io/{proxy}` (validar que el path y query lleguen al BFF), etapa `$default`, auto deployment. Configurar CORS con origen `https://184.193.105.51.nip.io`, métodos GET, POST, PUT, PATCH, DELETE, OPTIONS y headers Authorization, Content-Type. Las peticiones OPTIONS deben responder sin JWT mediante CORS de Gateway; el resto conserva la autorización del BFF. Probar:

```bash
curl -i https://82amnqvqv5.execute-api.us-east-1.amazonaws.com/v1/catalogo
curl -i -X OPTIONS https://82amnqvqv5.execute-api.us-east-1.amazonaws.com/v1/catalogo \
  -H 'Origin: https://184.193.105.51.nip.io' \
  -H 'Access-Control-Request-Method: GET' \
  -H 'Access-Control-Request-Headers: authorization'
```

Esperado: 401 en GET sin token; respuesta CORS con origen permitido en OPTIONS. Abrir la SPA HTTPS e iniciar sesión con cada rol. El proxy Nginx no publica `/internal/`; el origen HTTPS público también admite `/v1` y `/v2` protegidos por BFF. Restringir adicionalmente el origen al Gateway si el entorno lo permite.

## 5. Pruebas y evidencias

### 5.1. Unitarias y compilación

En cada servicio, usar JDK 17 y Maven Wrapper (`mvnw.cmd` en Windows). Para las reglas y contratos sin dependencias de infraestructura:

```bash
cd backend/solicitudes-service
./mvnw -Dtest=ReglasKafkaTest,ContratoKafkaTest test
cd ../catalogo-service
./mvnw -Dtest=ReglasKafkaTest,ContratoKafkaTest test
cd ../bff
./mvnw test
```

En `frontend`, copiar `.env.example` a `.env.local`, ejecutar `npm ci` y `npm run build`. Las pruebas de contexto originales de Catálogo/Solicitudes necesitan MySQL, RabbitMQ y Kafka disponibles; no se sustituyeron por resultados ficticios.

### 5.2. Continuidad y operación de dominio

1. Como administrador, crear categoría `Redes EP3` y prioridades `Alta` y `Media` desde React. Verificar en el RDS Catálogo `categorias`, `outbox_eventos` y en RDS Solicitudes `categorias_locales`; el exchange y queue se conservan.
2. Como cliente, crear una solicitud con cada prioridad. En la tabla `kafka_resultados` de Solicitudes deben existir ambas decisiones; comparar IDs de entidad contra `solicitudes`. Probar GET `/v1/solicitudes/mias` y `/v2/solicitudes/mias` con el token, sin compartirlo ni guardarlo en el informe.
3. Como operador, asignar una solicitud, iniciar atención, resolver y cerrar. El mismo ID/key aparece en la misma partición del tópico de estados con offsets crecientes. Deben aparecer `CONTINUA_SEGUIMIENTO` y `SALE_DE_ATENCION`.
4. Como administrador, modificar `Alta` a `ALTA` y luego a `Urgente` (hacerlo después de probar creación con Alta). Verificar `CORRECCION_FORMATO` y `REQUIERE_REVISION` en RDS Catálogo. Si se necesita más actividad, crear/priorizar nuevas entidades. El frontend de seguimiento permite actualizar y buscar por eventId.
5. Verificar 401 sin token y 403 con rol CLIENTE intentando crear categoría o leer seguimiento de administración.

En Kafka EC2, ejecutar:

```bash
cd ~/pruebas
bash topologia.sh
bash validacion.sh 2>&1 | tee validacion-publicacion.log
```

Los seis JSON están en `pruebas/json`. El script usa el mismo ID de entidad/key en cada par inválido/válido, cambia los UUID para permitir repetir la prueba y mantiene JSON bien formado. Los IDs 900001 y 910000–910999 se reservan para la demostración directa, que escribe exclusivamente historial Kafka (no entidades del negocio). Verificar en logs `RECHAZADO` y luego `GUARDADO` y que el ID rechazado no exista en `kafka_resultados`. Para producción Kafka de la rúbrica usar también las operaciones React del apartado anterior, no solo la consola.

### 5.3. Lag y concurrencia

Activar temporalmente `LAG_DEMO_ENABLED=true` en Solicitudes y recrear únicamente ese servicio (`sudo docker compose -f compose.solicitudes.yaml up -d`). Desde Catálogo ejecutar:

```bash
cd ~/MesaTech-CloudNative
sudo docker pull apache/kafka:4.1.1
python3 pruebas/lag.py
```

El script modifica únicamente el listener `creadas` en caliente; no detiene los otros dos. Precalienta una key por partición, comprueba lag cero, pausa la lectura, publica 90 eventos (30 por partición con el mismo reparto para cada corrida) e inyecta eventos en los otros dos tópicos durante la pausa. Reanuda, observa recuperación y repite con concurrencia 3. Aplica la misma demora controlada de 200 ms por registro en ambas corridas y restablece concurrencia 3/demora cero al finalizar. No enviar creaciones adicionales durante los lotes medidos. Las pruebas de estado y prioridad pueden seguir ejecutándose desde React. La asignación real y las filas de los otros tópicos deben verificarse en los logs/RDS. El script guarda `lag.csv`, `resumen.csv`, asignaciones, lotes e IDs de los otros tópicos en `evidencias/lag-*`. El intervalo de muestreo y los comandos CLI agregan latencia a la medición; la tasa es observada, no un benchmark de capacidad máxima.

Fórmula por partición: `lag = LOG-END-OFFSET - CURRENT-OFFSET`. Total grupo = suma de sus tres particiones. Tasa observada = eventos del lote / segundos de recuperación observados. Si una partición mantiene lag alto, verificar distribución de keys, estado del miembro, rebalances, errores de base de datos, reintentos y recursos. `MaxFollowerLag` de KRaft no es consumer lag.

Tras las pruebas volver a `LAG_DEMO_ENABLED=false` y recrear Solicitudes. No publicar la ruta interna de control por Gateway.

### 5.4. Trazabilidad RDS y logs

Desde cada EC2 correspondiente:

```bash
mysql -h mesatech-ep3-rds-catalogo.c3yhdm0vubdm.us-east-1.rds.amazonaws.com -u admin -p --ssl-mode=REQUIRED catalogo_db
```

Para Solicitudes sustituir host/base por el RDS correspondiente. Consultar las sentencias de `pruebas/consultas.sql`. Por eventId, buscar en ambas fuentes:

```sql
SELECT * FROM kafka_resultados WHERE event_id = 'UUID_DEL_EVENTO';
SELECT * FROM kafka_outbox WHERE event_id = 'UUID_DEL_EVENTO';
```

En un equipo con Bash y acceso SSH a las EC2:

```bash
bash pruebas/exportar-logs.sh /ruta/mesatech-ep3-key.pem evidencias/operacion
grep 'UUID_DEL_EVENTO' evidencias/operacion/operacion.log
```

Alternativamente, desde cada EC2, `sudo docker logs mesatech-catalogo 2>&1 | grep 'utc=.* nivel=.* servicio='` y `sudo docker logs mesatech-solicitudes 2>&1 | grep 'utc=.* nivel=.* servicio='`. Exportar las líneas a un único `operacion.log` ordenado por UTC. No incluir tokens, contraseñas o payloads personales. El artefacto real se genera al ejecutar el sistema; este ZIP no contiene logs simulados ni mediciones fabricadas.

## 6. Desarrollo local opcional

En `deploy/local`, copiar `.env.example` a `.env` y definir contraseñas de laboratorio. Ejecutar `docker compose up -d`. Si Kafka no puede escribir en el volumen, detenerlo y asignar propiedad UID/GID 1000 al volumen antes de reiniciarlo. Crear los mismos tres tópicos con `docker exec mesatech-kafka-local /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic NOMBRE --partitions 3 --replication-factor 1`.

Ejecutar los servicios Java en el host con `DB_URL=jdbc:mysql://localhost:3307/catalogo_db` (Catálogo) o `jdbc:mysql://localhost:3308/solicitudes_db` (Solicitudes), `DB_USERNAME=mesatech`, `DB_PASSWORD` correspondiente, `RABBITMQ_HOST=localhost`, `RABBITMQ_USERNAME=mesatech`, `RABBITMQ_PASSWORD` correspondiente, `RABBITMQ_VHOST=mesatech`, `KAFKA_BOOTSTRAP_SERVERS=localhost:9092` y `./mvnw spring-boot:run`. BFF usa los mismos valores de Entra de `deploy/aws/bff.env.example` con URLs localhost:8082/8081 y `SERVER_ADDRESS=127.0.0.1`. React: `npm ci`, copiar `.env.example` a `.env.local`, `npm run dev` (3000). No usar la antigua definición de MySQL única de `database/` para ambas bases.

## 7. Entrega y límites

La rúbrica exige un commit evaluado, evidencia real y defensa. Importar estos archivos al repositorio de equipo, revisar el diff, ejecutar las pruebas y realizar el commit final (no se incluye el historial `.git` original ni credenciales). Adjuntar el hash devuelto por `git rev-parse HEAD`, los seis JSON, `operacion.log`, capturas de API Gateway, Entra, RDS, RabbitMQ, tópicos, asignaciones y comparación de lag. Completar `docs/INFORME_PRUEBAS.md` con los resultados obtenidos, no con estimaciones.

La infraestructura usa un único nodo Kafka, un único RabbitMQ y RDS Single-AZ, apropiados al presupuesto académico, sin redundancia real. Los microservicios internos confían en el aislamiento de red y no deben exponerse a Internet. La configuración por defecto usa `DDL_AUTO=update`; para producción se requieren migraciones versionadas, credenciales de mínimo privilegio, TLS de mensajería, monitorización, copias de seguridad y una política de retención/reprocesamiento. Verificación local del paquete: consultar `docs/VERIFICACION.md`.
