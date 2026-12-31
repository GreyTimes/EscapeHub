#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)"
ROOT="$(cd -- "$SCRIPT_DIR/.." && pwd -P)"
FRONTEND_DIR="$ROOT/frontend"
ENV_FILE="$ROOT/.env"

STATE_BASE="${XDG_STATE_HOME:-$HOME/.local/state}/escapehub/dev"
ROOT_KEY="$(printf '%s' "$ROOT" | sha256sum | awk '{print $1}')"
STATE_DIR="$STATE_BASE/$ROOT_KEY"
LOG_DIR="$STATE_DIR/logs"

BACKEND_URL="http://localhost:8080/api/v1/health"
FRONTEND_URL="http://localhost:5173/"

BACKEND_OUT="$LOG_DIR/backend.stdout.log"
BACKEND_ERR="$LOG_DIR/backend.stderr.log"
FRONTEND_OUT="$LOG_DIR/frontend.stdout.log"
FRONTEND_ERR="$LOG_DIR/frontend.stderr.log"

fail() {
    echo
    echo "STARTUP FAILED: $1" >&2
    echo "Run ./scripts/stop-dev.sh to clean up any services already started."
    exit 1
}

info() {
    echo -e "\n\033[36m$1\033[0m"
}

success() {
    echo -e "\033[32m$1\033[0m"
}

show_log_tail() {
    local file="$1"

    if [[ -f "$file" ]]; then
        echo
        echo "Last log entries from $file:"
        tail -n 50 "$file"
    fi
}

process_group_exists() {
    kill -0 -- "-$1" 2>/dev/null
}

wait_for_postgres() {
    local container_id="$1"
    local deadline=$((SECONDS + 90))

    info "Waiting for PostgreSQL health check..."

    while (( SECONDS < deadline )); do
        local health

        health="$(docker inspect \
            --format '{{.State.Health.Status}}' \
            "$container_id" 2>/dev/null || true)"

        if [[ "$health" == "healthy" ]]; then
            success "PostgreSQL is ready."
            return 0
        fi

        if [[ "$health" == "unhealthy" ]]; then
            return 1
        fi

        sleep 2
    done

    return 1
}

wait_for_http() {
    local url="$1"
    local pid="$2"
    local service="$3"
    local timeout="$4"
    local deadline=$((SECONDS + timeout))

    info "Waiting for $service..."

    while (( SECONDS < deadline )); do
        if ! process_group_exists "$pid"; then
            echo "$service process exited before becoming ready."
            return 1
        fi

        if curl -fsS --max-time 3 "$url" >/dev/null 2>&1; then
            success "$service is ready."
            return 0
        fi

        sleep 2
    done

    echo "$service did not become ready within $timeout seconds."
    return 1
}

echo
echo "======================================"
echo "          ESCAPEHUB STARTUP"
echo "======================================"

# Check required tools.
for command in docker java node npm ss curl setsid sha256sum ps readlink; do
    command -v "$command" >/dev/null 2>&1 ||
        fail "Required command '$command' was not found."
done

docker compose version >/dev/null 2>&1 ||
    fail "Docker Compose is unavailable."

# Check project configuration.
[[ -f "$ENV_FILE" ]] ||
    fail "Root .env is missing. Copy .env.example to .env first."

[[ -x "$ROOT/gradlew" ]] ||
    fail "Linux Gradle wrapper ./gradlew is missing or not executable."

[[ -f "$FRONTEND_DIR/package.json" ]] ||
    fail "Frontend package.json was not found."

grep -Eq '^[[:space:]]*VITE_API_BASE_URL[[:space:]]*=' "$ENV_FILE" ||
    fail "VITE_API_BASE_URL is missing from the root .env file."

# Export the project environment for Gradle and Vite.
set -a
# shellcheck disable=SC1090
source "$ENV_FILE"
set +a

# Prevent duplicate application instances.
mkdir -p "$STATE_DIR" "$LOG_DIR"

if [[ -f "$STATE_DIR/root" ]]; then
    previous_root="$(cat "$STATE_DIR/root")"

    [[ "$previous_root" == "$ROOT" ]] ||
        fail "Existing launcher state belongs to another project directory."
fi

for service in backend frontend; do
    pid_file="$STATE_DIR/$service.pid"

    if [[ -s "$pid_file" ]]; then
        old_pid="$(cat "$pid_file")"

        if [[ "$old_pid" =~ ^[0-9]+$ ]] &&
           process_group_exists "$old_pid"; then
            fail "EscapeHub $service appears to be running already. Run stop-dev.sh first."
        fi

        rm -f "$pid_file"
    fi
done

