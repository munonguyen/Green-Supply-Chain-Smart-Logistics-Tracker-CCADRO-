#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/lib/dev-env.sh
partitions=${KAFKA_TOPIC_PARTITIONS:-3}
[[ $partitions =~ ^[1-9][0-9]?$ ]] || { echo 'Kafka partitions must be 1–99' >&2; exit 1; }
evidence=${CCADRO_KAFKA_PAYMENT_EVIDENCE_TOPIC:-ccadro.payment.evidence.v1}
emergency=${CCADRO_KAFKA_EMERGENCY_TOPIC:-ccadro.emergency.notifications}
status=${CCADRO_KAFKA_PAYMENT_EMAIL_STATUS_TOPIC:-ccadro.payment.email.status.v1}
contract=${CCADRO_CONTRACT_MAIL_TOPIC:-ccadro.contract.mail.v1}
business=${CCADRO_BUSINESS_EMAIL_TOPIC:-ccadro.business.email.v1}
topics=("$evidence" "$emergency" "$status" "$contract" "$business"
  "${CCADRO_KAFKA_PAYMENT_EVIDENCE_DLQ_TOPIC:-ccadro.payment.evidence.dlq}" "$emergency.DLT" "$status.DLT" "$contract.DLT" "$business.DLT")
for topic in "${topics[@]}"; do
  [[ $topic =~ ^[A-Za-z0-9._-]{1,249}$ && $topic != . && $topic != .. ]] || { echo 'Invalid Kafka topic name' >&2; exit 1; }
done
# Internal listener works even when the host port is customized. Existing topics are not resized.
docker compose --env-file "$TASK_ENV_FILE" exec -T -e KAFKA_HEAP_OPTS='-Xms32m -Xmx128m' kafka \
  /bin/sh -ec '
    partitions=$1; shift
    config=$(mktemp); listing=$(mktemp)
    trap "rm -f \"$config\" \"$listing\"" EXIT
    printf "request.timeout.ms=3000\ndefault.api.timeout.ms=5000\n" > "$config"
    ready=false
    for attempt in $(seq 1 30); do
      if /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:29092 --command-config "$config" --list > "$listing" 2>/dev/null; then ready=true; break; fi
      sleep 2
    done
    $ready || { echo "Kafka metadata not ready" >&2; exit 1; }
    for topic do
      if ! grep -Fxq "$topic" "$listing"; then
        /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:29092 --command-config "$config" --create --if-not-exists --topic "$topic" --partitions "$partitions" --replication-factor 1
      fi
    done
    echo "Kafka topics ready; existing partition counts preserved."
  ' sh "$partitions" "${topics[@]}"
