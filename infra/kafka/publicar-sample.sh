#!/usr/bin/env bash
# Publica un archivo JSON de /samples-kafka con su key (lo compacta a una línea).
# Uso: ./publicar-sample.sh <topico> <key> <archivo.json>
#  ej: ./publicar-sample.sh mesatech.solicitud.creada 501 ../../samples-kafka/topico1-solicitud-creada-INVALIDO.json
set -euo pipefail
TOPICO=${1:?topico}; KEY=${2:?key}; ARCHIVO=${3:?archivo}
LINEA=$(python3 - "$ARCHIVO" "${NUEVO_ID:-0}" <<'PY2'
import json, sys, uuid, datetime
d = json.load(open(sys.argv[1], encoding="utf-8"))
if sys.argv[2] == "1":
    d["eventId"] = str(uuid.uuid4())
    d["fechaEvento"] = datetime.datetime.now(datetime.timezone.utc).isoformat().replace("+00:00", "Z")
print(json.dumps(d, ensure_ascii=False, separators=(",", ":")))
PY2
)
echo "${KEY}|${LINEA}" | docker exec -i mesatech-kafka /opt/kafka/bin/kafka-console-producer.sh \
  --bootstrap-server kafka:29092 --topic "$TOPICO" --property parse.key=true --property "key.separator=|"
echo "Publicado en $TOPICO key=$KEY : $ARCHIVO"
