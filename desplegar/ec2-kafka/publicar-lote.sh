#!/usr/bin/env bash
# Publica un LOTE reproducible de cambios de estado (tópico 2) para la prueba de consumer lag.
# Misma distribución de keys en cada corrida: solicitudes 9001..(9000+K), en el mismo orden.
# Cada solicitud recorre transiciones VÁLIDAS: CREADA->ASIGNADA->EN_PROCESO->RESUELTA->EN_PROCESO->RESUELTA...
# Uso: ./publicar-lote.sh [eventos_por_key=20] [num_keys=30]   => 600 eventos por defecto
set -euo pipefail
POR_KEY=${1:-20}; KEYS=${2:-30}
TOPICO=mesatech.solicitud.estado-cambiado
python3 - "$POR_KEY" "$KEYS" <<'PY' | docker exec -i mesatech-kafka /opt/kafka/bin/kafka-console-producer.sh \
    --bootstrap-server kafka:29092 --topic mesatech.solicitud.estado-cambiado \
    --property parse.key=true --property "key.separator=|" --producer-property acks=all
import json, sys, uuid, datetime
por_key, keys = int(sys.argv[1]), int(sys.argv[2])
ciclo = [("CREADA","ASIGNADA"),("ASIGNADA","EN_PROCESO"),("EN_PROCESO","RESUELTA")]
extra = [("RESUELTA","EN_PROCESO"),("EN_PROCESO","RESUELTA")]
def transiciones(n):
    out = list(ciclo)
    while len(out) < n:
        out += extra
    return out[:n]
seqs = {9000+k: transiciones(por_key) for k in range(1, keys+1)}
for i in range(por_key):                 # intercalado: ronda i para todas las keys
    for sid, seq in seqs.items():
        ant, nue = seq[i]
        ev = {"eventId": str(uuid.uuid4()), "tipoEvento": "SOLICITUD_ESTADO_CAMBIADO",
              "fechaEvento": datetime.datetime.now(datetime.timezone.utc).isoformat().replace("+00:00","Z"),
              "solicitudId": sid, "estadoAnterior": ant, "estadoNuevo": nue}
        print(f"{sid}|{json.dumps(ev, separators=(',',':'))}")
PY
echo "Lote publicado: $((POR_KEY*KEYS)) eventos en $TOPICO ($(date -u +%Y-%m-%dT%H:%M:%SZ))"
