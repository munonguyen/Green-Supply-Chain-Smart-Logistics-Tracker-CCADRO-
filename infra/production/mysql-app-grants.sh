#!/bin/bash
set -euo pipefail
[[ "$MYSQL_DATABASE" =~ ^[a-zA-Z0-9_]+$ && "$MYSQL_USER" =~ ^[a-zA-Z0-9_]+$ ]] || exit 1
# This init hook runs only on a fresh volume. Migrations use the separate root deployment account.
MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot <<SQL
REVOKE ALL PRIVILEGES, GRANT OPTION FROM '$MYSQL_USER'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE, EXECUTE ON \`$MYSQL_DATABASE\`.* TO '$MYSQL_USER'@'%';
SQL
