#!/usr/bin/env bash
# Describe los tópicos (líderes y particiones) y lista los consumer groups.
set -euo pipefail
K="docker exec mesatech-kafka /opt/kafka/bin"
$K/kafka-topics.sh --bootstrap-server kafka:29092 --list
echo; $K/kafka-topics.sh --bootstrap-server kafka:29092 --describe --topic mesatech.solicitud.creada
$K/kafka-topics.sh --bootstrap-server kafka:29092 --describe --topic mesatech.solicitud.estado-cambiado
$K/kafka-topics.sh --bootstrap-server kafka:29092 --describe --topic mesatech.prioridad.nombre-cambiado
$K/kafka-topics.sh --bootstrap-server kafka:29092 --describe --topic mesatech.eventos.rechazados
echo; $K/kafka-consumer-groups.sh --bootstrap-server kafka:29092 --list
