# Despliegue por EC2 (valores ya configurados)

Cada carpeta `ec2-*` es exactamente lo que se copia a esa EC2. IPs privadas, Elastic IPs, endpoints RDS y datos de
Entra ID **ya están puestos**. Solo faltan las **claves** (`CAMBIAR_...`) y 2 datos (`PEGAR_...`).

| Carpeta | EC2 | IP privada | Copiar con (desde `mesatech-cloud\desplegar` en PowerShell) |
|---|---|---|---|
| `ec2-rabbitmq` | EC2-RabbitMQ | 172.31.19.188 | ✅ ya instalado |
| `ec2-kafka` | EC2-KAFKA | 172.31.27.44 | `scp -i ..\..\EV3-Examen.pem -r .\ec2-kafka ubuntu@<IP-publica>:~` |
| `ec2-ms-catalogo` | EC2-MS-CATALOGO | 172.31.24.98 | `scp -i ..\..\EV3-Examen.pem -r .\ec2-ms-catalogo ubuntu@<IP-publica>:~` |
| `ec2-ms-solicitudes` | EC2-SOLICITUDES | 172.31.16.198 | `scp -i ..\..\EV3-Examen.pem -r .\ec2-ms-solicitudes ubuntu@<IP-publica>:~` |
| `ec2-bff` | EC2-BFF | 172.31.21.151 (EIP 52.71.34.205) | `scp -i ..\..\EV3-Examen.pem -r .\ec2-bff ubuntu@52.71.34.205:~` |
| `ec2-react` | EC2-1 React | 172.31.25.206 (EIP 54.159.230.92) | `scp -i ..\..\EV3-Examen.pem -r .\ec2-react ubuntu@54.159.230.92:~` |

En cada EC2:  `cd ~/ec2-xxx && chmod +x *.sh && ./instalar.sh`

## Dónde poner cada clave (en tu PC, antes de copiar; o en la EC2 con `nano .env`)

| Valor | Archivo(s) | Debe ser igual a |
|---|---|---|
| `CAMBIAR_CLAVE_APP_CATALOGO` | `ec2-ms-catalogo/.env` **y** `ec2-ms-catalogo/rds-catalogo.sql` (línea `IDENTIFIED BY`) | la misma clave en ambos |
| `CAMBIAR_CLAVE_APP_SOLICITUDES` | `ec2-ms-solicitudes/.env` **y** `ec2-ms-solicitudes/rds-solicitudes.sql` | la misma clave en ambos |
| `CAMBIAR_CLAVE_RABBIT_PUBLISHER` | `ec2-ms-catalogo/.env` | `RABBITMQ_PUBLISHER_PASSWORD` del `.env` de la EC2-RabbitMQ |
| `CAMBIAR_CLAVE_RABBIT_CONSUMER` | `ec2-ms-solicitudes/.env` | `RABBITMQ_CONSUMER_PASSWORD` del `.env` de la EC2-RabbitMQ |
| clave maestra RDS (`admin`) | no va en ningún archivo | se escribe solo cuando `mysql -p` la pide |

| Dato pendiente | Archivo | De dónde sale |
|---|---|---|
| `PEGAR_ID_APLICACION_MESATECH_SPA` | `frontend/.env.production` | Entra ID → Registros de aplicaciones → mesatech-spa → Id. de aplicación (cliente) |
| `PEGAR_INVOKE_URL_API_GATEWAY` | `frontend/.env.production` | API Gateway → mesatech-http-api → Stages → $default → Invoke URL (cuando lo creemos) |

`instalar.sh` de cada microservicio ejecuta su script SQL la primera vez (te pide la **clave maestra** del RDS).

Verifica el endpoint de RDS Solicitudes (`mesatech-rds-solicitudes.c9yass68q3os.us-east-1.rds.amazonaws.com`) en la consola cuando la instancia esté *Disponible*.
Los `.env` NO se suben a GitHub (`.gitignore`).

## Kafka UI (consola web de Kafka, equivalente a la de RabbitMQ)

Corre en **EC2-1 React** (tiene RAM libre) y escucha solo en `127.0.0.1:8085`.

1. AWS → Security Groups → `sg-mesatech-kafka` → Editar reglas de entrada → **Agregar**: TCP personalizado · 9092 · origen `sg-mesatech-react`.
2. `scp -i ..\..\EV3-Examen.pem -r .\ec2-kafka-ui ubuntu@54.159.230.92:~`
3. En la EC2: `cd ~/ec2-kafka-ui && chmod +x instalar.sh && ./instalar.sh`
4. Túnel con 2 puertos (en tu PC):
   `ssh -i ..\EV3-Examen.pem -N -L 5173:localhost:80 -L 8085:localhost:8085 ubuntu@54.159.230.92`
5. React: http://localhost:5173 · Kafka UI: http://localhost:8085
