#!/usr/bin/env bash
# Reconstruye un caso a partir de un eventId usando el log operativo (JSONL).
# Uso: ./buscar-evento.sh <eventId> [archivo=/opt/mesatech/logs/operacion.jsonl]
set -euo pipefail
ID=${1:?eventId}; LOG=${2:-/opt/mesatech/logs/operacion.jsonl}
if command -v jq >/dev/null; then
  grep -h "\"eventId\":\"$ID\"" "$LOG"* | jq -c '{fechaUtc,nivel,servicio,resultado,grupo,topico,particion,offset,key,decision,campo,motivo}'
else
  grep -h "\"eventId\":\"$ID\"" "$LOG"*
fi
echo "-- En RDS Solicitudes:  SELECT * FROM evento_procesado WHERE event_id='$ID';"
