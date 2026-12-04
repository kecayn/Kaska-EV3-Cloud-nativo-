# MesaTech Cloud — Respaldo de configuraciones y evidencias (EP1 → EP2 → EP3)

> Documento de trabajo del equipo. Completa los campos `‹…›` con tus valores reales **sin** pegar claves,
> client secrets, tokens ni contraseñas. Cada pantallazo debe tener un número (E-xx) y una frase que diga
> qué requisito demuestra.

---

## 1. Arquitectura desplegada

```
                         ┌──────────────────────────────────────────────┐
                         │ Microsoft Entra ID (tenant cloudnativo)       │
                         │ mesatech-spa (SPA) · mesatech-api (scope      │
                         │ MesaTech.Access, roles CLIENTE/OPERADOR/ADMIN.)│
                         └───────▲─────────────────────┬────────────────┘
                     (1) login   │                     │ (2) tokens JWT v2
┌─────────────────────────────┐  │                     │
│ EC2-1 React + MSAL (nginx)  │──┘◄────────────────────┘
│ acceso por túnel SSH :5173  │
└──────────────┬──────────────┘
               │ (3) HTTPS  Authorization: Bearer <access_token>
               ▼
┌──────────────────────────────────────┐
│ AWS API Gateway HTTP API             │ JWT authorizer (iss/aud) + CORS
│ GET|POST|PUT|PATCH|DELETE /v1/{proxy+}│ GET /v2/{proxy+}
└──────────────┬───────────────────────┘
               ▼ (4) HTTP :8080 (Elastic IP)
┌──────────────────────────────────────┐
│ EC2-2 BFF (Spring Security RS)       │ valida firma/iss/aud/exp/scope + roles
└───────┬───────────────────┬──────────┘ (no accede a RDS ni brokers)
  :8081 │                   │ :8082
        ▼                   ▼
┌──────────────────┐   ┌───────────────────────────┐
│ EC2-3 ms-catalogo│   │ EC2-4 ms-solicitudes      │
│ PUBLICA RabbitMQ │   │ CONSUME RabbitMQ          │
│ PRODUCE Kafka T3 │   │ PRODUCE Kafka T1, T2      │
└──┬─────┬─────┬───┘   │ CONSUME Kafka T1, T2, T3  │
   │3306 │5672 │9092   └──┬──────▲──────▲──────────┘
   ▼     │     │          │3306  │5672  │9092
┌────────────┐ │          ▼      │      │
│RDS CATÁLOGO│ │   ┌───────────────┐    │
│dueño EC2-3 │ │   │RDS SOLICITUDES│    │
└────────────┘ │   │dueño EC2-4    │    │
               ▼   └───────────────┘    │
      ┌─────────────────────────┐       │
      │ EC2-5 RabbitMQ (Docker) │───────┘ (cola → consumidor EC2-4)
      │ catalogo.exchange →     │
      │ solicitudes.catalogo.q  │
      └─────────────────────────┘
               │ (EC2-3 y EC2-4 → 9092)
      ┌─────────────────────────────────────────────┐
      │ EC2-6 Kafka KRaft (Docker)                  │
      │ T1 mesatech.solicitud.creada         3 part.│
      │ T2 mesatech.solicitud.estado-cambiado 3 part│
      │ T3 mesatech.prioridad.nombre-cambiado 3 part│  = 9 particiones de negocio
      │ (aux) mesatech.eventos.rechazados    3 part.│
      └─────────────────────────────────────────────┘
```

**Quién publica / quién consume / dueño de datos**

| Flujo | Origen (operación real) | Broker / destino | Consumidor | Escribe en |
|---|---|---|---|---|
| Categoría creada | `POST /v1/catalogo/categorias` (ms-catalogo) | RabbitMQ `catalogo.exchange` → `solicitudes.catalogo.queue` | ms-solicitudes | RDS Solicitudes `categoria_local` |
| T1 Solicitud creada | `POST /v1/solicitudes` (ms-solicitudes) | Kafka `mesatech.solicitud.creada` | ms-solicitudes grupo `mesatech-solicitudes-atencion` | RDS Solicitudes `atencion_solicitud` |
| T2 Cambio de estado | `PATCH /v1/solicitudes/{id}/estado` (ms-solicitudes) | Kafka `mesatech.solicitud.estado-cambiado` | grupo `mesatech-solicitudes-seguimiento` | RDS Solicitudes `seguimiento_solicitud` |
| T3 Renombre prioridad | `PATCH /v1/catalogo/prioridades/{id}/nombre` (ms-catalogo) | Kafka `mesatech.prioridad.nombre-cambiado` | grupo `mesatech-solicitudes-revision-prioridad` | RDS Solicitudes `revision_prioridad` (+ `prioridad_local`) |
| Rechazos | listeners de ms-solicitudes | Kafka `mesatech.eventos.rechazados` (3 particiones) | (inspección operador) | — (no se escribe negocio) |

