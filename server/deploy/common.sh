#!/usr/bin/env bash
set -euo pipefail

readonly CARBPEEK_HOME=/srv/carbpeek
readonly ENV_FILE=$CARBPEEK_HOME/.env
readonly LOCK_FILE=$CARBPEEK_HOME/lock

RELEASE_DIR=$(dirname "$(realpath "${BASH_SOURCE[0]}")")
readonly RELEASE_DIR
SERVER_TAG=$(basename "$RELEASE_DIR")
export SERVER_TAG

fail() {
  echo "$*" >&2
  exit 1
}

send_ping() {
  local url=$1 body=${2:-}
  curl -fsS -m 10 --retry 3 --data-raw "$body" "$url" >/dev/null || echo "A monitoring ping failed" >&2
}

read_env() {
  [[ -f $ENV_FILE ]] || fail "$ENV_FILE is missing. Create it from .env.example first."
  local line key
  while IFS= read -r line || [[ -n $line ]]; do
    key=${line%%=*}
    if [[ $line == *=* && $key =~ ^[A-Z_][A-Z0-9_]*$ ]]; then
      printf -v "$key" '%s' "${line#*=}"
    fi
  done <"$ENV_FILE"
}

compose_for() {
  local release=$1
  shift
  SERVER_TAG=$(basename "$release") docker compose \
    --env-file "$ENV_FILE" \
    --project-directory "$release" \
    --file "$release/compose.yml" \
    "$@"
}

compose() {
  compose_for "$RELEASE_DIR" "$@"
}

run_rclone() {
  compose run --rm --quiet-pull -T rclone "$@"
}

take_lock() {
  exec 9>"$LOCK_FILE"
  flock "$@" 9
}

read_env
