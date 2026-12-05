SELECT event_id, entidad_id, topico, grupo, particion, kafka_offset, clave, decision, valor_anterior, valor_nuevo, fecha_evento, fecha_procesado
FROM kafka_resultados ORDER BY fecha_procesado DESC LIMIT 100;

SELECT event_id, topico, clave, publicado, creado FROM kafka_outbox ORDER BY secuencia DESC LIMIT 100;

SELECT topico, particion, COUNT(*) AS resultados FROM kafka_resultados GROUP BY topico, particion ORDER BY topico, particion;

SET @evento = 'REEMPLAZAR_UUID';
SELECT * FROM kafka_resultados WHERE event_id = @evento;
