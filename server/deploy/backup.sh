#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$(realpath "${BASH_SOURCE[0]}")")/common.sh"

readonly AGE_KEY=$CARBPEEK_HOME/age.key

dump_database() {
  compose exec -T postgres pg_dump -U carbpeek -d carbpeek -Fc \
    --exclude-table-data=products.product \
    --exclude-table-data=products.product_missing \
    --exclude-table-data=products.import_run \
    --exclude-table-data=products.import_selected
}

upload() {
  local stamp weekday name
  read -r stamp weekday < <(date -u '+%Y%m%dT%H%M%SZ %u')
  name=carbpeek-$stamp.dump.age
  rclone copyto "$DUMP_FILE" "backup:$BACKUP_BUCKET/daily/$name"
  if [[ $weekday == 7 ]]; then
    rclone copyto "$DUMP_FILE" "backup:$BACKUP_BUCKET/weekly/$name"
  fi
  echo "Backup stored as $name ($(stat -c %s "$DUMP_FILE") bytes)"
}

main() {
  DUMP_FILE=$(mktemp)
  trap 'rm -f "$DUMP_FILE"' EXIT
  dump_database | age -e -i "$AGE_KEY" -o "$DUMP_FILE"
  upload
}

main "$@"
