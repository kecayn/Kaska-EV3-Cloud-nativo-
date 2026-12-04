# MesaTech Cloud — Guía paso a paso AWS (6 EC2 + 2 RDS + API Gateway HTTP)

Región **us-east-1** (AWS Academy Learner Lab) · VPC **por defecto** (172.31.0.0/16) · Ubuntu Server **24.04 LTS** · MySQL **8.0**.
Las IP de ejemplo (172.31.20.x) son ficticias: AWS asigna las reales y tú las anotas en la tabla de inventario.

## 0. Topología

| # | Nombre EC2 | Rol | Tipo sugerido | Puerto(s) de servicio | Security group |
|---|---|---|---|---|---|
| 1 | `mesatech-ec2-1-react` | React compilado servido por nginx | t3.micro | 80 | `sg-mesatech-react` |
| 2 | `mesatech-ec2-2-bff` | BFF Spring Boot | t3.small | 8080 | `sg-mesatech-bff` |
| 3 | `mesatech-ec2-3-ms-catalogo` | ms-catalogo (publicador RabbitMQ, productor Kafka T3) | t3.small | 8081 | `sg-mesatech-ms-catalogo` |
| 4 | `mesatech-ec2-4-ms-solicitudes` | ms-solicitudes (consumidor RabbitMQ, productor T1/T2, consumidor T1/T2/T3) | t3.small | 8082 | `sg-mesatech-ms-solicitudes` |
| 5 | `mesatech-ec2-5-rabbitmq` | RabbitMQ en Docker Compose | t3.small | 5672, 15672 | `sg-mesatech-rabbitmq` |
| 6 | `mesatech-ec2-6-kafka` | Kafka KRaft en Docker Compose | t3.medium (o t3.small) | 9092 | `sg-mesatech-kafka` |
| — | `mesatech-rds-catalogo` | RDS MySQL, dueño ms-catalogo | db.t3.micro | 3306 | `sg-mesatech-rds-catalogo` |
| — | `mesatech-rds-solicitudes` | RDS MySQL, dueño ms-solicitudes | db.t3.micro | 3306 | `sg-mesatech-rds-solicitudes` |

**Kafka:** 3 tópicos de negocio × 3 particiones = **9 particiones**:
`mesatech.solicitud.creada`, `mesatech.solicitud.estado-cambiado` y `mesatech.prioridad.nombre-cambiado`.
El proyecto agrega además el tópico auxiliar de rechazos `mesatech.eventos.rechazados` (3 particiones más). El enunciado EP3 lo permite: si agregan un tópico de errores, también debe tener 3 particiones.

```
Navegador ──túnel SSH──► EC2-1 nginx (React)
   │  HTTPS + Bearer
   ▼
API Gateway HTTP API (JWT Entra ID, CORS) ──► EC2-2 BFF :8080 ──► EC2-3 ms-catalogo :8081 ──► RDS Catálogo
                                                         └──────► EC2-4 ms-solicitudes :8082 ─► RDS Solicitudes
EC2-3 ──AMQP 5672──► EC2-5 RabbitMQ ──► EC2-4
EC2-3, EC2-4 ──9092──► EC2-6 Kafka ──► EC2-4 (3 grupos de consumidores)
```

---

## 1. Antes de empezar

