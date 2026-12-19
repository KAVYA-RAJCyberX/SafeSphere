#!/usr/bin/env bash
set -euo pipefail

ACTION="${1:-health}"
COMPOSE_FILE="${COMPOSE_FILE:-infrastructure/docker/docker-compose.demo.yml}"
ENV_FILE="${ENV_FILE:-infrastructure/docker/.env}"
BACKUP_DIR="${BACKUP_DIR:-backups}"
PURGE_DATA="${PURGE_DATA:-false}"

require_docker() {
  command -v docker >/dev/null 2>&1 || { echo "Docker is required. Please install Docker Engine + Compose v2." >&2; exit 1; }
}

case "$ACTION" in
  install)
    require_docker
    if [[ ! -f "$ENV_FILE" ]]; then
      cp installer/common/env_template.env "$ENV_FILE"
      echo "Created $ENV_FILE from template. Update secrets and activation code before production use."
    fi
    docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" up -d --build
    ;;
  start)
    require_docker
    docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" up -d
    ;;
  stop)
    require_docker
    docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" stop
    ;;
  restart)
    require_docker
    docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" restart
    ;;
  update)
    require_docker
    echo "Preserving configuration and persistent volumes during update..."
    docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" up -d --build
    ;;
  uninstall)
    require_docker
    if [[ "$PURGE_DATA" == "true" ]]; then
      docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" down -v
    else
      echo "Removing containers while preserving all persistent customer data..."
      docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" down
    fi
    ;;
  health)
    require_docker
    docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" ps
    curl -fsS http://localhost:8081/api/v1/health || echo "Backend health check unreachable"
    ;;
  backup)
    require_docker
    mkdir -p "$BACKUP_DIR"
    STAMP="$(date +%Y%m%d-%H%M%S)"
    docker exec safesphere-postgres pg_dump -U "${POSTGRES_USER:-safesphere_dev}" "${POSTGRES_DB:-safesphere}" > "$BACKUP_DIR/safesphere-db-$STAMP.sql"
    echo "Backup saved to $BACKUP_DIR/safesphere-db-$STAMP.sql"
    ;;
  restore)
    echo "Pass the exact SQL backup file explicitly to restore safely." >&2
    exit 1
    ;;
  logs)
    require_docker
    docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" logs --tail=100
    ;;
  *)
    echo "Usage: $0 {install|start|stop|restart|update|uninstall|health|backup|restore|logs}" >&2
    exit 1
    ;;
esac
