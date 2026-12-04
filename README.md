# MesaTech Cloud — DSY1107 Desarrollo Cloud Native I (EP1 + EP2 + EP3)

Mesa de soporte en la nube: React + MSAL → AWS API Gateway (JWT) → BFF Spring Security → microservicios
Catálogo y Solicitudes en EC2 distintas, cada uno con su propio Amazon RDS, integrados con **RabbitMQ**
(categorías, EP2) y **Apache Kafka** (seguimiento operativo, EP3).

## Estructura

| Carpeta | Contenido |
|---|---|
| `frontend/` | React 18 + Vite + `@azure/msal-browser` / `@azure/msal-react`: login/logout, claims, Bearer token hacia API Gateway, catálogo, solicitudes, v1/v2, operación |
| `bff/` | Spring Boot + OAuth2 Resource Server: firma, issuer, audience, exp, scope y roles; enruta `/v1/**` y `/v2/**`. **No** accede a RDS ni brokers |
| `ms-catalogo/` | JPA → RDS Catálogo · publicador RabbitMQ con confirms/returns · productor Kafka T3 · `PATCH /v1/catalogo/prioridades/{id}/nombre` |
| `ms-solicitudes/` | JPA → RDS Solicitudes · consumidor RabbitMQ · productor Kafka T1/T2 · 3 listeners Kafka con DTO validado, reglas, idempotencia, concurrencia configurable |
| `infra/rabbitmq/` | `compose.yaml`, `.env.example`, `setup-rabbitmq.sh` (vhost, usuarios, permisos, exchange, cola, binding) |
| `infra/kafka/` | `compose.yaml` (KRaft + creación de 4 tópicos × 3 particiones), scripts de tópicos, grupos, lag, lote y samples |
| `infra/sql/` | `rds-catalogo.sql`, `rds-solicitudes.sql`, `consultas-evidencia.sql` |
| `infra/systemd/`, `infra/scripts/`, `infra/nginx/` | Unidades systemd, instaladores/despliegue (incl. `desplegar-frontend.sh`) y nginx para EC2-1 |
| `samples-kafka/` | 6 JSON: válido + inválido por tópico |
| `evidencias/` | `GUIA_AWS_6_EC2.md` (paso a paso AWS), `RESPALDO_CONFIGURACIONES_Y_EVIDENCIAS.md` (arquitectura, inventario, SG, guía de pantallazos, plantillas P1–P8 y EP3, lag) y `operacion.jsonl` (formato) |

## Versiones

| Componente | Versión |
|---|---|
| Java | 21 (OpenJDK / Corretto) |
| Spring Boot | 3.4.5 (Spring Kafka 3.3, Spring AMQP 3.2, Spring Security 6.4) |
| Maven | 3.9+ |
| Node.js | 20 LTS o 22 LTS · Vite 6 · React 18 · msal-browser 4 · msal-react 3 |
| RabbitMQ | `rabbitmq:3.13.7-management` |
| Kafka | `apache/kafka:3.9.1` (KRaft, 1 broker) |
| MySQL (RDS) | 8.0 |
| SO EC2 | Ubuntu Server 24.04 LTS |

## Tópicos Kafka (3 particiones cada uno)

| Tópico | Productor (operación real) | Key | Grupo consumidor | Regla → tabla |
|---|---|---|---|---|
| `mesatech.solicitud.creada` | ms-solicitudes `POST /v1/solicitudes` | `solicitudId` | `mesatech-solicitudes-atencion` | ALTA ⇒ `PREFERENTE`, otra ⇒ `NORMAL` → `atencion_solicitud` |
| `mesatech.solicitud.estado-cambiado` | ms-solicitudes `PATCH /v1/solicitudes/{id}/estado` | `solicitudId` | `mesatech-solicitudes-seguimiento` | RESUELTA/CERRADA ⇒ `SALIDA_ATENCION`, otro ⇒ `CONTINUA_SEGUIMIENTO` → `seguimiento_solicitud` |
| `mesatech.prioridad.nombre-cambiado` | ms-catalogo `PATCH /v1/catalogo/prioridades/{id}/nombre` | `prioridadId` | `mesatech-solicitudes-revision-prioridad` | solo mayúsculas/espacios ⇒ `CORRECCION_FORMATO`, otro ⇒ `REQUIERE_REVISION` → `revision_prioridad` |
| `mesatech.eventos.rechazados` | listeners (DTO inválido o reintentos agotados) | key original | — | sin escritura de negocio |

## Endpoints (vía API Gateway → BFF)

| Método y ruta | Rol | Servicio |
|---|---|---|
| `GET /v1/me` | cualquiera con scope | BFF (claims validados) |
| `GET /v1/catalogo/categorias` · `GET /v2/catalogo/categorias` · `GET /v1/catalogo/prioridades` | CLIENTE, OPERADOR, ADMINISTRADOR | ms-catalogo |
| `POST/PUT/DELETE /v1/catalogo/categorias[/{id}]` · `PATCH /v1/catalogo/prioridades/{id}/nombre` | ADMINISTRADOR | ms-catalogo |
| `POST /v1/solicitudes` · `GET /v1/solicitudes/mias` · `GET /v2/solicitudes/mias` · `GET /v1/solicitudes/categorias` | CLIENTE, OPERADOR, ADMINISTRADOR | ms-solicitudes |
| `GET /v1/solicitudes` · `GET /v2/solicitudes` · `PATCH /v1/solicitudes/{id}/estado` | OPERADOR, ADMINISTRADOR | ms-solicitudes |
| `GET /v2/solicitudes/{id}/seguimiento` · `GET /v2/solicitudes/atencion-preferente` · `GET /v2/operacion/eventos/{eventId}` | OPERADOR, ADMINISTRADOR | ms-solicitudes |
| `GET /v2/solicitudes/revisiones-prioridad` | ADMINISTRADOR | ms-solicitudes |