1. Inicia el Learner Lab con **Start Lab** y espera el punto verde. Entra con **AWS**.
2. Descarga la llave en **AWS Details → Download PEM** (`labsuser.pem`). En Linux o Mac ejecuta `chmod 400 labsuser.pem`.
3. Averigua tu IP pública (por ejemplo en https://checkip.amazonaws.com). La usarás como `TU_IP/32` en SSH y en las consolas de administración.
   ⚠️ Si cambias de red (casa o universidad), actualiza esas reglas.

---

## 2. Security groups (EC2 → Security Groups → Create security group)

Crea todos en la **VPC por defecto**. Deja las reglas de salida por defecto (todo permitido).
**Créalos en este orden**, porque varios usan otro security group como origen.

| # | Nombre | Descripción | Reglas de ENTRADA (tipo · puerto · origen) |
|---|---|---|---|
| 1 | `sg-mesatech-react` | EC2-1 React/nginx | SSH · 22 · `TU_IP/32` <br> HTTP · 80 · `TU_IP/32` *(opcional; con túnel SSH no hace falta)* |
| 2 | `sg-mesatech-bff` | EC2-2 BFF | SSH · 22 · `TU_IP/32` <br> Custom TCP · 8080 · `0.0.0.0/0` (*API Gateway no tiene IP fija; el BFF valida el JWT en cada request*) |
| 3 | `sg-mesatech-ms-catalogo` | EC2-3 ms-catalogo | SSH · 22 · `TU_IP/32` <br> Custom TCP · 8081 · `sg-mesatech-bff` |
| 4 | `sg-mesatech-ms-solicitudes` | EC2-4 ms-solicitudes | SSH · 22 · `TU_IP/32` <br> Custom TCP · 8082 · `sg-mesatech-bff` |
| 5 | `sg-mesatech-rabbitmq` | EC2-5 RabbitMQ | SSH · 22 · `TU_IP/32` <br> Custom TCP · 5672 · `sg-mesatech-ms-catalogo` <br> Custom TCP · 5672 · `sg-mesatech-ms-solicitudes` <br> Custom TCP · 15672 · `TU_IP/32` |
| 6 | `sg-mesatech-kafka` | EC2-6 Kafka | SSH · 22 · `TU_IP/32` <br> Custom TCP · 9092 · `sg-mesatech-ms-catalogo` <br> Custom TCP · 9092 · `sg-mesatech-ms-solicitudes` <br> Custom TCP · 8085 · `TU_IP/32` *(solo si usas Kafka UI)* |
| 7 | `sg-mesatech-rds-catalogo` | RDS Catálogo | MySQL/Aurora · 3306 · `sg-mesatech-ms-catalogo` |
| 8 | `sg-mesatech-rds-solicitudes` | RDS Solicitudes | MySQL/Aurora · 3306 · `sg-mesatech-ms-solicitudes` |

Reglas de seguridad que el profesor revisa:
- Nada de 3306, 5672, 9092 ni 15672 abierto a `0.0.0.0/0`.
- Cada RDS solo acepta conexiones desde **su** microservicio.
- Los brokers solo aceptan conexiones desde los dos microservicios. El BFF **no** se conecta a RDS ni a los brokers.

📸 Toma una captura de **Inbound rules** de cada security group.

---

## 3. RDS (créalos primero: tardan unos 10 minutos)

**RDS → Create database**, repítelo dos veces:

| Campo | RDS Catálogo | RDS Solicitudes |
|---|---|---|
| Creation method | Standard create | Standard create |
| Engine | MySQL · versión 8.0.x | MySQL · 8.0.x |
| Template | Free tier (o Dev/Test) | igual |
| DB instance identifier | `mesatech-rds-catalogo` | `mesatech-rds-solicitudes` |
| Master username | `admin` | `admin` |
| Credentials | *Self managed*, tu clave (guárdala fuera del repo) | ídem |
| Instance class | db.t3.micro (o db.t4g.micro) | ídem |
| Storage | gp2/gp3 20 GiB, **sin** autoscaling | ídem |
| Compute resource | **Don't connect to an EC2 compute resource** | ídem |
| VPC | Default VPC | Default VPC |
| Public access | **No** | **No** |
| VPC security group | *Choose existing* → `sg-mesatech-rds-catalogo` (**quita `default`**) | `sg-mesatech-rds-solicitudes` (quita `default`) |
| Monitoring | **Desmarca Enhanced Monitoring** (Academy no tiene el rol) | ídem |
| Additional config → Initial database name | (vacío; lo crea el script SQL) | (vacío) |
| Backups | 1 día o desactivado | ídem |

Cuando estén en estado **Available**, copia cada **Endpoint** (Connectivity & security).
📸 Toma capturas de la lista con las 2 instancias y de Connectivity & security de cada una (endpoint, Public access No, SG).

---

## 4. Lanzar las 6 EC2 (EC2 → Launch instances)

Configuración común:
- **AMI**: Ubuntu Server 24.04 LTS (HVM), SSD, **64-bit (x86)**.
- **Key pair**: `vockey`.
- **Network settings → Edit**: VPC por defecto. *Subnet* puede quedar en "No preference", aunque conviene usar la **misma** subred (por ejemplo us-east-1a) para todas. **Auto-assign public IP: Enable**.
- **Firewall**: *Select existing security group* → el de la tabla del punto 0.
- **Storage**: 20 GiB gp3 (Kafka y RabbitMQ: 20–30 GiB).
- **Advanced → IAM instance profile**: `LabInstanceProfile` (opcional).

Lanza una por una con su **Name** y su SG. Anota en el inventario: **Instance ID, IP privada, IP pública**.

### 4.1 Elastic IP (recomendado para EC2-2)
Cada vez que se reinicia el Learner Lab, las **IP públicas cambian**; las privadas no.
API Gateway apunta a la IP pública del BFF, así que fíjala:
**EC2 → Elastic IPs → Allocate → Associate → `mesatech-ec2-2-bff`.**
(Opcional: haz lo mismo con EC2-1.)

### 4.2 Conectarse por SSH
```bash
ssh -i labsuser.pem ubuntu@<IP-publica-EC2-n>
git clone <url-de-tu-repo> mesatech-cloud && cd mesatech-cloud   # o sube el ZIP con scp
```
📸 Toma una captura de la lista de instancias (ID, nombre, IP privada, estado *Running*).

---

## 5. EC2-5 · RabbitMQ (instalación desde cero)

```bash
./infra/scripts/instalar-docker-ubuntu.sh && exit         # vuelve a entrar por SSH (grupo docker)
cd mesatech-cloud/infra/rabbitmq
cp .env.example .env && nano .env && chmod 600 .env        # claves reales de admin, publicador y consumidor
docker compose config --quiet && echo OK
docker compose pull
docker compose up -d
docker compose ps
docker compose logs --tail=30 rabbitmq
./setup-rabbitmq.sh                                         # vhost mesatech, usuarios, permisos, exchange, cola, binding
```
Abre la consola de administración en `http://<IP-publica-EC2-5>:15672` (solo desde tu IP).
📸 Captura cada comando, el vhost, los usuarios, los permisos, el exchange `catalogo.exchange`, la cola `solicitudes.catalogo.queue` y el binding.

## 6. EC2-6 · Kafka

```bash
./infra/scripts/instalar-docker-ubuntu.sh && exit
cd mesatech-cloud/infra/kafka
hostname -I | awk '{print $1}'                              # IP privada de EC2-6
docker run --rm apache/kafka:3.9.1 /opt/kafka/bin/kafka-storage.sh random-uuid
cp .env.example .env && nano .env                           # KAFKA_ADVERTISED_HOST=<IP privada EC2-6>, KAFKA_CLUSTER_ID=<uuid>
docker compose config --quiet && docker compose pull && docker compose up -d
docker compose logs kafka-init                              # 4 tópicos con PartitionCount: 3
./topicos.sh
```
⚠️ `KAFKA_ADVERTISED_HOST` **tiene** que ser la IP **privada** de EC2-6. Si pones la pública o `localhost`, los microservicios conectan pero no reciben ni envían mensajes.
📸 Captura el `--describe` de los 3 tópicos de negocio (3 particiones cada uno = 9).

## 7. EC2-3 · ms-catalogo + RDS Catálogo

```bash
./infra/scripts/instalar-runtime-app.sh
# Crear BD, usuario y tablas (reemplaza CAMBIAR_CLAVE_APP en una copia local, no en el repo)
cp infra/sql/rds-catalogo.sql /tmp/c.sql && nano /tmp/c.sql
mysql -h <endpoint-rds-catalogo> -u admin -p < /tmp/c.sql && rm /tmp/c.sql
mysql -h <endpoint-rds-catalogo> -u admin -p -e "USE mesatech_catalogo; SHOW TABLES; SELECT * FROM prioridad;"
# Desplegar (1ª vez crea /opt/mesatech/ms-catalogo/.env; complétalo y vuelve a ejecutar)
./infra/scripts/desplegar-servicio.sh ms-catalogo
nano /opt/mesatech/ms-catalogo/.env      # endpoint RDS Catálogo, IP privada EC2-5 (RabbitMQ), IP privada EC2-6:9092
./infra/scripts/desplegar-servicio.sh ms-catalogo
curl -s localhost:8081/actuator/health
```

## 8. EC2-4 · ms-solicitudes + RDS Solicitudes

```bash
./infra/scripts/instalar-runtime-app.sh
cp infra/sql/rds-solicitudes.sql /tmp/s.sql && nano /tmp/s.sql
mysql -h <endpoint-rds-solicitudes> -u admin -p < /tmp/s.sql && rm /tmp/s.sql
./infra/scripts/desplegar-servicio.sh ms-solicitudes
nano /opt/mesatech/ms-solicitudes/.env   # endpoint RDS Solicitudes, IP EC2-5, IP EC2-6:9092, KAFKA_CONCURRENCY=3
./infra/scripts/desplegar-servicio.sh ms-solicitudes
curl -s localhost:8082/actuator/health
grep "partitions assigned" /opt/mesatech/logs/ms-solicitudes.out.log
```
📸 Prueba de aislamiento: desde EC2-4, `mysql -h <endpoint-rds-catalogo> ...` debe quedar **colgado o dar timeout**, porque el SG solo admite EC2-3.

## 9. EC2-2 · BFF

```bash
./infra/scripts/instalar-runtime-app.sh
./infra/scripts/desplegar-servicio.sh bff
nano /opt/mesatech/bff/.env
#   ENTRA_ISSUER=https://login.microsoftonline.com/c0d34494-b041-42e2-bab6-571f5a074e63/v2.0
#   ENTRA_AUDIENCE=0ee184c9-b647-451f-8d6a-b8f5f1fbc3f0
#   ENTRA_REQUIRED_SCOPE=MesaTech.Access
#   CATALOGO_URL=http://<IP privada EC2-3>:8081
#   SOLICITUDES_URL=http://<IP privada EC2-4>:8082
./infra/scripts/desplegar-servicio.sh bff
curl -s localhost:8080/actuator/health                     # UP
curl -i localhost:8080/v1/solicitudes/mias                 # 401 (sin token)
```

---

## 10. API Gateway (HTTP API) con versionamiento v1 / v2

**Estrategia de versionamiento:** la versión va **en la ruta** (`/v1/...` y `/v2/...`). Ambas conviven en la **misma API** y en el mismo stage. Cada versión tiene su propia integración hacia el BFF, que a su vez enruta `/v1/**` y `/v2/**`.
- **v1** es el contrato original: listas simples.
- **v2** extiende sin romper a v1. Por ejemplo, `GET /v2/solicitudes/mias` devuelve `{version, total, items[]}` con `tipoAtencion` y `ultimoSeguimiento`, y agrega consultas operativas como seguimiento, atención preferente, revisiones de prioridad y búsqueda de eventos.
- Los clientes de v1 siguen funcionando. Para retirar una versión basta con quitar sus rutas.

### 10.1 Crear la API
**API Gateway → Create API → HTTP API → Build.** Nombre `mesatech-http-api`. No agregues integraciones todavía: haz *Next* hasta el final. El stage `$default` debe quedar con **Auto-deploy** activado.

### 10.2 Integraciones (Develop → Integrations → Manage integrations → Create)
| Integración | Tipo | Método | URL |
|---|---|---|---|
| `bff-v1` | HTTP URI | ANY | `http://<ElasticIP-EC2-2>:8080/v1/{proxy}` |
| `bff-v2` | HTTP URI | ANY | `http://<ElasticIP-EC2-2>:8080/v2/{proxy}` |

### 10.3 Rutas (Develop → Routes → Create)
Crea **métodos explícitos**. **No uses `ANY`**: si una ruta ANY lleva authorizer, el *preflight* OPTIONS del navegador también exigiría token y CORS fallaría.

| Ruta | Integración |
|---|---|
| `GET /v1/{proxy+}` | bff-v1 |
| `POST /v1/{proxy+}` | bff-v1 |
| `PUT /v1/{proxy+}` | bff-v1 |
| `PATCH /v1/{proxy+}` | bff-v1 |
| `DELETE /v1/{proxy+}` | bff-v1 |
| `GET /v2/{proxy+}` | bff-v2 |

(Agrega `POST/PATCH /v2/{proxy+}` solo si después creas operaciones v2 de escritura.)
Asocia cada ruta a su integración en **Attach integration**.

### 10.4 Authorizer JWT (Develop → Authorization → Manage authorizers → Create)
| Campo | Valor |
|---|---|
| Type | JWT |
| Name | `entra-jwt` |
| Identity source | `$request.header.Authorization` |
| Issuer URL | `https://login.microsoftonline.com/c0d34494-b041-42e2-bab6-571f5a074e63/v2.0` |
| Audience | `0ee184c9-b647-451f-8d6a-b8f5f1fbc3f0` |

Luego ve a **Attach authorizers to routes** y adjunta `entra-jwt` a **las 6 rutas**.
*(Authorization scopes en la ruta: déjalo vacío. El BFF ya exige `MesaTech.Access` y los roles.)*

### 10.5 CORS (Develop → CORS → Configure)
| Campo | Valor |
|---|---|
| Access-Control-Allow-Origin | `http://localhost:5173` |
| Access-Control-Allow-Headers | `authorization,content-type` |
| Access-Control-Allow-Methods | `GET,POST,PUT,PATCH,DELETE,OPTIONS` |
| Access-Control-Max-Age | `300` |
| Allow credentials | No |

### 10.6 Probar
Copia la **Invoke URL** (`https://<api-id>.execute-api.us-east-1.amazonaws.com`).
```bash
curl -i https://<api-id>.execute-api.us-east-1.amazonaws.com/v1/solicitudes/mias   # 401 Unauthorized (JWT authorizer)
```
📸 Toma capturas de: rutas, integraciones, authorizer (issuer y audience), CORS, stage `$default` y el 401.

---

## 11. EC2-1 · React (nginx)

**Por qué túnel SSH:** Entra ID exige que el Redirect URI de una SPA sea **HTTPS** o `http://localhost`. La EC2-1 solo tiene HTTP con IP pública, así que se accede por túnel SSH y el navegador ve `http://localhost:5173`, que ya está registrado en `mesatech-spa`.

```bash
# En EC2-1
cp frontend/.env.example frontend/.env.production && nano frontend/.env.production
#   VITE_ENTRA_CLIENT_ID=<Id. de aplicación de mesatech-spa>
#   VITE_ENTRA_TENANT_ID=c0d34494-b041-42e2-bab6-571f5a074e63
#   VITE_ENTRA_REDIRECT_URI=http://localhost:5173
#   VITE_API_SCOPE=api://0ee184c9-b647-451f-8d6a-b8f5f1fbc3f0/MesaTech.Access
#   VITE_API_BASE_URL=https://<api-id>.execute-api.us-east-1.amazonaws.com
./infra/scripts/desplegar-frontend.sh
```
```bash
# En TU computador (deja la terminal abierta)
ssh -i labsuser.pem -N -L 5173:localhost:80 ubuntu@<IP-publica-EC2-1>
# Abre http://localhost:5173 → Iniciar sesión → admin1 / cliente1 / operador1
```
*Alternativa con HTTPS real:* Elastic IP en EC2-1, dominio `<ip-con-guiones>.sslip.io` y certificado de Let's Encrypt con `certbot --nginx`. Después agrega `https://<ip>.sslip.io` como Redirect URI en `mesatech-spa` y como origen CORS en API Gateway. Es más trabajo y depende de servicios externos.

---

## 12. Prueba de humo (en este orden)

1. **admin1 → Catálogo:** crea la categoría "Redes". En la respuesta deben aparecer `eventId` y `CONFIRMADA_POR_RABBITMQ`.
2. **Solicitudes → Actualizar categorías:** debe aparecer "Redes · disponible" (llegó por RabbitMQ a RDS Solicitudes).
3. **cliente1:** crea una solicitud ALTA con "Redes". La respuesta trae `eventId`, partición y offset.
4. **EC2-4:** `tail /opt/mesatech/logs/operacion.jsonl` muestra `PROCESADO` con `ATENCION_PREFERENTE`.
5. **operador1:** cambia el estado a ASIGNADA, luego EN_PROCESO y luego RESUELTA. Los resultados son `CONTINUA_SEGUIMIENTO` y finalmente `SALIDA_ATENCION`, todos en la misma partición y con offsets crecientes.
6. **admin1:** renombra la prioridad 2 de "Media" a "MEDIA" (`CORRECCION_FORMATO`) y la 3 de "Baja" a "Mínima" (`REQUIERE_REVISION`).
7. **v1/v2:** prueba "Mis solicitudes" con el selector en v1 y luego en v2.

## 13. Cada vez que reinicies el Learner Lab

Orden de arranque:
1. RDS (se reanudan solos).
2. EC2-5 (`docker compose up -d`) y EC2-6 (`docker compose up -d`).
3. EC2-4.
4. EC2-3.
5. EC2-2.
6. EC2-1.

Los servicios Java arrancan solos porque están en systemd con `enable`.

Revisa además:
- Si la **IP pública del BFF** cambió (no aplica si usas Elastic IP), actualiza la URL de las dos integraciones de API Gateway.
- Si cambió **tu** IP pública, actualiza las reglas `TU_IP/32`.
- Las **IP privadas no cambian**: los `.env` siguen siendo válidos.
- ⚠️ AWS Academy detiene las EC2 al terminar la sesión, pero **las RDS siguen consumiendo crédito**. Detenlas desde la consola de RDS cuando no las uses (se reactivan solas a los 7 días).

## 14. Inventario para el informe

| Recurso | Nombre | ID / Endpoint | IP privada | IP pública/EIP | SG |
|---|---|---|---|---|---|
| EC2-1 | mesatech-ec2-1-react | i-… | | | sg-mesatech-react |
| EC2-2 | mesatech-ec2-2-bff | i-… | | EIP … | sg-mesatech-bff |
| EC2-3 | mesatech-ec2-3-ms-catalogo | i-… | | | sg-mesatech-ms-catalogo |
| EC2-4 | mesatech-ec2-4-ms-solicitudes | i-… | | | sg-mesatech-ms-solicitudes |
| EC2-5 | mesatech-ec2-5-rabbitmq | i-… | | | sg-mesatech-rabbitmq |
| EC2-6 | mesatech-ec2-6-kafka | i-… | | | sg-mesatech-kafka |
| RDS | mesatech-rds-catalogo | …rds.amazonaws.com | — | — (privada) | sg-mesatech-rds-catalogo |
| RDS | mesatech-rds-solicitudes | …rds.amazonaws.com | — | — (privada) | sg-mesatech-rds-solicitudes |
| API | mesatech-http-api | api-id … | — | Invoke URL | — |
