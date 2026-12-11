#!/usr/bin/env bash
# =============================================================================
# lib.sh — helpers shared by deploy-run.sh and deploy-compose.sh
#
# All `docker` commands talk to whatever DOCKER_HOST points at. In Jenkins,
# vars/withRemoteDocker.groovy sets DOCKER_HOST=ssh://user@worker, so these
# commands run against the REMOTE Docker worker without copying any file there.
# =============================================================================

log()  { echo "[deploy] $*"; }
fail() { echo "[deploy] ERROR: $*" >&2; exit 1; }

# Make sure the shared network exists (Traefik must be on the same network
# to reach the container).
ensure_network() {
  local network="$1"
  [ -z "$network" ] && return 0
  if ! docker network inspect "$network" >/dev/null 2>&1; then
    log "network '$network' not found, creating it"
    docker network create "$network" >/dev/null
  fi
}

# Image the container is currently running, or empty when there is none.
current_image() {
  docker container inspect -f '{{.Config.Image}}' "$1" 2>/dev/null || true
}

# health_check <container> <port> <path> <retries> <interval-seconds>
#
# Healthy means:
#   1. the container is still running (it did not crash on start), and
#   2. if the image defines a HEALTHCHECK  -> Docker reports "healthy"
#      otherwise                           -> an HTTP request answers with a
#                                             status below 500
#
# The HTTP request is sent from a throw-away curl container that shares the
# app container's network namespace (--network container:<name>), so it
# works without published ports, DNS or Traefik.
health_check() {
  local name="$1" port="$2" path="$3" retries="$4" interval="$5"
  local i state health code

  for i in $(seq 1 "$retries"); do
    state=$(docker container inspect -f '{{.State.Status}}' "$name" 2>/dev/null || echo "missing")
    if [ "$state" != "running" ]; then
      log "attempt $i/$retries: container is '$state'"
      [ "$state" = "exited" ] || [ "$state" = "dead" ] || [ "$state" = "missing" ] && return 1
      # crash loop: Docker keeps restarting it (restart policy) -> give up early
      [ "$(docker container inspect -f '{{.RestartCount}}' "$name" 2>/dev/null || echo 0)" -ge 3 ] && return 1
    else
      health=$(docker container inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{end}}' "$name")
      if [ -n "$health" ]; then
        log "attempt $i/$retries: Docker HEALTHCHECK says '$health'"
        [ "$health" = "healthy" ] && return 0
      else
        code=$(docker run --rm --network "container:$name" curlimages/curl:latest \
                 -s -o /dev/null -m 5 -w '%{http_code}' "http://127.0.0.1:${port}${path}" 2>/dev/null || true)
        code=${code:-000}
        log "attempt $i/$retries: GET http://127.0.0.1:${port}${path} -> HTTP $code"
        if [ "$code" -ge 200 ] 2>/dev/null && [ "$code" -lt 500 ]; then
          return 0
        fi
      fi
    fi
    sleep "$interval"
  done
  return 1
}

# Print the last log lines of a container: the most useful thing to see
# when a deployment fails.
show_logs() {
  log "---- last 50 log lines of $1 ----"
  docker logs --tail 50 "$1" 2>&1 || true
  log "---------------------------------"
}
