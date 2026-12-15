#!/bin/sh
set -eu
# Passwords are hex from init-config.py; identifiers are fixed/validated there.
: "${MYSQL_DATABASE:?}" "${APP_DB_PASSWORD:?}" "${MIGRATION_DB_PASSWORD:?}" "${BACKUP_DB_PASSWORD:?}"
MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot <<EOSQL
CREATE USER 'verdant_app'@'%' IDENTIFIED BY '${APP_DB_PASSWORD}';
GRANT SELECT, INSERT, UPDATE, DELETE, EXECUTE ON \`${MYSQL_DATABASE}\`.* TO 'verdant_app'@'%';
CREATE USER 'verdant_migrate'@'%' IDENTIFIED BY '${MIGRATION_DB_PASSWORD}';
GRANT ALL PRIVILEGES ON \`${MYSQL_DATABASE}\`.* TO 'verdant_migrate'@'%';
CREATE USER 'verdant_backup'@'localhost' IDENTIFIED BY '${BACKUP_DB_PASSWORD}';
GRANT SELECT, SHOW VIEW, TRIGGER, EVENT ON \`${MYSQL_DATABASE}\`.* TO 'verdant_backup'@'localhost';
GRANT SHOW_ROUTINE ON *.* TO 'verdant_backup'@'localhost';
EOSQL