Todas exigen además el scope `MesaTech.Access`. Sin token → 401; rol insuficiente → 403.

## Variables de entorno

Cada componente trae su `.env.example` (valores ficticios). Copia a `.env` (o `/opt/mesatech/<svc>/.env`), `chmod 600`, y
**nunca** lo subas (`.gitignore` ya lo excluye). Resumen en `infra/.env.example`.

- **frontend**: `VITE_ENTRA_CLIENT_ID`, `VITE_ENTRA_TENANT_ID`, `VITE_ENTRA_REDIRECT_URI`, `VITE_API_SCOPE`, `VITE_API_BASE_URL`
- **bff**: `ENTRA_ISSUER`, `ENTRA_AUDIENCE`, `ENTRA_REQUIRED_SCOPE`, `CATALOGO_URL`, `SOLICITUDES_URL`, `CORS_ALLOWED_ORIGINS`
- **ms-catalogo**: `CATALOGO_DB_*`, `RABBITMQ_HOST/VHOST/PUBLISHER_USER/PUBLISHER_PASSWORD`, `KAFKA_BOOTSTRAP_SERVERS`, `MESATECH_LOG_DIR`
- **ms-solicitudes**: `SOLICITUDES_DB_*`, `RABBITMQ_CONSUMER_USER/PASSWORD`, `KAFKA_BOOTSTRAP_SERVERS`, `KAFKA_CONCURRENCY` (1–3), `KAFKA_CONCURRENCY_SEGUIMIENTO`, `KAFKA_DELAY_PROCESAMIENTO_MS` (solo prueba de lag), `MESATECH_LOG_DIR`

## Compilación

```bash
cd ms-catalogo    && mvn -DskipTests package   # target/ms-catalogo.jar
cd ms-solicitudes && mvn -DskipTests package   # target/ms-solicitudes.jar
cd bff            && mvn -DskipTests package   # target/bff.jar
cd frontend       && npm install && npm run build   # o npm run dev (http://localhost:5173)
```

## Orden de arranque (y de recuperación)

Topología: **6 EC2** (1 React/nginx · 2 BFF · 3 ms-catalogo · 4 ms-solicitudes · 5 RabbitMQ · 6 Kafka) + **2 RDS**.
Guía completa de AWS: **`evidencias/GUIA_AWS_6_EC2.md`**.

1. **RDS** Catálogo y Solicitudes disponibles (estado *Available*).
2. **EC2-5**: `cd infra/rabbitmq && docker compose up -d` · **EC2-6**: `cd infra/kafka && docker compose up -d` (espera `kafka-init` = exited 0).
3. **EC2-4**: `sudo systemctl start mesatech-solicitudes` (consumidor: drena lo pendiente en cola y tópicos).
4. **EC2-3**: `sudo systemctl start mesatech-catalogo`.
5. **EC2-2**: `sudo systemctl start mesatech-bff`.
6. **EC2-1**: nginx (`sudo systemctl start nginx`) + túnel `ssh -N -L 5173:localhost:80 ubuntu@<EC2-1>`. API Gateway no requiere arranque.

**Detención**: en orden inverso (EC2-1 → EC2-2 → EC2-3 → EC2-4 → `docker compose stop` en EC2-6 y EC2-5). **Nunca**
`docker compose down -v` (borra los volúmenes con mensajes y offsets).
**Recuperación**: si cae un broker, los productores responden 503 controlado (el dato queda en RDS); al volver el broker,
los consumidores retoman desde su último offset/cola. AWS Academy apaga las EC2 al terminar la sesión: las IP **públicas**
cambian (usa Elastic IP en el BFF o actualiza la integración de API Gateway); las privadas se mantienen.

## Pruebas rápidas

```bash
# Sin token (debe ser 401)
curl -i https://<api-id>.execute-api.us-east-1.amazonaws.com/v1/solicitudes/mias
# Validación DTO (EC2 C): inválido y luego válido con la misma key
cd infra/kafka && ./publicar-sample.sh mesatech.solicitud.estado-cambiado 501 ../../samples-kafka/topico2-estado-cambiado-INVALIDO.json
./publicar-sample.sh mesatech.solicitud.estado-cambiado 501 ../../samples-kafka/topico2-estado-cambiado-VALIDO.json
# Lag
./publicar-lote.sh 20 30 && ./medir-lag.sh mesatech-solicitudes-seguimiento conc3 5 60
```

Guía completa de configuración, pantallazos, plantillas de informe y procedimiento de lag:
**`evidencias/RESPALDO_CONFIGURACIONES_Y_EVIDENCIAS.md`**.

## Seguridad

- Sin secretos en el repositorio: solo `.env.example` con valores ficticios. La SPA no usa client secret.
- RDS sin acceso público; 3306 solo desde el SG de la EC2 propietaria. AMQP/Kafka solo desde SG de EC2 A/B. 15672 solo IP admin /32.
- Usuarios RabbitMQ de aplicación sin tag `administrator` y con permisos mínimos (publicador: write al exchange; consumidor: read de la cola).
- Logs sin tokens, contraseñas ni datos personales.
