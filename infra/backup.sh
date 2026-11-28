#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"
DEST="${1:-${BACKUP_DIR:-../backups}}"
KEEP_DAYS="${BACKUP_KEEP_DAYS:-30}"
STAMP="$(date +%Y%m%d-%H%M%S)"
mkdir -p "$DEST"

if [ -f .env ]; then
  set -a; . ./.env; set +a
fi
DB="${POSTGRES_DB:-ainnovaq}"
USER_DB="${POSTGRES_USER:-ainnovaq}"

echo "[$(date -Iseconds)] Respaldo $STAMP en $DEST"

docker compose exec -T postgres pg_dump -U "$USER_DB" -d "$DB" --format=custom --no-owner \
  > "$DEST/ainnovaq-db-$STAMP.dump"

if [ -d ../storage ]; then
  tar --force-local -C .. -czf "$DEST/ainnovaq-storage-$STAMP.tar.gz" storage
fi

find "$DEST" -maxdepth 1 -name 'ainnovaq-*' -type f -mtime +"$KEEP_DAYS" -print -delete

ls -lh "$DEST"/ainnovaq-*-"$STAMP".*
echo "[$(date -Iseconds)] Respaldo terminado"
