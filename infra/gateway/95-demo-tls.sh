#!/bin/sh
set -eu
# Lab only: production uses operator-provisioned TLS files and must leave this disabled.
if [ "${GATEWAY_DEMO_TLS:-false}" = true ]; then
  openssl req -x509 -newkey rsa:2048 -sha256 -nodes -days 2 \
    -subj '/CN=localhost' -addext 'subjectAltName=DNS:localhost,IP:127.0.0.1' \
    -keyout "$SSL_CERT_KEY_FILE" -out "$SSL_CERT_FILE" >/dev/null 2>&1
fi
