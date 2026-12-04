-- Consultas para evidencias y demostración en vivo. Reemplaza los valores entre <>.

-- ===================== RDS CATÁLOGO (desde EC2 A) =====================
-- USE mesatech_catalogo;
SELECT @@hostname AS instancia_rds, DATABASE() AS base;
SELECT id, nombre, activa, fecha_creacion FROM categoria ORDER BY id DESC LIMIT 10;
SELECT id, codigo, CONCAT('"', nombre, '"') AS nombre_exacto, nivel, fecha_actualizacion FROM prioridad;

-- ===================== RDS SOLICITUDES (desde EC2 B) =====================
-- USE mesatech_solicitudes;
SELECT @@hostname AS instancia_rds, DATABASE() AS base;

-- EP2: copia local de categorías (llegó por RabbitMQ)
SELECT categoria_id, nombre, event_id, fecha_evento, fecha_recepcion FROM categoria_local ORDER BY fecha_recepcion DESC;

-- Seguir UNA solicitud de punta a punta (operación -> Kafka -> service -> RDS)
SELECT id, titulo, prioridad_codigo, estado, fecha_creacion FROM solicitud WHERE id = <ID>;
SELECT * FROM atencion_solicitud    WHERE solicitud_id = <ID>;
SELECT * FROM seguimiento_solicitud WHERE solicitud_id = <ID> ORDER BY offset_kafka;   -- misma partición, offsets crecientes

-- Buscar un evento por eventId (si no aparece: fue RECHAZADO -> revisar log, o está pendiente por lag)
SELECT * FROM evento_procesado WHERE event_id = '<EVENT_ID>';

-- Tópico 1: los dos resultados de la regla
SELECT tipo_atencion, COUNT(*) FROM atencion_solicitud GROUP BY tipo_atencion;
-- Tópico 2: los dos resultados de la regla
SELECT resultado, estado_anterior, estado_nuevo, COUNT(*) FROM seguimiento_solicitud GROUP BY 1,2,3;
-- Tópico 3: los dos resultados de la regla
SELECT id, prioridad_id, CONCAT('"',nombre_anterior,'"') ant, CONCAT('"',nombre_nuevo,'"') nue, resultado, particion, offset_kafka
FROM revision_prioridad ORDER BY id DESC;

-- Distribución por partición (actividad en las 3 particiones de cada tópico)
SELECT topico, particion, COUNT(*) eventos, MIN(offset_kafka) min_off, MAX(offset_kafka) max_off
FROM evento_procesado GROUP BY topico, particion ORDER BY topico, particion;

-- Afinidad de key: cada key cae siempre en la misma partición (debe dar 1 partición por clave)
SELECT topico, clave, COUNT(DISTINCT particion) particiones, COUNT(*) eventos
FROM evento_procesado GROUP BY topico, clave HAVING COUNT(*) > 1 ORDER BY eventos DESC LIMIT 20;

-- Lote de lag (solicitudes 9001..9030): eventos escritos y ventana de procesamiento
SELECT COUNT(*) escritos, MIN(fecha_registro) primero, MAX(fecha_registro) ultimo,
       TIMESTAMPDIFF(SECOND, MIN(fecha_registro), MAX(fecha_registro)) segundos
FROM seguimiento_solicitud WHERE solicitud_id BETWEEN 9001 AND 9030 AND fecha_registro >= '<INICIO_UTC>';

-- Limpiar SOLO los datos del lote de lag antes de repetir la medición (opcional)
-- DELETE e FROM evento_procesado e JOIN seguimiento_solicitud s ON s.event_id = e.event_id WHERE s.solicitud_id BETWEEN 9001 AND 9030;
-- DELETE FROM seguimiento_solicitud WHERE solicitud_id BETWEEN 9001 AND 9030;
