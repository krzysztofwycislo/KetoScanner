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
  local stamp weekday name size
  read -r stamp weekday < <(date -u '+%Y%m%dT%H%M%SZ %u')
  name=carbpeek-$stamp.dump.age
  size=$(stat -c %s "$DUMP_FILE")
  run_rclone rcat --size "$size" "backup:$BACKUP_BUCKET/daily/$name" <"$DUMP_FILE"
  if [[ $weekday == 7 ]]; then
    run_rclone rcat --size "$size" "backup:$BACKUP_BUCKET/weekly/$name" <"$DUMP_FILE"
  fi
  echo "Backup stored as $name ($size bytes)"
}

main() {
  DUMP_FILE=$(mktemp)
  trap 'rm -f "$DUMP_FILE"' EXIT
  dump_database | age -e -i "$AGE_KEY" -o "$DUMP_FILE"
  upload
}

main "$@"
