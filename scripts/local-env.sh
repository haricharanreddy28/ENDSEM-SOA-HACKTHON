#!/usr/bin/env bash
# Sourced by the other scripts: exports the values from local-dev.properties
# (unless already set) and derives ADMIN_ID / ADMIN_PASSWORD for the demos.
_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if [ -f "$_root/local-dev.properties" ]; then
  while IFS='=' read -r key value; do
    case "$key" in ''|\#*) continue ;; esac
    if [ -z "${!key:-}" ]; then export "$key=$value"; fi
  done < "$_root/local-dev.properties"
fi
export ADMIN_ID="${ADMIN_ID:-${AUTH_BOOTSTRAP_ADMIN_ID:-}}"
export ADMIN_PASSWORD="${ADMIN_PASSWORD:-${AUTH_BOOTSTRAP_ADMIN_PASSWORD:-}}"