El BFF **no** accede a RDS ni a los brokers. Cada microservicio usa solo el endpoint y usuario de **su** RDS.

---

## 2. Inventario y security groups

Topología vigente: **6 EC2 + 2 RDS**. La tabla de inventario (sección 14) y los 8 security groups con sus puertos
(sección 2) están en **`GUIA_AWS_6_EC2.md`**.

Resumen de puertos:

| Destino | Puerto | Origen permitido |
|---|---|---|
| EC2-1 React | 22, 80 | TU_IP/32 (con túnel SSH basta 22) |
| EC2-2 BFF | 8080 | 0.0.0.0/0 (API Gateway) · 22 TU_IP/32 |
| EC2-3 ms-catalogo | 8081 | sg-mesatech-bff |
| EC2-4 ms-solicitudes | 8082 | sg-mesatech-bff |
| EC2-5 RabbitMQ | 5672 / 15672 | sg-mesatech-ms-catalogo + sg-mesatech-ms-solicitudes / TU_IP/32 |
| EC2-6 Kafka | 9092 | sg-mesatech-ms-catalogo + sg-mesatech-ms-solicitudes |
| RDS Catálogo | 3306 | sg-mesatech-ms-catalogo |
| RDS Solicitudes | 3306 | sg-mesatech-ms-solicitudes |

---

## 3. Guía de configuración y pantallazos

### 3.1 Microsoft Entra ID (portal.azure.com → Microsoft Entra ID)

1. **App registrations → New registration → `mesatech-api`** (Single tenant). Sin redirect URI.
   - *Expose an API* → **Application ID URI** `api://‹api-client-id›` → **Add a scope** `MesaTech.Access` (Admins and users).
   - *App roles* → crear `CLIENTE`, `OPERADOR`, `ADMINISTRADOR` (Allowed member types: Users/Groups; **Value** exactamente así).
   - *Manifest* → `"requestedAccessTokenVersion": 2` (en el editor nuevo: `api.requestedAccessTokenVersion`). Así el `iss` es `https://login.microsoftonline.com/‹tenant›/v2.0` y el `aud` es el client id.
   - 📸 **E-01** Overview (Client ID y Tenant ID visibles, sin secretos) · **E-02** Expose an API (scope) · **E-03** App roles · **E-04** Manifest (línea accessTokenVersion).
2. **New registration → `mesatech-spa`** (Single tenant) → *Authentication* → **Add a platform → Single-page application** → Redirect URI `http://localhost:5173` (y la URL pública si publicas el front). **No** crear client secret.
   - *API permissions* → Add → My APIs → `mesatech-api` → Delegated `MesaTech.Access` → **Grant admin consent**.
   - 📸 **E-05** Authentication (plataforma SPA + Redirect URI) · **E-06** API permissions con consentimiento concedido.
3. **Users** → crear `cliente1@…`, `operador1@…`, `admin1@…` (contraseña temporal; no la incluyas en evidencias).
4. **Enterprise applications → `mesatech-api` → Users and groups → Add assignment**: cliente1→CLIENTE, operador1→OPERADOR, admin1→ADMINISTRADOR.
   - 📸 **E-07** usuarios y roles asignados.
5. Con la app React: pestaña *Sesión y claims* → 📸 **E-08** claims del access token (`aud`, `iss`, `scp`, `roles`, `exp`) por cada rol.


### 3.3 Kafka UI (consola web) — evidencias tipo "interfaz" como en RabbitMQ EP2

Kafka UI (`provectuslabs/kafka-ui:v0.7.2`) corre en EC2-1, conectado a Kafka por IP privada, accesible solo por túnel SSH (`http://localhost:8085`).

