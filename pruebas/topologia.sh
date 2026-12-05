#!/usr/bin/env bash
set -euo pipefail
BROKER=${KAFKA_BOOTSTRAP_SERVERS:-172.31.19.98:9092}
for topic in mesatech.solicitudes.creadas mesatech.solicitudes.estados mesatech.catalogo.prioridades; do
  sudo docker exec mesatech-kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server "$BROKER" --create --if-not-exists --topic "$topic" --partitions 3 --replication-factor 1
  sudo docker exec mesatech-kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server "$BROKER" --describe --topic "$topic"
done
for grupo in mesatech-creadas-ep3 mesatech-estados-ep3 mesatech-prioridades-ep3; do
  sudo docker exec mesatech-kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server "$BROKER" --group "$grupo" --describe --members --verbose
done
