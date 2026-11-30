#!/usr/bin/env bash
# Boots a built image against a real MySQL and checks that it is healthy and serves the UI.
# Catches what tests on the test classpath cannot: missing runtime dependencies,
# Flyway/config failures and Dockerfile/entrypoint problems.
# Usage: smoke-test-image.sh <image>
set -euo pipefail

IMAGE="$1"
TIMEOUT_SECONDS="${SMOKE_TIMEOUT_SECONDS:-120}"
PORT="${SMOKE_PORT:-8080}"
APP=asm-smoke-app
DATA_DIR="$(mktemp -d)"

export MYSQL_ROOT_PASSWORD=smoke MYSQL_DB_NAME=asm MYSQL_USER=asm MYSQL_PASSWORD=smoke STORAGE_PATH="$DATA_DIR"
COMPOSE=(docker compose -p asm-smoke -f docker-compose.yml)

cleanup() {
  docker rm -f "$APP" >/dev/null 2>&1 || true
  "${COMPOSE[@]}" down -v >/dev/null 2>&1 || true
  rm -rf "$DATA_DIR" 2>/dev/null || true
}
trap cleanup EXIT

fail() {
  echo "::error::$1"
  docker logs --tail 300 "$APP" || true
  exit 1
}

"${COMPOSE[@]}" up -d --wait db

docker run -d --name "$APP" --init --network host \
  -v "$DATA_DIR:/home/steam/armaservermanager" \
  -e SPRING_DATASOURCE_URL="jdbc:mysql://127.0.0.1:3306/$MYSQL_DB_NAME" \
  -e SPRING_DATASOURCE_USERNAME="$MYSQL_USER" \
  -e SPRING_DATASOURCE_PASSWORD="$MYSQL_PASSWORD" \
  -e STEAM_API_KEY=smoke-test \
  -e AUTH_PASSWORD=smoke-test \
  -e SERVER_PORT="$PORT" \
  "$IMAGE" >/dev/null

deadline=$((SECONDS + TIMEOUT_SECONDS))
until curl -fs -o /dev/null "http://127.0.0.1:$PORT/actuator/health"; do
  [ "$(docker inspect -f '{{.State.Running}}' "$APP")" = true ] || fail "Container exited during startup"
  [ "$SECONDS" -lt "$deadline" ] || fail "App was not healthy within ${TIMEOUT_SECONDS}s"
  sleep 2
done

curl -fs -o /dev/null "http://127.0.0.1:$PORT/" || fail "App is healthy but does not serve the UI at /"

# Runs the image's own HEALTHCHECK command once, instead of waiting for Docker's first interval
healthcheck=$(docker inspect -f '{{index .Config.Healthcheck.Test 1}}' "$APP")
docker exec "$APP" sh -c "$healthcheck" || fail "The image's HEALTHCHECK command fails on a healthy app"

# Startup runners execute after the web server is up; give them a moment to fail
sleep 5
[ "$(docker inspect -f '{{.State.Running}}' "$APP")" = true ] || fail "Container exited after startup"

echo "Smoke test passed: $IMAGE healthy and serving / after $((SECONDS))s"