| # | Pantalla en Kafka UI | Qué demuestra |
|---|---|---|
| K-01 | **Brokers** | broker 1 en línea (KRaft) |
| K-02 | **Topics** | los 3 tópicos de negocio con *Partitions = 3* (9 en total) + tópico de rechazos |
| K-03 | Topic → **Messages** (`mesatech.solicitud.estado-cambiado`), filtrar por *Key* = ID de una solicitud | mismos eventos en la **misma partición** con **offsets crecientes** |
| K-04 | Topic → **Overview** | distribución de mensajes por partición 0/1/2 |
| K-05 | **Consumers** → `mesatech-solicitudes-seguimiento` | asignación partición → miembro y **lag por partición** (CURRENT/END offset) |
| K-06 | Topic → **Produce Message** (key `501`, value = JSON INVÁLIDO de `samples-kafka`) y luego el VÁLIDO | el listener rechaza el inválido (log `RECHAZADO`) y procesa el válido |
| K-07 | `mesatech.eventos.rechazados` → **Messages** (ver *Headers*) | destino del rechazo con `mesatech-campo` y `mesatech-motivo` |
| K-08 | Consumers durante la prueba de lag (conc. 1 vs 3) | dónde se acumula el trabajo y cómo baja a 0 |

### 3.2 AWS (EC2, RDS, RabbitMQ, Kafka, servicios, API Gateway, React)

Sigue **`GUIA_AWS_6_EC2.md`** (secciones 2 a 12). Pantallazos mínimos:
- **E-09** lista de las 6 EC2 (ID, nombre, IP privada) · **E-10** inbound rules de los 8 SG.
- **E-11** `java -version` en EC2-2/3/4 · **E-12** `docker --version` y `docker compose version` en EC2-5 y EC2-6.
- **E-13** las 2 RDS (identificadores y endpoints distintos) · **E-14** Public access *No* y SG · **E-15** `SHOW TABLES` de cada RDS desde SU EC2 · **E-16** timeout al intentar conectar EC2-4 → RDS Catálogo.
- **E-17…E-21** RabbitMQ: `compose config/pull/up/ps/logs`, vhost, usuarios, permisos, exchange, cola, binding, conexiones desde EC2-3 y EC2-4.
- **E-22…E-25** Kafka: `compose ps`, `--describe` de los tópicos (3×3 = 9 particiones), `kafka-consumer-groups --describe --members --verbose`, log `partitions assigned`.
- **E-26…E-30** API Gateway: rutas v1/v2, integraciones, authorizer, CORS, 401 sin token.
- **E-31/E-32** `systemctl status` y `/actuator/health` de cada servicio; nginx en EC2-1.

---

## 4. Decisiones del equipo (por qué satisfacen cada necesidad)

| Necesidad | Decisión | Justificación |
|---|---|---|
| Operador distingue atención preferente | T1 lo produce **ms-solicitudes** al crear (dueño de la solicitud); regla: `prioridadCodigo == ALTA` ⇒ `PREFERENTE`, otro ⇒ `NORMAL`; se guarda en `atencion_solicitud`; vista `GET /v2/solicitudes/atencion-preferente` | Se usa el **código** estable de prioridad (no el nombre visible, que puede renombrarse). |
| Operador reconoce salida de atención | T2 al cambiar estado; `RESUELTA`/`CERRADA` ⇒ `SALIDA_ATENCION`, otro cambio válido ⇒ `CONTINUA_SEGUIMIENTO`; guarda `estado_anterior` y `estado_nuevo` | El DTO valida que la transición exista en el flujo EP1. Nota: `CANCELADA` se registra como `CONTINUA_SEGUIMIENTO` porque el enunciado solo nombra resuelta/cerrada como salida (decisión documentada). |
| Responsable de catálogo distingue revisión vs formato | T3 lo produce **ms-catalogo** (dueño de prioridades). Regla: normalizar (trim + colapsar espacios + minúsculas); iguales ⇒ `CORRECCION_FORMATO`, distintos ⇒ `REQUIERE_REVISION` | Columna `nombre` con collation binaria para que "Alta" y "ALTA" sean distintos en BD. |
| Keys | T1 y T2: `solicitudId` · T3: `prioridadId` | Misma entidad ⇒ misma partición ⇒ orden garantizado (creación antes que cambios; dos cambios sucesivos con offsets crecientes). Entidades distintas se reparten en las 3 particiones por hash (murmur2). El listener rechaza si la key no coincide con el ID del payload. |
| Grupos | Un grupo por tópico | El lag se mide por tópico sin mezclar; un tópico atrasado no oculta a otro. |
| Concurrencia | `KAFKA_CONCURRENCY=3` (= particiones) | 3 hilos ⇒ 1 partición por hilo. Más de 3 dejaría hilos ociosos. Se compara con 1 en §7. |
| Persistencia | Resultado + `evento_procesado` en **una** transacción; log `PROCESADO` **después** del commit; ack-mode `record` | Si RDS falla, no se confirma el offset: reintento acotado (3 × 2 s) y luego tópico de rechazos (`FALLO_TRANSITORIO_AGOTADO`). Re-entregas del mismo `eventId` ⇒ `DUPLICADO_OMITIDO`. |
| Datos inválidos | Validación `jakarta.validation` en el listener antes del service; log `RECHAZADO` con campo y motivo; copia en `mesatech.eventos.rechazados` | No hay escritura de negocio; el offset avanza; el siguiente evento con la misma key se procesa. |
| Publicación | Guardar y luego publicar (sin outbox) | Si el broker falla, HTTP 503 controlado indicando que el dato **quedó guardado**. Riesgo documentado: dato sin evento; reenviar la petición podría duplicar. No se afirma exactly-once. |

