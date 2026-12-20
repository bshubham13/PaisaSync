#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-$ROOT_DIR/backups}"
ENV_FILE="${ENV_FILE:-$ROOT_DIR/.env}"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Error: $ENV_FILE not found." >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
source "$ENV_FILE"
set +a

: "${MYSQL_DATABASE:=paisasync}"
: "${MYSQL_USER:?MYSQL_USER must be set in .env}"
: "${MYSQL_PASSWORD:?MYSQL_PASSWORD must be set in .env}"

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"

TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="$BACKUP_DIR/${MYSQL_DATABASE}-${TIMESTAMP}.sql.gz"

docker compose -f "$ROOT_DIR/docker-compose.yml" exec -T \
  -e MYSQL_PWD="$MYSQL_PASSWORD" \
  mysql mysqldump \
  -u "$MYSQL_USER" \
  --single-transaction \
  --routines \
  --triggers \
  --no-tablespaces \
  "$MYSQL_DATABASE" | gzip -9 > "$OUT_FILE"

chmod 600 "$OUT_FILE"
echo "Backup written to $OUT_FILE"
