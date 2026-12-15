#!/bin/sh
set -eu
# The official entrypoint drops to the mysql user before running init scripts.
# Prepare ownership first; this volume holds only the public authentication key.
mkdir -p /run/mysql-auth
chmod 0755 /run/mysql-auth
chown mysql:mysql /run/mysql-auth
if [ -s /var/lib/mysql/public_key.pem ]; then
  cp /var/lib/mysql/public_key.pem /run/mysql-auth/server-public-key.pem
  chmod 0444 /run/mysql-auth/server-public-key.pem
fi
exec /usr/local/bin/docker-entrypoint.sh "$@"