---

## 5. Informe de pruebas EP2 (P1–P8) — plantilla

| Prueba | Preparación / datos | Resultado esperado | Resultado obtenido | Evidencia |
|---|---|---|---|---|
| P1 Separación real | IDs EC2-3/EC2-4, identificadores RDS | 2 EC2 (catálogo, solicitudes) y 2 RDS distintos, cada proceso con su conexión | ‹…› | E-09, E-13, E-15, E-16 |
| P2 Flujo completo | admin1 crea categoría "‹nombre›" en React | Fila en RDS Catálogo, log `RABBIT_PUBLICACION_CONFIRMADA`, log `RABBIT_CONSUMO_GUARDADO`, fila en `categoria_local`; luego cliente1 crea solicitud con ella | ‹…› | ‹…› |
| P3 Consumidor detenido | `sudo systemctl stop mesatech-solicitudes`; crear categoría | En RDS Catálogo sí; cola con 1 **Ready**; no está en `categoria_local` | ‹…› | captura cola Ready=1 (sin "Get messages" que retire el mensaje) |
| P4 Consumo diferido | `sudo systemctl start mesatech-solicitudes` | Ready=0, Unacked=0 y fila nueva en `categoria_local` | ‹…› | ‹…› |
| P5 Reinicio broker | consumidor detenido, crear categoría, `docker compose down && docker compose up -d` (**sin** `-v`) | vhost, exchange, cola y mensaje siguen; al iniciar consumidor se guarda | ‹…› | ‹…› |
| P6 Reinicio aplicaciones | `systemctl restart` de ambos | Datos previos siguen consultables en ambos RDS | ‹…› | ‹…› |
| P7 Fallo publicación | `docker compose stop rabbitmq`; crear categoría | HTTP 503 `PUBLICACION_NO_CONFIRMADA`; la fila **sí** quedó en RDS Catálogo; log `RABBIT_PUBLICACION_FALLIDA`. Explicar inconsistencia | ‹…› | ‹…› |
| P8 Continuidad EP1 | login, sin token, cliente intenta `GET /v1/solicitudes`, resolver desde CREADA, v1 y v2 | 200 / 401 / 403 / 409 "No se puede resolver…" / ambas versiones responden | ‹…› | ‹…› |

---

## 6. Pruebas de aceptación EP3 — plantilla

### 6.1 Continuidad
| Paso | Entrada | Esperado | Obtenido | Evidencia |
|---|---|---|---|---|
| Categoría por ruta protegida | React (admin1) `POST /v1/catalogo/categorias` | 201 + `eventId`; llega a `categoria_local` | | |
| Solicitud con esa categoría | React (cliente1) `POST /v1/solicitudes` | 201 + `eventId` + partición/offset | | |
| v1 / v2 | `GET /v1/solicitudes/mias` y `/v2/solicitudes/mias` | lista simple / lista con `tipoAtencion` y `ultimoSeguimiento` | | |
| Sin token | botón "Llamar SIN token" o `curl` | 401 en API Gateway | | |

