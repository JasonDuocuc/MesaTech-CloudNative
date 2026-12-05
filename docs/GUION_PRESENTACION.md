# Guion de Presentacion Grabada EP3 - MesaTech Cloud

Integrantes: Jason Mancilla, Alvaro Marin y Felipe Pino
Asignatura: DSY1107 - Desarrollo Cloud Native I
Duracion estimada: 13 a 15 minutos

---

## Orden exacto de pestanas y expositores

1. Pestana 1 - Consola AWS EC2 - Expone: Jason Mancilla
2. Pestana 2 - Consola AWS RDS - Expone: Jason Mancilla
3. Pestana 3 - Consola AWS API Gateway - Expone: Jason Mancilla
4. Pestana 4 - Aplicacion MesaTech Cloud HTTPS - Expone: Jason Mancilla
5. Pestana 5 - Panel Contratos JSON, Reglas y RDS - Expone: Alvaro Marin
6. Pestana 6 - Panel Topologia, Particiones y Consumer Lag - Expone: Felipe Pino
7. Pestana 7 - Visor Operativo operacion.log y Trazabilidad - Expone: Felipe Pino

---

## Pestana 1 - Consola AWS EC2
**Expone:** Jason Mancilla
**Que mostrar en pantalla:** Las cuatro instancias EC2 encendidas en `us-east-1`: `mesatech-ep3-catalogo`, `mesatech-ep3-solicitudes`, `mesatech-ep3-rabbitmq` y `mesatech-ep3-kafka`.

**Guion:**
Buenos dias profesor y companeros. Somos el equipo integrado por Jason Mancilla, Alvaro Marin y Felipe Pino, y en esta presentacion vamos a mostrar la entrega de la Evaluacion Parcial 3 de MesaTech Cloud.
Nuestro objetivo en esta etapa fue extender el sistema de la evaluacion anterior con Apache Kafka, para que la mesa de soporte pueda distinguir de inmediato que solicitudes requieren atencion preferente, seguir sus cambios de estado y revisar modificaciones importantes en las prioridades, todo mientras la aplicacion sigue funcionando con continuidad.
Parto mostrando la Pestana 1 con nuestra infraestructura en AWS en la region `us-east-1`. Aqui se observan cuatro maquinas virtuales independientes. En la primera instancia, `mesatech-ep3-catalogo`, corre el frontend React detras de Nginx con certificado HTTPS, junto con el BFF y el microservicio de Catalogo. En una segunda instancia separada, `mesatech-ep3-solicitudes`, corre el microservicio de Solicitudes de forma privada. En las otras dos instancias viven nuestros dos brokers de mensajeria por separado: RabbitMQ 4.1.8 y Apache Kafka 4.1.1 en modo KRaft.

---

## Pestana 2 - Consola AWS RDS
**Expone:** Jason Mancilla
**Que mostrar en pantalla:** Las dos bases de datos MySQL 8.4.11 en RDS: `mesatech-ep3-rds-catalogo` y `mesatech-ep3-rds-solicitudes`.

**Guion:**
En la Pestana 2 mostramos la separacion de datos exigida por la arquitectura. Cada microservicio escribe exclusivamente en su propia base de datos MySQL 8.4.11 en AWS RDS con conexion cifrada TLS.
`mesatech-ep3-rds-catalogo` pertenece unicamente al servicio de Catalogo, que administra categorias, prioridades, su outbox para RabbitMQ y el historial de decisiones Kafka de prioridades. Por otro lado, `mesatech-ep3-rds-solicitudes` pertenece al servicio de Solicitudes, donde se guardan las solicitudes, atenciones, las categorias replicadas por RabbitMQ y el historial de decisiones Kafka de creacion y cambios de estado.

---

## Pestana 3 - Consola AWS API Gateway
**Expone:** Jason Mancilla
**Que mostrar en pantalla:** La HTTP API `mesatech-ep3-api-http`, ruta `ANY /{proxy+}`, integracion hacia `https://184.193.105.51.nip.io/{proxy}` y configuracion CORS.

**Guion:**
En la Pestana 3 vemos nuestro API Gateway HTTP API llamado `mesatech-ep3-api-http`. Toda peticion que nace desde la interfaz React viaja primero a este punto de entrada en AWS, que reenvia el trafico por la ruta `ANY /{proxy+}` hacia nuestro BFF protegido detras de Nginx en HTTPS, aplicando politicas CORS estrictas para el origen de la aplicacion.
En nuestras pruebas verificamos que cualquier consulta sin token de autenticacion es rechazada con codigo HTTP 401 por el BFF, mientras que las peticiones preflight OPTIONS responden con codigo 204. Ademas se mantienen operativas las rutas de la version `v1` y la version `v2` de mis solicitudes.

---

