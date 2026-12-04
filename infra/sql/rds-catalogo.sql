-- =====================================================================
-- RDS CATÁLOGO (instancia exclusiva: mesatech-rds-catalogo) — MySQL 8.0
-- Propietario: ms-catalogo (EC2 A). Ningún otro servicio se conecta aquí.
-- Ejecutar desde EC2 A:  mysql -h <endpoint-rds-catalogo> -u admin -p < rds-catalogo.sql
-- Reemplaza 'CAMBIAR_CLAVE_APP' por una clave real SOLO en tu terminal (no la guardes en el repo).
-- =====================================================================
CREATE DATABASE IF NOT EXISTS mesatech_catalogo CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'app_catalogo'@'%' IDENTIFIED BY 'CAMBIAR_CLAVE_APP';
GRANT SELECT, INSERT, UPDATE, DELETE ON mesatech_catalogo.* TO 'app_catalogo'@'%';
FLUSH PRIVILEGES;

USE mesatech_catalogo;

CREATE TABLE IF NOT EXISTS categoria (
  id                  BIGINT       NOT NULL AUTO_INCREMENT,
  nombre              VARCHAR(80)  NOT NULL,
  descripcion         VARCHAR(255) NULL,
  activa              BIT(1)       NOT NULL DEFAULT b'1',
  fecha_creacion      DATETIME(6)  NOT NULL,
  fecha_actualizacion DATETIME(6)  NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_categoria_nombre (nombre)
) ENGINE=InnoDB;

-- codigo: estable (lo usa la regla de atención preferente). nombre: texto visible renombrable (tópico 3).
-- Collation binaria en "nombre" para que 'Alta' y 'ALTA' se guarden y comparen como textos distintos.
CREATE TABLE IF NOT EXISTS prioridad (
  id                  BIGINT       NOT NULL,
  codigo              VARCHAR(10)  NOT NULL,
  nombre              VARCHAR(50)  CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  nivel               INT          NOT NULL,
  fecha_actualizacion DATETIME(6)  NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_prioridad_codigo (codigo)
) ENGINE=InnoDB;

INSERT IGNORE INTO prioridad (id, codigo, nombre, nivel, fecha_actualizacion) VALUES
  (1, 'ALTA',  'Alta',  1, UTC_TIMESTAMP(6)),
  (2, 'MEDIA', 'Media', 2, UTC_TIMESTAMP(6)),
  (3, 'BAJA',  'Baja',  3, UTC_TIMESTAMP(6));

INSERT IGNORE INTO categoria (id, nombre, descripcion, activa, fecha_creacion, fecha_actualizacion) VALUES
  (1, 'Hardware', 'Equipos, periféricos e impresoras', b'1', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6));
-- Nota: la categoría semilla 1 NO pasa por RabbitMQ; por eso también se siembra en RDS Solicitudes.
-- Las categorías de las pruebas P2-P5 deben crearse desde React para que viajen por RabbitMQ.
