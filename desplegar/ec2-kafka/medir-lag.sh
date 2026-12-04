#!/usr/bin/env bash
# Mide el consumer lag por partición cada N segundos y lo guarda en CSV.
#   lag = LOG-END-OFFSET - CURRENT-OFFSET ; total del grupo en el tópico = suma de las 3 particiones
# Uso: ./medir-lag.sh <grupo> <etiqueta> [intervalo_seg=5] [repeticiones=60]
#  ej: ./medir-lag.sh mesatech-solicitudes-seguimiento conc1 5 60
set -uo pipefail
GRUPO=${1:?grupo}; ETIQ=${2:?etiqueta}; INT=${3:-5}; REP=${4:-60}
OUT="lag_${GRUPO}_${ETIQ}.csv"
[ -f "$OUT" ] || echo "fechaUtc,etiqueta,grupo,topico,particion,currentOffset,logEndOffset,lag,consumerId" > "$OUT"
for ((i=1; i<=REP; i++)); do
  TS=$(date -u +%Y-%m-%dT%H:%M:%SZ)
  docker exec mesatech-kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka:29092 \
     --describe --group "$GRUPO" 2>/dev/null \
  | awk -v ts="$TS" -v et="$ETIQ" '$1!="GROUP" && NF>=6 && $3 ~ /^[0-9]+$/ {
        cur=($4=="-")?0:$4; lag=($6=="-")?($5-cur):$6;
        printf "%s,%s,%s,%s,%s,%s,%s,%s,%s\n", ts, et, $1, $2, $3, cur, $5, lag, $7 }' \
  | tee -a "$OUT" \
  | awk -F, '{t+=$8; topic=$4} END { if (NR>0) printf "   -> %s TOTAL LAG %s = %d\n", $1, topic, t }'
  sleep "$INT"
done
echo "CSV: $OUT"