## Pestana 4 - Aplicacion MesaTech Cloud HTTPS
**Expone:** Jason Mancilla
**Que mostrar en pantalla:** La aplicacion web real `https://184.193.105.51.nip.io/` iniciada con Microsoft Entra ID y los paneles de seguimiento Kafka.

**Guion:**
Pasando a la Pestana 4, aqui esta la aplicacion real MesaTech Cloud funcionando bajo HTTPS publico y conectada a Microsoft Entra ID con los roles Administrador, Operador y Cliente.
Para dar continuidad al flujo de la EP2, el Administrador crea categorias como `Redes EP3` en Catalogo. Eso guarda un evento en la tabla `outbox_eventos`, lo envia por RabbitMQ a traves del exchange `mesatech.catalogo.exchange` y la cola `mesatech.solicitudes.categorias`, y Solicitudes lo replica en su propia base de datos.
Luego, cuando el Cliente registra una solicitud usando esa categoria y una prioridad, la aplicacion envia la peticion por API Gateway y el BFF hacia Solicitudes. En la misma transaccion donde se guarda la solicitud, el servicio registra el hecho en la tabla `kafka_outbox` y lo publica en Kafka sin afectar el flujo de RabbitMQ.
Si entramos como Operador o Administrador, al final de la pagina podemos ver el panel de Seguimiento Kafka donde se consultan los resultados guardados en RDS y se puede filtrar directamente por el identificador unico `eventId`. Con esto le doy el paso a mi companero Alvaro Marin para revisar los contratos, la validacion y las reglas de negocio.

---

## Pestana 5 - Panel Contratos JSON, Reglas y RDS
**Expone:** Alvaro Marin
**Que mostrar en pantalla:** El panel local de contratos JSON, tabla de validaciones Jakarta, prueba de rechazo y filas reales persistidas en ambos RDS.

**Guion:**
Gracias Jason. En esta Pestana 5 revisaremos como aseguramos la calidad de los datos que entran por Kafka y como aplicamos las reglas de negocio en Spring Boot.
Primero, en la parte superior tenemos los tres topicos activos de forma simultanea y los seis archivos JSON creados por el equipo, un caso valido y un caso invalido bien formado para cada topico. Los contratos corresponden a `SolicitudCreada` en `mesatech.solicitudes.creadas`, `SolicitudEstado` en `mesatech.solicitudes.estados` y `PrioridadModificada` en `mesatech.catalogo.prioridades`.
Cada DTO incluye de forma obligatoria el `eventId` en formato UUID, el `tipoEvento` exacto, la fecha en UTC, el identificador positivo de la entidad y los datos para decidir. Como regla de diseno, elegimos como `key` de Kafka el identificador de cada entidad, es decir `solicitudId` o `prioridadId`, para que todos los eventos de un mismo caso vayan siempre en orden.
Cuando llega un mensaje al listener de Kafka, antes de llamar al service de negocio se ejecuta la validacion Jakarta y se verifica que la `key` coincida con el ID de la entidad y que la transicion de estado sea valida. Aqui en pantalla vemos la evidencia real de nuestra prueba: al enviar un JSON invalido con prioridad vacia o estado invalido usando la key `900001`, el listener lo rechaza indicando exactamente el campo y el motivo, por ejemplo `prioridadNombre:NotBlank`, `estadoNuevo:Pattern` o `nombreNuevo:NotBlank`. Ese mensaje invalido no genera ninguna fila en RDS y tampoco detiene la particion, porque inmediatamente despues enviamos el evento valido con la misma key `900001` y este si se procesa y guarda normalmente.
En la seccion de abajo vemos las seis decisiones reales aplicadas en los services de Spring Boot y guardadas en `kafka_resultados` del RDS propietario de cada servicio:
Uno, al crear una solicitud: si la prioridad es Alta se clasifica como `ATENCION_PREFERENTE`, y las demas validas como `ATENCION_NORMAL` en `solicitudes_db`.
Dos, al cambiar el estado de una solicitud: si pasa a `RESUELTA` o `CERRADA` se registra `SALE_DE_ATENCION`, y en los demas cambios validos `CONTINUA_SEGUIMIENTO`, conservando siempre el estado anterior y el nuevo.
Tres, al renombrar una prioridad en Catalogo: si el cambio es solo de mayusculas o espacios, como pasar de `Alta` a `ALTA`, queda registrado como `CORRECCION_FORMATO`; si cambia el texto real, como pasar a `Urgente`, queda marcado como `REQUIERE_REVISION` en `catalogo_db`.
Finalmente, en la tabla de trazabilidad por entidad se comprueba que la solicitud numero 1 paso por cuatro cambios sucesivos de estado usando siempre la misma key `1`, cayendo siempre en la misma particion 0 y avanzando con offsets crecientes 0, 2, 3 y 4. Ahora dejo a Felipe Pino para explicar la topologia, el experimento de consumer lag y los logs de produccion.

---

