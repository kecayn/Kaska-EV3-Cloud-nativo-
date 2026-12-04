#!/usr/bin/env bash
# Muestra los eventos enviados al tópico de rechazos con sus headers (campo y motivo).
docker exec mesatech-kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server kafka:29092 \
  --topic mesatech.eventos.rechazados --from-beginning --timeout-ms 8000 \
  --property print.key=true --property print.headers=true --property print.partition=true --property print.offset=true
