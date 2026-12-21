#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$(realpath "${BASH_SOURCE[0]}")")/common.sh"

readonly RELEASES=$CARBPEEK_HOME/releases
readonly CURRENT=$CARBPEEK_HOME/current
readonly PREVIOUS_FILE=$CARBPEEK_HOME/previous
readonly IMAGE_FILE=image.tar
readonly KEEP_NEWEST=3

remove_upload() {
  if [[ $(basename "$RELEASE_DIR") =~ ^carbpeek-[0-9a-f]{7,40}$ && $RELEASE_DIR != "$RELEASES"/* ]]; then
    rm -rf "$RELEASE_DIR"
  fi
}

current_commit() {
  if [[ -L $CURRENT ]]; then
    basename "$(readlink -f "$CURRENT")"
  fi
}

load_image() {
  local commit=$1 image_arch server_arch
  docker load -i "$RELEASE_DIR/$IMAGE_FILE"
  image_arch=$(docker image inspect --format '{{.Architecture}}' "carbpeek-server:$commit")
  server_arch=$(docker version --format '{{.Server.Arch}}')
  [[ $image_arch == "$server_arch" ]] || fail "The image is built for $image_arch, but this server is $server_arch."
}

install_release() {
  local release=$RELEASES/$1
  mkdir -p "$release"
  find "$RELEASE_DIR" -maxdepth 1 -type f ! -name "$IMAGE_FILE" -exec cp -t "$release" {} +
  chmod 755 "$release"/*.sh
  touch "$release"
}

backup_if_running() {
  if [[ -n $(compose_for "$RELEASES/$1" ps --status running --quiet postgres) ]]; then
    echo "Taking a backup first"
    bash "$RELEASES/$1/backup.sh"
  fi
}

start() {
  local release=$RELEASES/$1
  echo "Starting $1"
  compose_for "$release" up --detach --remove-orphans --wait --wait-timeout 300 server || return 1
  compose_for "$release" up --detach cloudflared || echo "Warning: cloudflared did not start" >&2
}

show_server_log() {
  echo "The last log lines of $1:"
  compose_for "$RELEASES/$1" logs --tail 50 --no-log-prefix server || true
}

switch_to() {
  local commit=$1 running
  running=$(current_commit)
  if [[ -n $running && $running != "$commit" ]]; then
    echo "$running" >"$PREVIOUS_FILE"
  fi
  ln -sfn "$RELEASES/$commit" "$CURRENT.new"
  mv -T "$CURRENT.new" "$CURRENT"
}

old_releases() {
  find "$RELEASES" -mindepth 1 -maxdepth 1 -type d -printf '%T@ %f\n' \
    | sort -rn \
    | tail -n +$((KEEP_NEWEST + 1)) \
    | cut -d ' ' -f 2
}

remove_old_releases() {
  local keep_current keep_previous release
  keep_current=$(current_commit)
  keep_previous=$(cat "$PREVIOUS_FILE" 2>/dev/null || true)
  for release in $(old_releases); do
    if [[ $release != "$keep_current" && $release != "$keep_previous" ]]; then
      docker image rm "carbpeek-server:$release" >/dev/null || echo "Warning: image $release was not removed" >&2
      rm -rf "${RELEASES:?}/$release"
    fi
  done
}

fall_back() {
  local failed=$1 running
  show_server_log "$failed"
  running=$(current_commit)
  if [[ -z $running || $running == "$failed" ]]; then
    compose_for "$RELEASES/$failed" stop server
    fail "$failed is not healthy, and there is no other version to start. The server is stopped."
  fi
  start "$running" || fail "$failed is not healthy, and $running did not start again either."
  fail "$failed is not healthy. $running runs again."
}

deploy() {
  local commit=$1
  [[ $commit =~ ^[0-9a-f]{7,40}$ ]] || fail "$commit is not a commit hash."
  load_image "$commit"
  install_release "$commit"
  backup_if_running "$commit"
  start "$commit" || fall_back "$commit"
  switch_to "$commit"
  remove_old_releases
  echo "$commit runs now."
}

rollback() {
  local target running
  [[ -s $PREVIOUS_FILE ]] || fail "There is no previous version to go back to."
  target=$(<"$PREVIOUS_FILE")
  running=$(current_commit)
  echo "Going back from $running to $target"
  start "$target" || fall_back "$target"
  switch_to "$target"
  echo "$target runs now."
}

main() {
  local argument=${1:?"Usage: deploy.sh <commit> | --rollback"}
  if [[ $argument != --rollback ]]; then
    trap remove_upload EXIT
  fi
  take_lock -n || fail "The nightly job or another deploy is running. Try again later."
  mkdir -p "$RELEASES"
  if [[ $argument == --rollback ]]; then
    rollback
  else
    deploy "$argument"
  fi
}

main "$@"
