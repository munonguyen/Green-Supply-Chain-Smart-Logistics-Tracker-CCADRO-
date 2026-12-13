#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
PROJECT_ROOT=$PWD
source scripts/lib/dev-env.sh
source scripts/chat-env.sh
export SERVER_ADDRESS=${SERVER_ADDRESS:-127.0.0.1}
export EUREKA_CLIENT_ENABLED=${EUREKA_CLIENT_ENABLED:-true}
export EUREKA_SERVER_URL=${EUREKA_SERVER_URL:-http://127.0.0.1:${EUREKA_PORT:-8761}/eureka/}
export SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=${SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE:-4}
export SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE=${SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE:-1}
read -r -a JAVA_OPTIONS <<< "${CCADRO_JAVA_OPTS:--Xms64m -Xmx256m -XX:+UseSerialGC -XX:ActiveProcessorCount=2}"
SERVICES=("identity-service:${IDENTITY_PORT:-8080}" "asset-service:${ASSET_PORT:-8081}" "shipment-service:${SHIPMENT_PORT:-8082}" "routing-service:${ROUTING_PORT:-8083}" "tracking-service:${TRACKING_PORT:-8084}" "carbon-service:${CARBON_PORT:-8085}" "incident-service:${INCIDENT_PORT:-8086}" "notification-service:${NOTIFICATION_PORT:-8087}" "payment-service:${PAYMENT_PORT:-8088}" "hub-shipper-service:${HUB_SHIPPER_PORT:-8089}" "chat-service:${CHAT_PORT:-8090}" "api-gateway:${GATEWAY_PORT:-8888}")
[[ "${EUREKA_START_LOCAL:-true}" != true ]] || SERVICES=("eureka-server:${EUREKA_PORT:-8761}" "${SERVICES[@]}")
# Resolve local URLs from explicit ports unless an external upstream was supplied.
for item in "${SERVICES[@]}"; do
  svc=${item%%:*}; port=${item##*:}; var=${svc^^}; var=${var//-/_}_URL
  [[ -n "${!var:-}" ]] || export "$var=http://127.0.0.1:$port"
done
for item in "${SERVICES[@]}"; do
  svc=${item%%:*}; port=${item##*:}; base=${svc%-service}; key=${base^^}; key=${key//-/_}
  for var in "SERVICES_${key}_URL" "APP_SERVICES_${key}_URL"; do
    [[ -n "${!var:-}" ]] || export "$var=http://127.0.0.1:$port"
  done
done
export SPRING_KAFKA_BOOTSTRAP_SERVERS=${SPRING_KAFKA_BOOTSTRAP_SERVERS:-127.0.0.1:${KAFKA_PORT:-9092}}
export CCADRO_NOTIFICATION_SERVICE_URL=${CCADRO_NOTIFICATION_SERVICE_URL:-${NOTIFICATION_SERVICE_URL:-http://127.0.0.1:${NOTIFICATION_PORT:-8087}}}
export API_GATEWAY_URL=${API_GATEWAY_URL:-http://127.0.0.1:${GATEWAY_PORT:-8888}}
export CHAT_SOCKET_URL=${CHAT_SOCKET_URL:-ws://127.0.0.1:${CHAT_SOCKET_PORT:-8091}}
export CHAT_SOCKET_HTTP_URL=${CHAT_SOCKET_HTTP_URL:-http://127.0.0.1:${CHAT_SOCKET_PORT:-8091}}
# Preflight every port before starting anything.
declare -A requested_ports=()
# An occupied unrelated port is an error.
for item in "${SERVICES[@]}" "frontend:${FRONTEND_PORT:-5173}" "chat-socket:${CHAT_SOCKET_PORT:-8091}" "gateway-management:${CCADRO_GATEWAY_MANAGEMENT_PORT:-9888}"; do
  svc=${item%%:*}; port=${item##*:}; owner=$svc
  [[ $svc != chat-socket ]] || owner=chat-service
  [[ $svc != gateway-management ]] || owner=api-gateway
  [[ -z "${requested_ports[$port]:-}" ]] || { echo "Duplicate configured port $port" >&2; exit 1; }
  requested_ports[$port]=$svc
  if python3 scripts/dev-process.py status "$owner"; then
    # Socket and management listeners share the owning service, but have their own port.
    if [[ $svc == "$owner" ]]; then python3 scripts/dev-process.py port-matches "$owner" "$port";fi
  else
    python3 scripts/dev-process.py port-free "$port" || { echo "Port $port is occupied; refusing to adopt or stop its process." >&2; exit 1; }
  fi
done
for item in "${SERVICES[@]}"; do
  svc=${item%%:*}
  [[ -f backend/$svc/target/$svc-0.1.0-SNAPSHOT.jar ]] || { echo "Missing $svc JAR. Run make setup after checkout." >&2; exit 1; }
done
[[ -d frontend/node_modules ]] || { echo 'Run make setup to install frontend dependencies.' >&2; exit 1; }
docker compose --env-file "$TASK_ENV_FILE" up -d --wait --wait-timeout 180
bash scripts/kafka-topics.sh
started=()
cleanup_failed_start() {
  for svc in "${started[@]}"; do python3 scripts/dev-process.py stop "$svc"; done
}
trap cleanup_failed_start ERR
for item in "${SERVICES[@]}"; do
  svc=${item%%:*}; port=${item##*:}
  if ! python3 scripts/dev-process.py status "$svc"; then
    SERVER_PORT=$port python3 scripts/dev-process.py start "$svc" "$PROJECT_ROOT" java "${JAVA_OPTIONS[@]}" -jar "$PROJECT_ROOT/backend/$svc/target/$svc-0.1.0-SNAPSHOT.jar"
    started+=("$svc")
  fi
  health="http://127.0.0.1:$port/readyz"
  [[ $svc != eureka-server ]] || health="http://127.0.0.1:$port/actuator/health"
  [[ $svc != api-gateway ]] || health="http://127.0.0.1:${CCADRO_GATEWAY_MANAGEMENT_PORT:-9888}/actuator/health/readiness"
  ready=false
  for ((attempt=0;attempt<${CCADRO_START_ATTEMPTS:-90};attempt++)); do
    python3 scripts/dev-process.py status "$svc" || break
    if curl --max-time 2 -fsS "$health" 2>/dev/null | python3 -c 'import json,sys;sys.exit(json.load(sys.stdin).get("status")!="UP")' 2>/dev/null; then ready=true;break;fi
    python3 scripts/dev-process.py status "$svc" || break
    sleep 1
  done
  [[ $ready == true ]] || { echo "$svc failed readiness; inspect logs/$svc.log" >&2; false; }
  echo "$svc ready on $port"
done
if ! python3 scripts/dev-process.py status frontend; then
  SERVER_PORT=${FRONTEND_PORT:-5173} python3 scripts/dev-process.py start frontend "$PROJECT_ROOT/frontend" npm run dev -- --host "${FRONTEND_HOST:-127.0.0.1}" --port "${FRONTEND_PORT:-5173}" --strictPort
  started+=(frontend)
fi
ready=false
for ((attempt=0;attempt<30;attempt++)); do
  if curl --max-time 2 -fsS "http://127.0.0.1:${FRONTEND_PORT:-5173}/" >/dev/null;then ready=true;break;fi
  sleep 1
done
[[ $ready == true ]] || { echo 'Frontend readiness failed' >&2; false; }
trap - ERR
echo "Ready: frontend http://localhost:${FRONTEND_PORT:-5173}; Gateway $API_GATEWAY_URL. Run make smoke."
