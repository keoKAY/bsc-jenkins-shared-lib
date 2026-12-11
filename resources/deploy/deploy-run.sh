#!/usr/bin/env bash
# =============================================================================
# deploy-run.sh — deploy ONE container with `docker run`, with automatic rollback.
#
#   1. pull the new image
#   2. rename the running container to <name>-previous and stop it
#   3. start the new container
#   4. health check
#        OK   -> remove <name>-previous                       (deploy done)
#        FAIL -> remove the new container, rename <name>-previous back
#                and start it again                            (rollback)
#
# Inputs (environment variables, set by vars/deployApp.groovy):
#   APP_NAME       container name                      (required)
#   IMAGE          full image reference to deploy      (required)
#   PORT           port the app listens on inside the container
#   WORK_DIR       folder with labels.txt and app.env
#   NETWORK        docker network to join (optional)
#   HOST_PORT      publish PORT on this host port (optional)
#   HEALTH_PATH, HEALTH_RETRIES, HEALTH_INTERVAL
#   SKIP_PULL      true = use a local image (practice runs without a registry)
#
# You can run it by hand to practise:
#   mkdir -p /tmp/demo && APP_NAME=demo IMAGE=nginx:alpine PORT=80 WORK_DIR=/tmp/demo bash deploy-run.sh
# =============================================================================
set -euo pipefail
source "$(dirname "$0")/lib.sh"

: "${APP_NAME:?APP_NAME is required}"
: "${IMAGE:?IMAGE is required}"
PORT="${PORT:-80}"
WORK_DIR="${WORK_DIR:-.}"
NETWORK="${NETWORK:-}"
HOST_PORT="${HOST_PORT:-}"
HEALTH_PATH="${HEALTH_PATH:-/}"
HEALTH_RETRIES="${HEALTH_RETRIES:-12}"
HEALTH_INTERVAL="${HEALTH_INTERVAL:-5}"
PREVIOUS="${APP_NAME}-previous"

touch "$WORK_DIR/labels.txt" "$WORK_DIR/app.env"

log "deploying $IMAGE as '$APP_NAME' (method: docker run)"
if [ "${SKIP_PULL:-false}" = true ]; then log "SKIP_PULL=true: using the local image"; else docker pull "$IMAGE"; fi
ensure_network "$NETWORK"

# ---- 1. move the current container out of the way (keep it for rollback)
docker rm -f "$PREVIOUS" >/dev/null 2>&1 || true
had_previous=false
if docker container inspect "$APP_NAME" >/dev/null 2>&1; then
  log "found running version: $(current_image "$APP_NAME") -> renaming to $PREVIOUS"
  docker rename "$APP_NAME" "$PREVIOUS"
  docker stop "$PREVIOUS" >/dev/null
  had_previous=true
fi

# ---- 2. start the new container
run_args=(--detach --name "$APP_NAME" --restart unless-stopped
          --label-file "$WORK_DIR/labels.txt" --env-file "$WORK_DIR/app.env")
[ -n "$NETWORK" ]   && run_args+=(--network "$NETWORK")
[ -n "$HOST_PORT" ] && run_args+=(--publish "${HOST_PORT}:${PORT}")

started=true
docker run "${run_args[@]}" "$IMAGE" >/dev/null || started=false

# ---- 3. health check, then commit or roll back
if [ "$started" = true ] && health_check "$APP_NAME" "$PORT" "$HEALTH_PATH" "$HEALTH_RETRIES" "$HEALTH_INTERVAL"; then
  log "✅ '$APP_NAME' is healthy"
  docker rm -f "$PREVIOUS" >/dev/null 2>&1 || true
  exit 0
fi

log "❌ new version failed to start or is unhealthy"
[ "$started" = true ] && show_logs "$APP_NAME"
docker rm -f "$APP_NAME" >/dev/null 2>&1 || true

if [ "$had_previous" = true ]; then
  log "↩️  rolling back to the previous version"
  docker rename "$PREVIOUS" "$APP_NAME"
  docker start "$APP_NAME" >/dev/null
  log "previous version restored: $(current_image "$APP_NAME")"
else
  log "no previous version to roll back to"
fi
fail "deployment of $IMAGE failed"