### 6.2 Tres flujos (dos resultados por regla, datos identificables)
| Tópico | Caso | Operación | key | partición/offset | Decisión service | Fila RDS | Línea de log (eventId) |
|---|---|---|---|---|---|---|---|
| T1 | ALTA | crear solicitud "P-ALTA-01" | | | ATENCION_PREFERENTE | `atencion_solicitud.id=` | |
| T1 | MEDIA | crear "P-MEDIA-01" | | | ATENCION_NORMAL | | |
| T2 | sale | EN_PROCESO→RESUELTA | | | SALIDA_ATENCION | `seguimiento_solicitud.id=` | |
| T2 | sigue | CREADA→ASIGNADA | | | CONTINUA_SEGUIMIENTO | | |
| T3 | formato | "Media" → "  MEDIA " | 2 | | CORRECCION_FORMATO | `revision_prioridad.id=` | |
| T3 | real | "Baja" → "Mínima" | 3 | | REQUIERE_REVISION | | |

### 6.3 Validación (inválido y luego válido con la misma key) — ver `samples-kafka/README.md`
| Tópico | Archivo inválido | Campo / motivo en log | ¿Escritura en RDS? | Archivo válido | Resultado |
|---|---|---|---|---|---|
| T1 | `topico1-…-INVALIDO.json` | `prioridadCodigo` / debe ser ALTA, MEDIA o BAJA | No (`evento_procesado` sin ese eventId) | `topico1-…-VALIDO.json` | PROCESADO ATENCION_PREFERENTE |
| T2 | `topico2-…-INVALIDO.json` | `estadoNuevo` / estado desconocido | No | `topico2-…-VALIDO.json` | SALIDA_ATENCION |
| T3 | `topico3-…-INVALIDO.json` | `nombreNuevo` / solo letras y espacios | No | `topico3-…-VALIDO.json` | REQUIERE_REVISION |

### 6.4 Lectura concurrente → ver §7.

---

## 7. Particiones, concurrencia y consumer lag

### 7.1 Afinidad de key y orden
1. Crea 3–4 solicitudes (IDs distintos) y cámbiales el estado 2 veces a una de ellas.
2. `grep '"key":"‹ID›"' /opt/mesatech/logs/operacion.jsonl` → misma `particion`, `offset` creciente.
3. SQL “Distribución por partición” y “Afinidad de key” de `infra/sql/consultas-evidencia.sql` → actividad en particiones 0, 1 y 2.

### 7.2 Incidente de lag (reproducible, tópico T2; T1 y T3 siguen funcionando)
Usa el mismo lote en ambas corridas: `./publicar-lote.sh 20 30` = 600 eventos, keys 9001–9030 en el mismo orden.

```bash
# EC2-4: configurar retardo artificial y concurrencia 1 SOLO para el grupo de seguimiento
sudo nano /opt/mesatech/ms-solicitudes/.env     # KAFKA_DELAY_PROCESAMIENTO_MS=50 ; KAFKA_CONCURRENCY_SEGUIMIENTO=1
sudo systemctl restart mesatech-solicitudes

# EC2-6, terminal 1: medición ANTES (base)
cd infra/kafka && ./medir-lag.sh mesatech-solicitudes-seguimiento conc1 5 3
# EC2-6, terminal 1: publicar lote y medir durante y después
./publicar-lote.sh 20 30 && ./medir-lag.sh mesatech-solicitudes-seguimiento conc1 5 60
# En paralelo, desde React crea una solicitud y renombra una prioridad: T1 y T3 se procesan al instante.

# Repetir con concurrencia 3
sudo nano /opt/mesatech/ms-solicitudes/.env     # KAFKA_CONCURRENCY_SEGUIMIENTO=3
sudo systemctl restart mesatech-solicitudes
./medir-lag.sh mesatech-solicitudes-seguimiento conc3 5 3
./publicar-lote.sh 20 30 && ./medir-lag.sh mesatech-solicitudes-seguimiento conc3 5 60
./grupos.sh        # asignación de particiones a miembros en cada configuración
```
Al terminar, vuelve `KAFKA_DELAY_PROCESAMIENTO_MS=0`. El CSV queda en `lag_‹grupo›_‹etiqueta›.csv`.

**Tabla de medición (por grupo y partición)** — `lag = LOG-END-OFFSET − CURRENT-OFFSET`

| Momento | Hora UTC | Conc. | P0 cur / end / lag | P1 cur / end / lag | P2 cur / end / lag | **Lag total** |
|---|---|---|---|---|---|---|
| Antes | | 1 | | | | |
| Con pendientes (pico) | | 1 | | | | |
| Recuperado (lag 0) | | 1 | | | | |
| Antes | | 3 | | | | |
| Con pendientes (pico) | | 3 | | | | |
| Recuperado | | 3 | | | | |

**Comparación**

