#!/bin/bash
set -eu
# Literal quoting is safe with NO_BACKSLASH_ESCAPES, including manually chosen passwords.
sql_quote() { local value="${1//\'/\'\'}"; printf "'%s'" "$value"; }
MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=socket -uroot <<SQL
SET SESSION sql_mode='NO_BACKSLASH_ESCAPES';
CREATE DATABASE verdant_identity CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE verdant_logistics CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE verdant_carbon CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'verdant_identity'@'%' IDENTIFIED BY $(sql_quote "$IDENTITY_DB_PASSWORD");
CREATE USER 'verdant_logistics'@'%' IDENTIFIED BY $(sql_quote "$LOGISTICS_DB_PASSWORD");
CREATE USER 'verdant_carbon'@'%' IDENTIFIED BY $(sql_quote "$CARBON_DB_PASSWORD");
GRANT ALL ON verdant_identity.* TO 'verdant_identity'@'%';
GRANT ALL ON verdant_logistics.* TO 'verdant_logistics'@'%';
GRANT ALL ON verdant_carbon.* TO 'verdant_carbon'@'%';
SQL