if [[ -f "$STATE_DIR/postgres.started" ]] &&
   [[ "$(cat "$STATE_DIR/postgres.started")" == "true" ]]; then
    fail "Previous launcher state exists. Run stop-dev.sh before starting again."
fi

printf '%s\n' "$ROOT" > "$STATE_DIR/root"

# Check application ports.
for port in 8080 5173; do
    if ss -H -ltn "sport = :$port" | grep -q .; then
        fail "Port $port is already occupied."
    fi
done

# Validate Docker Compose configuration.
info "Checking Docker Compose configuration..."

if ! (cd "$ROOT" && docker compose config --quiet); then
    fail "Docker Compose configuration is invalid."
fi

# Install frontend dependencies if necessary.
if [[ ! -d "$FRONTEND_DIR/node_modules" ]]; then
    info "Installing frontend dependencies..."

    if [[ -f "$FRONTEND_DIR/package-lock.json" ]]; then
        (cd "$FRONTEND_DIR" && npm ci) ||
            fail "Frontend dependency installation failed."
    else
        (cd "$FRONTEND_DIR" && npm install) ||
            fail "Frontend dependency installation failed."
    fi
fi

# Determine whether PostgreSQL was already running.
postgres_was_running=false

existing_containers="$(
    cd "$ROOT" &&
    docker compose ps --status running -q postgres
)"

if [[ -n "$existing_containers" ]]; then
    postgres_was_running=true
fi

# Remember PostgreSQL ownership before starting it.
if [[ "$postgres_was_running" == "true" ]]; then
    echo false > "$STATE_DIR/postgres.started"
else
    echo true > "$STATE_DIR/postgres.started"
fi

# Start PostgreSQL.
info "Starting PostgreSQL..."

(cd "$ROOT" && docker compose up -d postgres) ||
    fail "Failed to start PostgreSQL through Docker Compose."

container_id="$(
    cd "$ROOT" &&
    docker compose ps -q postgres
)"

container_id="$(echo "$container_id" | head -n 1)"

[[ -n "$container_id" ]] ||
    fail "PostgreSQL container ID could not be determined."

wait_for_postgres "$container_id" ||
    fail "PostgreSQL did not become healthy."

# Start Spring Boot backend in its own process group.
info "Starting Spring Boot backend..."

rm -f "$BACKEND_OUT" "$BACKEND_ERR"

(
    cd "$ROOT"
    exec setsid ./gradlew --no-daemon bootRun \
        --args=--spring.profiles.active=dev
) > "$BACKEND_OUT" 2> "$BACKEND_ERR" &

backend_pid=$!

printf '%s\n' "$backend_pid" > "$STATE_DIR/backend.pid"

sleep 1

backend_pgid="$(ps -o pgid= -p "$backend_pid" 2>/dev/null | tr -d '[:space:]' || true)"

[[ "$backend_pgid" == "$backend_pid" ]] ||
    fail "Could not isolate the backend process group."

wait_for_http "$BACKEND_URL" "$backend_pid" \
    "Spring Boot backend" 180 || {
        show_log_tail "$BACKEND_OUT"
        show_log_tail "$BACKEND_ERR"
        fail "Spring Boot backend failed to start."
    }

# Start React/Vite frontend in its own process group.
info "Starting React frontend..."

rm -f "$FRONTEND_OUT" "$FRONTEND_ERR"

(
    cd "$FRONTEND_DIR"
    exec setsid npm run dev -- \
        --host localhost \
        --port 5173 \
        --strictPort
) > "$FRONTEND_OUT" 2> "$FRONTEND_ERR" &

frontend_pid=$!

printf '%s\n' "$frontend_pid" > "$STATE_DIR/frontend.pid"

sleep 1

frontend_pgid="$(ps -o pgid= -p "$frontend_pid" 2>/dev/null | tr -d '[:space:]' || true)"

[[ "$frontend_pgid" == "$frontend_pid" ]] ||
    fail "Could not isolate the frontend process group."

wait_for_http "$FRONTEND_URL" "$frontend_pid" \
    "React frontend" 90 || {
        show_log_tail "$FRONTEND_OUT"
        show_log_tail "$FRONTEND_ERR"
        fail "React frontend failed to start."
    }

# Display startup information.
echo
echo "======================================"
echo "       ESCAPEHUB IS RUNNING"
echo "======================================"

echo "Frontend:  http://localhost:5173"
echo "Backend:   http://localhost:8080"
echo "Health:    http://localhost:8080/api/v1/health"
echo "Database:  PostgreSQL on localhost"

echo
echo "Open the frontend in your browser."
echo "Stop everything with: ./scripts/stop-dev.sh"

echo
echo "Logs: $LOG_DIR"

success "EscapeHub startup completed."
