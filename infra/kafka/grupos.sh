#!/usr/bin/env bash
# Asignación real de particiones a miembros de cada grupo (CONSUMER-ID / HOST / CLIENT-ID) y lag.
set -euo pipefail
for g in mesatech-solicitudes-atencion mesatech-solicitudes-seguimiento mesatech-solicitudes-revision-prioridad; do
  echo "=== $g  ($(date -u +%Y-%m-%dT%H:%M:%SZ))"
  docker exec mesatech-kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka:29092 --describe --group "$g" || true
  docker exec mesatech-kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka:29092 --describe --group "$g" --members --verbose || true
done
