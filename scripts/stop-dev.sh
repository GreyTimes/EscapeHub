#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)"
ROOT="$(cd -- "$SCRIPT_DIR/.." && pwd -P)"

STATE_BASE="${XDG_STATE_HOME:-$HOME/.local/state}/escapehub/dev"
ROOT_KEY="$(printf '%s' "$ROOT" | sha256sum | awk '{print $1}')"
STATE_DIR="$STATE_BASE/$ROOT_KEY"

echo
echo "======================================"
echo "          ESCAPEHUB SHUTDOWN"
echo "======================================"

if [[ ! -f "$STATE_DIR/root" ]]; then
    echo "No launcher process state found. Nothing to stop."
    exit 0
fi

previous_root="$(cat "$STATE_DIR/root")"

if [[ "$previous_root" != "$ROOT" ]]; then
    echo "ERROR: Launcher state belongs to a different project directory."
    exit 1
fi

process_group_exists() {
    kill -0 -- "-$1" 2>/dev/null
}

stop_managed_process() {
    local name="$1"
    local pid_file="$2"
    local expected_dir="$3"
    local marker="$4"

    if [[ ! -f "$pid_file" ]]; then
        return 0
    fi

    local pid
    pid="$(cat "$pid_file")"

    if [[ ! "$pid" =~ ^[0-9]+$ ]]; then
        echo "WARNING: Invalid PID stored for $name."
        return 1
    fi

    if ! process_group_exists "$pid"; then
        echo "$name is already stopped."
        rm -f "$pid_file"
        return 0
    fi

    # Find processes belonging to the recorded process group.
    local members
    mapfile -t members < <(
        ps -eo pid=,pgid= |
        awk -v group="$pid" '$2 == group { print $1 }'
    )

    local verified=false

    for member in "${members[@]}"; do
        local cwd
        local command_line

        cwd="$(readlink -f "/proc/$member/cwd" 2>/dev/null || true)"
        command_line="$(tr '\0' ' ' < "/proc/$member/cmdline" 2>/dev/null || true)"

        if [[ "$cwd" == "$expected_dir" ]] &&
           grep -Eq "$marker" <<< "$command_line"; then
            verified=true
            break
        fi
    done

    if [[ "$verified" != "true" ]]; then
        echo "WARNING: Cannot verify ownership of $name process group."
        echo "Leaving it untouched."
        return 1
    fi

    echo "Stopping $name (process group $pid)..."

    kill -TERM -- "-$pid" 2>/dev/null || true

    # Give the complete process group time to shut down.
    for ((i = 0; i < 15; i++)); do
        if ! process_group_exists "$pid"; then
            rm -f "$pid_file"
            echo "$name stopped."
            return 0
        fi

        sleep 1
    done

    echo "Graceful shutdown timed out. Sending SIGKILL..."

    kill -KILL -- "-$pid" 2>/dev/null || true

    for ((i = 0; i < 5; i++)); do
        if ! process_group_exists "$pid"; then
            rm -f "$pid_file"
            echo "$name stopped."
            return 0
        fi

        sleep 1
    done

    echo "WARNING: Could not stop $name."
    return 1
}

failed=false

# Stop the frontend before the backend.
stop_managed_process \
    "React frontend" \
    "$STATE_DIR/frontend.pid" \
    "$ROOT/frontend" \
    "npm|vite" || failed=true

stop_managed_process \
    "Spring Boot backend" \
    "$STATE_DIR/backend.pid" \
    "$ROOT" \
    "GradleWrapperMain|GradleDaemon|gradlew|EscapeHub" || failed=true

# Do not stop PostgreSQL while application processes remain unmanaged.
if [[ "$failed" == "true" ]]; then
    echo
    echo "Some application processes could not be safely stopped."
    echo "PostgreSQL will be left running."
    exit 1
fi

# Stop PostgreSQL only if this launcher started it.
postgres_flag="$STATE_DIR/postgres.started"

if [[ -f "$postgres_flag" ]] &&
   [[ "$(cat "$postgres_flag")" == "true" ]]; then

    echo
    echo "Stopping PostgreSQL..."

    if (cd "$ROOT" && docker compose stop postgres); then
        echo "PostgreSQL stopped. Database data is preserved."
    else
        echo "WARNING: PostgreSQL could not be stopped."
        exit 1
    fi

else
    echo
    echo "PostgreSQL was already running before this launcher."
    echo "Leaving it running."
fi

# Remove launcher state but preserve log files.
rm -f \
    "$STATE_DIR/backend.pid" \
    "$STATE_DIR/frontend.pid" \
    "$STATE_DIR/postgres.started" \
    "$STATE_DIR/root"

echo
echo "======================================"
echo "       ESCAPEHUB SHUTDOWN COMPLETE"
echo "======================================"

echo "Logs are preserved in: $STATE_DIR/logs"
