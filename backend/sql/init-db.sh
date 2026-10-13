#!/bin/bash
set -euo pipefail
# Only runs automatically for a fresh Docker MySQL data volume.
export MYSQL_PWD="${MYSQL_ROOT_PASSWORD}"
mysql -u root reggie < /docker-entrypoint-initdb.d/sql/reggie.sql
mysql -u root reggie < /docker-entrypoint-initdb.d/sql/migrations/V2__security_wallet.sql
unset MYSQL_PWD
echo "Baseline and V2 migration imported."
