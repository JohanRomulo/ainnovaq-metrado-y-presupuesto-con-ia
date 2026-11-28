#!/bin/bash
set -euo pipefail

ROOT=/opt/ainnovaq
APP="$ROOT/app"

if [ "$1" = ai ]; then
  install -d -m 777 "$ROOT/ai-feedback"
  docker build -q -t ainnovaq-ai-service "$APP/ai-service"
  docker rm -f ainnovaq-ai-service-1 2>/dev/null || true
  docker run -d --name ainnovaq-ai-service-1 --restart unless-stopped -p 8000:8000 \
    -e CORRECTIONS_PATH=/app/data/corrections.csv -v "$ROOT/ai-feedback:/app/data" ainnovaq-ai-service
  docker ps --format '{{.Names}} {{.Status}}'
  exit 0
fi

AI_ADDRESS="$2"
BUCKET="$3"
ENV_FILE="$ROOT/env"

if [ ! -f "$ENV_FILE" ]; then
  umask 077
  cat > "$ENV_FILE" <<EOF
POSTGRES_DB=ainnovaq
POSTGRES_USER=ainnovaq
POSTGRES_PASSWORD=$(openssl rand -hex 24)
SPRING_PROFILES_ACTIVE=prod
ADMIN_EMAIL=admin@ainnovaq.local
ADMIN_PASSWORD=$(openssl rand -hex 12)
JWT_SECRET=$(openssl rand -hex 32)
SECURE_COOKIES=true
AI_SERVICE_URL=http://$AI_ADDRESS:8000
EOF
  umask 022
fi

install -d -m 777 "$APP/storage"

compose() {
  docker compose --env-file "$ENV_FILE" -f "$APP/infra/docker-compose.yml" -f "$APP/infra/aws/docker-compose.aws.yml" "$@"
}

if [ ! -f /swapfile ]; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile >/dev/null && swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi
compose stop backend frontend || true
compose build backend frontend
compose up -d postgres backend frontend

for _ in $(seq 1 60); do
  [ "$(docker inspect -f '{{.State.Health.Status}}' ainnovaq-backend-1)" = healthy ] && break
  sleep 5
done

MARKER="$ROOT/config-loaded"
if [ ! -f "$MARKER" ] && aws s3 cp "s3://$BUCKET/seed/config.sql" "$ROOT/config.sql"; then
  docker exec -i ainnovaq-postgres-1 sh -c 'psql -v ON_ERROR_STOP=1 -q -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < "$ROOT/config.sql"
  touch "$MARKER"
  echo "Configuration loaded"
fi

docker ps --format '{{.Names}} {{.Status}}'
