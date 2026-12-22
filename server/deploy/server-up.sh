#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$(realpath "${BASH_SOURCE[0]}")")/common.sh"

readonly HEALTH_URL=https://api.carbpeek.app/health

health_status() {
  curl -sS -o /dev/null -m 10 -w '%{http_code}' "$HEALTH_URL" || true
}

main() {
  local status
  status=$(health_status)
  if [[ $status == 200 ]]; then
    send_ping "$SERVER_UP_PING_URL"
  else
    fail "The server answered $status on $HEALTH_URL"
  fi
}

main "$@"
