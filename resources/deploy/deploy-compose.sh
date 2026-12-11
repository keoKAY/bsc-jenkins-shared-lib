#!/usr/bin/env bash
# =============================================================================
# deploy-compose.sh — deploy with `docker compose`, with automatic rollback.
#
# The compose file never hard-codes the image; it says `image: ${IMAGE}`.
# That makes rollback simple: run the SAME file again with the OLD image.
#
#   1. remember which image the container runs now (PREVIOUS_IMAGE)
#   2. IMAGE=<new> docker compose up -d
#   3. health check
#        OK   -> done
#        FAIL -> IMAGE=<PREVIOUS_IMAGE> docker compose up -d   (rollback)
#
# Inputs (environment variables, set by vars/deployApp.groovy):
#   APP_NAME       compose project name AND container name   (required)
#   IMAGE          full image reference to deploy            (required)
#   COMPOSE_FILE   path to the compose file                  (required)
#   PORT, NETWORK, HEALTH_PATH, HEALTH_RETRIES, HEALTH_INTERVAL
#   SKIP_PULL      true = use a local image (practice runs without a registry)
#
# Requirement for your own compose file: the service must use `image: ${IMAGE}`
# and `container_name: ${APP_NAME}` so the health check can find it.
# =============================================================================
set -euo pipefail
source "$(dirname "$0")/lib.sh"

: "${APP_NAME:?APP_NAME is required}"
: "${IMAGE:?IMAGE is required}"
: "${COMPOSE_FILE:?COMPOSE_FILE is required}"
PORT="${PORT:-80}"
NETWORK="${NETWORK:-}"
HEALTH_PATH="${HEALTH_PATH:-/}"
HEALTH_RETRIES="${HEALTH_RETRIES:-12}"
HEALTH_INTERVAL="${HEALTH_INTERVAL:-5}"

compose() { docker compose --project-name "$APP_NAME" --file "$COMPOSE_FILE" "$@"; }
export APP_NAME

log "deploying $IMAGE as '$APP_NAME' (method: docker compose)"
ensure_network "$NETWORK"

PREVIOUS_IMAGE="$(current_image "$APP_NAME")"
[ -n "$PREVIOUS_IMAGE" ] && log "currently running: $PREVIOUS_IMAGE"

export IMAGE
if [ "${SKIP_PULL:-false}" = true ]; then log "SKIP_PULL=true: using the local image"; else compose pull; fi
if compose up --detach --remove-orphans && \
   health_check "$APP_NAME" "$PORT" "$HEALTH_PATH" "$HEALTH_RETRIES" "$HEALTH_INTERVAL"; then
  log "✅ '$APP_NAME' is healthy"
  exit 0
fi

log "❌ new version failed to start or is unhealthy"
show_logs "$APP_NAME"

if [ -n "$PREVIOUS_IMAGE" ] && [ "$PREVIOUS_IMAGE" != "$IMAGE" ]; then
  log "↩️  rolling back to $PREVIOUS_IMAGE"
  IMAGE="$PREVIOUS_IMAGE" compose up --detach --remove-orphans
  log "previous version restored"
else
  log "no previous version to roll back to; stopping the broken one"
  compose down || true
fi
fail "deployment of $IMAGE failed"
