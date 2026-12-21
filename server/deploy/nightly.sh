#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$(realpath "${BASH_SOURCE[0]}")")/common.sh"

readonly LOCK_WAIT_SECONDS=1800
readonly BYTES_PER_GB=1000000000
readonly BYTES_PER_MB=1000000
readonly WARNING_PERCENT=80

send_ping() {
  local url=$1 body=${2:-}
  curl -fsS -m 10 --retry 3 --data-raw "$body" "$url" >/dev/null || echo "A monitoring ping failed" >&2
}

run_backup() {
  if bash "$RELEASE_DIR/backup.sh" >&2; then echo ok; else echo failed; fi
}

run_import() {
  if compose run --rm --no-deps -T server import-update >&2; then echo ok; else echo failed; fi
}

stored_photo_bytes() {
  compose exec -T postgres psql -U carbpeek -d carbpeek -tA \
    -c 'select coalesce(sum(photo_bytes), 0) from app.report'
}

check_photo_space() {
  local limit=$((${REPORT_PHOTOS_MAX_GB:-50} * BYTES_PER_GB)) used
  if ! used=$(stored_photo_bytes) || [[ ! $used =~ ^[0-9]+$ ]]; then
    send_ping "$PHOTO_SPACE_PING_URL/fail" "The photo space could not be read"
    return
  fi
  local summary="$((used / BYTES_PER_MB)) of $((limit / BYTES_PER_MB)) MB used"
  echo "Report photos: $summary"
  if ((used * 100 >= limit * WARNING_PERCENT)); then
    send_ping "$PHOTO_SPACE_PING_URL/fail" "$summary"
  else
    send_ping "$PHOTO_SPACE_PING_URL" "$summary"
  fi
}

main() {
  take_lock -w "$LOCK_WAIT_SECONDS" || fail "The lock was not free within $LOCK_WAIT_SECONDS seconds."
  send_ping "$NIGHTLY_PING_URL/start"
  local backup import summary
  backup=$(run_backup)
  import=$(run_import)
  summary="Backup $backup, import $import"
  echo "$summary"
  check_photo_space
  if [[ $backup == ok && $import == ok ]]; then
    send_ping "$NIGHTLY_PING_URL" "$summary"
  else
    send_ping "$NIGHTLY_PING_URL/fail" "$summary"
    exit 1
  fi
}

main "$@"