| Concurrencia | Eventos | Asignación (miembro → particiones) | Tiempo de recuperación (pico→0) | Tasa (eventos/s = volumen / tiempo) |
|---|---|---|---|---|
| 1 | 600 | 1 miembro → P0,P1,P2 | | |
| 3 | 600 | 3 miembros → 1 partición c/u | | |

**Interpretación (guía)**: con 1 hilo las 3 particiones se leen secuencialmente; con 3 hilos cada partición tiene su
consumidor y, con el mismo retardo por evento, la tasa debería acercarse a ~3×. Si una partición concentra más keys
del lote, su lag baja más lento (ver columna P0/P1/P2). Contrasta con RDS (`SELECT COUNT(*) … solicitud_id BETWEEN 9001 AND 9030`)
y con el log (sin `RECHAZADO` en el lote).
**Si el lag de UNA partición sigue alto, el operador revisa**: que esa partición tenga miembro asignado (`--members --verbose`),
rebalanceos en el log, errores/`REINTENTO` del service (RDS lento o caído), un evento que falla repetidamente
(`FALLO_TRANSITORIO_AGOTADO`), keys “calientes” que concentran tráfico y el `CURRENT-OFFSET` que no avanza.

---

## 8. Log operativo (`/opt/mesatech/logs/operacion.jsonl`)

Formato: una línea JSON por evento con `fechaUtc, nivel, servicio, grupo, topico, particion, offset, key, eventId, resultado`
+ `decision` (éxito) o `campo`/`motivo`/`destino` (rechazo). Sin tokens, contraseñas ni datos personales (no se registra
título, descripción, nombre ni `solicitanteId`).

| resultado | Quién | Significado |
|---|---|---|
| `ENVIO_CONFIRMADO` / `ENVIO_FALLIDO` | productores Kafka | ack del broker con partición/offset, o fallo |
| `RABBIT_PUBLICACION_CONFIRMADA` / `_FALLIDA` | ms-catalogo | confirm/return de RabbitMQ |
| `RABBIT_CONSUMO_GUARDADO` | ms-solicitudes | copia guardada antes del ack |
| `PROCESADO` | listeners | regla aplicada y **guardada** (`decision`) |
| `RECHAZADO` | listeners | DTO inválido (`campo`, `motivo`), enviado a `mesatech.eventos.rechazados` |
| `REINTENTO` / `FALLO_TRANSITORIO_AGOTADO` | error handler | reintento acotado 3 × 2 s; luego tópico de rechazos |
| `DUPLICADO_OMITIDO` | listeners | `eventId` ya procesado (re-entrega) |

**Reconstruir un caso por eventId**
```bash
./infra/scripts/buscar-evento.sh ‹eventId›            # EC2-3 y EC2-4
# o: grep '"eventId":"‹eventId›"' /opt/mesatech/logs/operacion.jsonl | jq .
mysql … -e "SELECT * FROM mesatech_solicitudes.evento_procesado WHERE event_id='‹eventId›'"
```
**Exportar la ejecución real para la entrega**: `cat /opt/mesatech/logs/operacion.jsonl` de EC2-3 y EC2-4 → combinar ordenando por `fechaUtc`
(`cat a.jsonl b.jsonl | jq -s -c 'sort_by(.fechaUtc)[]' > evidencias/operacion.jsonl`). El archivo `evidencias/operacion.jsonl` incluido es
**solo un ejemplo de formato**: reemplázalo por el exportado de tu ejecución.

---

## 9. Guion de demostración en vivo (15 min)

1. (1 min) Arquitectura §1 y servicios arriba en las 6 EC2 (`systemctl status`, `docker compose ps`).
2. (3 min) React: login admin1 → crear categoría → aparece “disponible” en Solicitudes → login cliente1 → crear solicitud ALTA.
3. (3 min) Seguir esa solicitud: respuesta (eventId, partición, offset) → `buscar-evento.sh` → fila en `atencion_solicitud` / `evento_procesado`.
4. (3 min) Validación: publicar inválido T2 + válido T2 con key 501 → log RECHAZADO (campo/motivo) → nada en RDS → válido PROCESADO.
5. (3 min) Lag: mostrar CSV conc1 vs conc3 y calcular en vivo `lag = end − current` sumando P0..P2.
6. (2 min) Preguntas. **Cada integrante** debe saber: por qué la key es `solicitudId`/`prioridadId`, cómo leer `kafka-consumer-groups --describe`, y dónde está cada evidencia.
