#!/bin/bash
# Chat shares the MySQL DB_* settings loaded by dev-start, like the other services.
export CHAT_SERVICE_URL="${CHAT_SERVICE_URL:-http://127.0.0.1:${CHAT_PORT:-8090}}"
export CHAT_SOCKET_URL="${CHAT_SOCKET_URL:-ws://127.0.0.1:${CHAT_SOCKET_PORT:-8091}}"
export CHAT_SOCKET_HTTP_URL="${CHAT_SOCKET_HTTP_URL:-http://127.0.0.1:${CHAT_SOCKET_PORT:-8091}}"
