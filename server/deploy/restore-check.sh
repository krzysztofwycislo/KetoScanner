#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$(realpath "${BASH_SOURCE[0]}")")/common.sh"

readonly AGE_KEY=$CARBPEEK_HOME/age.key
readonly CONTAINER=carbpeek-restore-check
readonly COUNTS_SQL="select
  (select version from public.flyway_schema_history where success order by installed_rank desc limit 1),
  (select count(*) from app.install),
  (select count(*) from app.report)"

clean_up() {
  docker rm --force "$CONTAINER" >/dev/null 2>&1 || true
  rm -rf "$WORK_DIR"
}

newest_backup() {
  run_rclone lsf "backup:$BACKUP_BUCKET/daily/" | sort | tail -n 1
}

download() {
  local name=$1
  run_rclone cat "backup:$BACKUP_BUCKET/daily/$name" >"$WORK_DIR/backup.age"
  age -d -i "$AGE_KEY" -o "$WORK_DIR/backup.dump" "$WORK_DIR/backup.age"
}

start_throwaway_database() {
  docker run --detach --name "$CONTAINER" --network none \
    -e POSTGRES_DB=carbpeek -e POSTGRES_USER=carbpeek -e POSTGRES_HOST_AUTH_METHOD=trust \
    postgres:18 >/dev/null
  local attempt
  for attempt in $(seq 60); do
    if docker exec "$CONTAINER" pg_isready -h 127.0.0.1 -U carbpeek -d carbpeek >/dev/null; then
      return
    fi
    sleep 1
  done
  fail "The throwaway database did not start within $attempt seconds."
}

restore() {
  docker exec -i "$CONTAINER" pg_restore --no-owner --exit-on-error -U carbpeek -d carbpeek <"$WORK_DIR/backup.dump"
}

production_counts() {
  compose exec -T postgres psql -U carbpeek -d carbpeek -tA -c "$COUNTS_SQL"
}

restored_counts() {
  docker exec "$CONTAINER" psql -U carbpeek -d carbpeek -tA -c "$COUNTS_SQL"
}

main() {
  take_lock -n || fail "The nightly job or a deploy is running. Try again later."
  WORK_DIR=$(mktemp -d)
  trap clean_up EXIT
  bash "$RELEASE_DIR/backup.sh"
  local name production restored
  name=$(newest_backup)
  [[ -n $name ]] || fail "No backup was found under daily/."
  download "$name"
  echo "Checking $name ($(stat -c %s "$WORK_DIR/backup.age") bytes)"
  start_throwaway_database
  restore
  production=$(production_counts)
  restored=$(restored_counts)
  echo "Flyway version, installs, reports: production $production, restored $restored"
  [[ $production == "$restored" ]] || fail "Restore check failed: the restored database differs."
  echo "Restore check passed."
}

main "$@"
