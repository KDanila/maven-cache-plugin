#!/usr/bin/env bash
set -euo pipefail

REDIS_HOST=${REDIS_HOST:-localhost}
REDIS_PORT=${REDIS_PORT:-6379}

cmd=${1:-help}
arg=${2:-}

redis_cli() {
  redis-cli -h "$REDIS_HOST" -p "$REDIS_PORT" "$@"
}

case "$cmd" in
  ready)
    echo "Checking Redis readiness at ${REDIS_HOST}:${REDIS_PORT}"
    if redis_cli ping >/dev/null 2>&1; then echo "OK"; else echo "NOT READY" && exit 1; fi
    ;;
  keys)
    pattern=${arg:-'*'}
    redis_cli keys "$pattern"
    ;;
  get)
    key=${arg:?"key required"}
    redis_cli --raw get "$key"
    ;;
  del)
    key=${arg:?"key required"}
    redis_cli del "$key"
    ;;
  flushdb)
    read -r -p "Flush DB at ${REDIS_HOST}:${REDIS_PORT}? Type YES to confirm: " ans
    if [ "$ans" = "YES" ]; then redis_cli flushdb; else echo "Aborted"; fi
    ;;
  scenario-partial-loss)
    artifact=${arg:?"artifactId required"}
    echo "Deleting keys for artifactId=${artifact}"
    for k in $(redis_cli keys "*:${artifact}:*"); do echo "DEL $k"; redis_cli del "$k" >/dev/null || true; done
    ;;
  help|*)
    cat <<'USAGE'
Commands:
  ready                        - ping Redis
  keys [pattern]              - list keys (default '*')
  get <key>                   - print raw value
  del <key>                   - delete key
  flushdb                     - flush current db (interactive)
  scenario-partial-loss <aid> - delete keys by artifactId
Env: REDIS_HOST, REDIS_PORT
USAGE
    ;;
esac

