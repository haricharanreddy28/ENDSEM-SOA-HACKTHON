#!/usr/bin/env bash
# Stops services started by scripts/start-all.sh.
cd "$(dirname "$0")/.."
for pidfile in logs/*.pid; do
  [ -e "$pidfile" ] || continue
  kill "$(cat "$pidfile")" 2>/dev/null && echo "Stopped $(basename "$pidfile" .pid)"
  rm -f "$pidfile"
done
