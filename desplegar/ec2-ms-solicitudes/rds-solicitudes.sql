-- =====================================================================
-- RDS SOLICITUDES (instancia exclusiva: mesatech-rds-solicitudes) — MySQL 8.0
-- Propietario: ms-solicitudes (EC2 B). Ningún otro servicio se conecta aquí.
-- Lo ejecuta instalar.sh. La clave de app_solicitudes debe ser IGUAL a SOLICITUDES_DB_PASSWORD del .env.
-- =====================================================================
CREATE DATABASE IF NOT EXISTS mesatech_solicitudes CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'app_solicitudes'@'%' IDENTIFIED BY 'Admin.123';
GRANT SELECT, INSERT, UPDATE, DELETE ON mesatech_solicitudes.* TO 'app_solicitudes'@'%';
FLUSH PRIVILEGES;

USE mesatech_solicitudes;

-- ---------- EP1/EP2 ----------
CREATE TABLE IF NOT EXISTS solicitud (
  id                  BIGINT        NOT NULL AUTO_INCREMENT,
  titulo              VARCHAR(120)  NOT NULL,
  descripcion         VARCHAR(2000) NOT NULL,
  categoria_id        BIGINT        NOT NULL,
  prioridad_codigo    VARCHAR(10)   NOT NULL,
  solicitante_id      VARCHAR(64)   NOT NULL,
  estado              VARCHAR(20)   NOT NULL,
  fecha_creacion      DATETIME(6)   NOT NULL,
  fecha_actualizacion DATETIME(6)   NOT NULL,
  version             BIGINT        NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_solicitud_solicitante (solicitante_id)
) ENGINE=InnoDB;

-- Copia local de categorías recibidas por RabbitMQ. PK = categoriaId ORIGINAL de RDS Catálogo.
CREATE TABLE IF NOT EXISTS categoria_local (
  categoria_id    BIGINT      NOT NULL,
  nombre          VARCHAR(80) NOT NULL,
  event_id        VARCHAR(36) NOT NULL,
  fecha_evento    DATETIME(6) NOT NULL,
  fecha_recepcion DATETIME(6) NOT NULL,
  PRIMARY KEY (categoria_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS prioridad_local (
  prioridad_id        BIGINT      NOT NULL,
  codigo              VARCHAR(10) NOT NULL,
  nombre              VARCHAR(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  fecha_actualizacion DATETIME(6) NOT NULL,
  PRIMARY KEY (prioridad_id),
  UNIQUE KEY uk_prioridad_local_codigo (codigo)
) ENGINE=InnoDB;

-- ---------- EP3: resultados de los consumidores Kafka ----------
-- Tópico 1: atención preferente (ALTA) vs normal
CREATE TABLE IF NOT EXISTS atencion_solicitud (
  id               BIGINT      NOT NULL AUTO_INCREMENT,
  solicitud_id     BIGINT      NOT NULL,
  event_id         VARCHAR(36) NOT NULL,
  prioridad_codigo VARCHAR(10) NOT NULL,
  tipo_atencion    VARCHAR(12) NOT NULL,          -- PREFERENTE | NORMAL
  fecha_evento     DATETIME(6) NOT NULL,
  fecha_registro   DATETIME(6) NOT NULL,
  particion        INT         NOT NULL,
  offset_kafka     BIGINT      NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_atencion_event (event_id),
  KEY idx_atencion_solicitud (solicitud_id)
) ENGINE=InnoDB;

-- Tópico 2: historial de seguimiento (estado anterior y nuevo)
CREATE TABLE IF NOT EXISTS seguimiento_solicitud (
  id              BIGINT      NOT NULL AUTO_INCREMENT,
  solicitud_id    BIGINT      NOT NULL,
  event_id        VARCHAR(36) NOT NULL,
  estado_anterior VARCHAR(20) NOT NULL,
  estado_nuevo    VARCHAR(20) NOT NULL,
  resultado       VARCHAR(25) NOT NULL,           -- SALIDA_ATENCION | CONTINUA_SEGUIMIENTO
  fecha_evento    DATETIME(6) NOT NULL,
  fecha_registro  DATETIME(6) NOT NULL,
  particion       INT         NOT NULL,
  offset_kafka    BIGINT      NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_seguimiento_event (event_id),
  KEY idx_seguimiento_solicitud (solicitud_id)
) ENGINE=InnoDB;

-- Tópico 3: revisión de cambios de nombre de prioridad
CREATE TABLE IF NOT EXISTS revision_prioridad (
  id              BIGINT      NOT NULL AUTO_INCREMENT,
  prioridad_id    BIGINT      NOT NULL,
  event_id        VARCHAR(36) NOT NULL,
  nombre_anterior VARCHAR(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  nombre_nuevo    VARCHAR(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  resultado       VARCHAR(25) NOT NULL,           -- REQUIERE_REVISION | CORRECCION_FORMATO
  fecha_evento    DATETIME(6) NOT NULL,
  fecha_registro  DATETIME(6) NOT NULL,
  particion       INT         NOT NULL,
  offset_kafka    BIGINT      NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_revision_event (event_id),
  KEY idx_revision_prioridad (prioridad_id)
) ENGINE=InnoDB;

-- Eventos procesados con éxito (idempotencia + búsqueda por eventId). Los rechazados NO se guardan.
CREATE TABLE IF NOT EXISTS evento_procesado (
  event_id      VARCHAR(36) NOT NULL,
  topico        VARCHAR(80) NOT NULL,
  particion     INT         NOT NULL,
  offset_kafka  BIGINT      NOT NULL,
  clave         VARCHAR(40) NOT NULL,
  resultado     VARCHAR(30) NOT NULL,
  fecha_proceso DATETIME(6) NOT NULL,
  PRIMARY KEY (event_id),
  KEY idx_evento_topico_particion (topico, particion, offset_kafka)
) ENGINE=InnoDB;

-- ---------- Datos semilla ----------
INSERT IGNORE INTO prioridad_local (prioridad_id, codigo, nombre, fecha_actualizacion) VALUES
  (1, 'ALTA', 'Alta', UTC_TIMESTAMP(6)), (2, 'MEDIA', 'Media', UTC_TIMESTAMP(6)), (3, 'BAJA', 'Baja', UTC_TIMESTAMP(6));

INSERT IGNORE INTO categoria_local (categoria_id, nombre, event_id, fecha_evento, fecha_recepcion) VALUES
  (1, 'Hardware', '00000000-0000-4000-8000-000000000001', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6));
