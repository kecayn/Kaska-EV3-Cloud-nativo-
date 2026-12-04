#!/usr/bin/env bash
# Crea (de forma idempotente) los recursos de mensajería de MesaTech dentro del contenedor:
#  vhost, usuarios publicador/consumidor (sin tag administrator), permisos mínimos,
#  exchange direct durable, cola durable sin autoeliminación y binding.
# Uso (en EC2-5, en la carpeta infra/rabbitmq):  ./setup-rabbitmq.sh
set -euo pipefail
cd "$(dirname "$0")"
[ -f .env ] || { echo "Falta .env (copia .env.example)"; exit 1; }
set -a; source .env; set +a

C=mesatech-rabbitmq
ctl()   { docker exec "$C" rabbitmqctl "$@"; }
adm()   { docker exec "$C" rabbitmqadmin -u "$RABBITMQ_ADMIN_USER" -p "$RABBITMQ_ADMIN_PASSWORD" -V "$RABBITMQ_VHOST" "$@"; }

echo "== Esperando broker"; until docker exec "$C" rabbitmq-diagnostics -q ping >/dev/null 2>&1; do sleep 3; done

echo "== Virtual host $RABBITMQ_VHOST"
ctl add_vhost "$RABBITMQ_VHOST" 2>/dev/null || echo "   (ya existe)"
ctl set_permissions -p "$RABBITMQ_VHOST" "$RABBITMQ_ADMIN_USER" ".*" ".*" ".*"

echo "== Usuario publicador (solo puede ESCRIBIR en el exchange)"
ctl add_user "$RABBITMQ_PUBLISHER_USER" "$RABBITMQ_PUBLISHER_PASSWORD" 2>/dev/null || ctl change_password "$RABBITMQ_PUBLISHER_USER" "$RABBITMQ_PUBLISHER_PASSWORD"
ctl set_user_tags "$RABBITMQ_PUBLISHER_USER"
#                         configure  write                        read
ctl set_permissions -p "$RABBITMQ_VHOST" "$RABBITMQ_PUBLISHER_USER" "^$" "^${RABBITMQ_EXCHANGE}$" "^$"

echo "== Usuario consumidor (solo puede LEER de la cola)"
ctl add_user "$RABBITMQ_CONSUMER_USER" "$RABBITMQ_CONSUMER_PASSWORD" 2>/dev/null || ctl change_password "$RABBITMQ_CONSUMER_USER" "$RABBITMQ_CONSUMER_PASSWORD"
ctl set_user_tags "$RABBITMQ_CONSUMER_USER"
ctl set_permissions -p "$RABBITMQ_VHOST" "$RABBITMQ_CONSUMER_USER" "^$" "^$" "^${RABBITMQ_QUEUE}$"

echo "== Exchange, cola y binding"
adm declare exchange name="$RABBITMQ_EXCHANGE" type=direct durable=true auto_delete=false
adm declare queue name="$RABBITMQ_QUEUE" durable=true auto_delete=false
adm declare binding source="$RABBITMQ_EXCHANGE" destination="$RABBITMQ_QUEUE" destination_type=queue routing_key="$RABBITMQ_ROUTING_KEY"

echo "== Verificación"
ctl list_vhosts
ctl list_users
ctl list_permissions -p "$RABBITMQ_VHOST"
ctl list_exchanges -p "$RABBITMQ_VHOST" name type durable | grep -E "name|$RABBITMQ_EXCHANGE"
ctl list_queues -p "$RABBITMQ_VHOST" name durable auto_delete messages_ready messages_unacknowledged
ctl list_bindings -p "$RABBITMQ_VHOST" source_name destination_name routing_key | grep -E "source|$RABBITMQ_EXCHANGE"
echo "OK"