## Pestana 6 - Panel Topologia, Particiones y Consumer Lag
**Expone:** Felipe Pino
**Que mostrar en pantalla:** El panel con la topologia verificada de los 3 grupos, la distribucion en P0, P1 y P2, la tabla de `lag.csv` y el grafico comparativo entre concurrencia 1 y 3.

**Guion:**
Gracias Alvaro. Aqui en la Pestana 6 presentamos el comportamiento de las particiones, la lectura en paralelo y la prueba del incidente de acumulacion de trabajo, conocido como consumer lag.
En primer lugar, comprobamos con `kafka-topics` y `kafka-consumer-groups` que los tres topicos tienen exactamente tres particiones cada uno y que cada grupo de consumidores trabaja por defecto con concurrencia 3. Como se ve en la asignacion real de miembros, hay un hilo consumidor distinto asignado a la particion 0, otro a la particion 1 y otro a la particion 2. En la tabla de distribucion por particion tambien comprobamos actividad real en P0, P1 y P2 en los tres topicos usando distintas entidades de negocio.
Para simular el incidente operativo donde entran muchas solicitudes y el seguimiento tarda en aparecer, pausamos temporalmente el consumidor del topico `mesatech.solicitudes.creadas` e inyectamos un lote de 90 eventos repartidos de forma pareja: 30 en P0, 30 en P1 y 30 en P2, con una demora controlada de 200 milisegundos por evento. Mientras ese topico acumulaba lag, enviamos eventos a los otros dos topicos y verificamos en los logs y en RDS que siguieron operando sin bloquearse.
Medimos cada momento registrando la hora UTC, el `CURRENT-OFFSET`, el `LOG-END-OFFSET` y el lag calculado como `LOG-END-OFFSET` menos `CURRENT-OFFSET`, sumando las tres particiones para obtener el total del grupo, que llego a un pico de 90.
Al comparar lotes equivalentes entre concurrencia 1 y concurrencia 3, vemos una mejora clara: con concurrencia 1, un solo consumidor debio atender las tres particiones de manera secuencial, tardando 21.534 segundos a una tasa de 4.18 eventos por segundo. Con concurrencia 3, los tres consumidores leyeron en paralelo reduciendo el tiempo de recuperacion a 7.644 segundos y subiendo la tasa a 11.775 eventos por segundo, es decir, casi tres veces mas rapido hasta volver a lag 0, todo contrastado contra las filas guardadas en RDS.
Si en produccion el lag de una sola particion quedara alto sin bajar, un operador revisaria cuatro cosas: primero, si existe una key repetida que concentre todo el trafico en esa particion; segundo, el estado del miembro asignado por si esta caido o en rebalanceo constante; tercero, si hay lentitud o bloqueos en la base de datos RDS; y cuarto, revisar los registros de error y reintentos acotados en el log.

---

## Pestana 7 - Visor Operativo operacion.log y Trazabilidad
**Expone:** Felipe Pino
**Que mostrar en pantalla:** El visor interactivo de `operacion.log` sanitizado con busqueda por `eventId` y contraste en RDS.

**Guion:**
Para cerrar, en la Pestana 7 mostramos nuestro artefacto operativo `operacion.log`, exportado directamente desde una ejecucion real de `catalogo-service` y `solicitudes-service` en AWS.
Cada linea esta ordenada en tiempo UTC e identifica nivel, servicio, grupo consumidor, topico, particion, offset, key, `eventId` y resultado. Ademas el archivo esta completamente sanitizado: omite tokens, contrasenas y correos personales de los usuarios.
Como se ve en pantalla, al filtrar por un `eventId` de exito real como `f9182e1a-6d50-4ada-a4c6-885b98b33435`, un operador reconstruye todo el ciclo de vida: primero el productor confirma el envio con `ENVIO_CONFIRMADO` en la particion 0 y offset 124, y milisegundos despues el consumidor confirma `GUARDADO` con detalle `ATENCION_PREFERENTE`, lo que coincide exactamente con la fila persistida en `solicitudes_db`.
Por otro lado, si filtramos por la key `900001` o por el evento invalido `8d6d7bb1-a5e2-4403-b51c-fdb9bcc19775`, el log muestra nivel `WARN`, resultado `RECHAZADO` y el motivo exacto `prioridadNombre:NotBlank`. Con eso confirmamos que no hubo escritura de negocio para el dato erroneo y que el siguiente evento valido con la misma key en el offset 129 si quedo guardado.
Adicionalmente, para fallos transitorios como una caida momentanea de base de datos, nuestro listener aplica una estrategia de reintento acotado de dos reintentos separados por un segundo, registrando `REINTENTOS_AGOTADOS` si no se recupera, mientras que los datos invalidos tienen como destino este log trazable sin bloquear la particion.
Con esto concluimos la demostracion de MesaTech Cloud EP3. Muchas gracias por su atencion.
