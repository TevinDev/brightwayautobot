#!/usr/bin/env bash
# Manages the user-owned Postgres 18 development cluster (no Docker / no sudo).
# Usage: scripts/devdb.sh start|stop|reset|status
set -euo pipefail

export PATH=/usr/lib/postgresql/18/bin:$PATH
PGDATA="$HOME/pgdata-brightway"
SOCKET_DIR=/tmp
PORT=5433
USER=brightway

start() {
  if [ ! -d "$PGDATA" ]; then
    initdb -D "$PGDATA" -U "$USER" -A trust
  fi
  pg_ctl -D "$PGDATA" -o "-k $SOCKET_DIR -p $PORT" -l "$PGDATA/pg.log" start
  sleep 1
  psql -h "$SOCKET_DIR" -p $PORT -U "$USER" -d postgres -tc "SELECT 1 FROM pg_database WHERE datname='brightway'" | grep -q 1 \
    || psql -h "$SOCKET_DIR" -p $PORT -U "$USER" -d postgres -c "CREATE DATABASE brightway"
  psql -h "$SOCKET_DIR" -p $PORT -U "$USER" -d postgres -tc "SELECT 1 FROM pg_database WHERE datname='brightway_it'" | grep -q 1 \
    || psql -h "$SOCKET_DIR" -p $PORT -U "$USER" -d postgres -c "CREATE DATABASE brightway_it"
  echo "Dev database ready on localhost:$PORT (user: $USER, no password)."
}

case "${1:-status}" in
  start) start ;;
  stop) pg_ctl -D "$PGDATA" stop -m fast ;;
  reset)
    pg_ctl -D "$PGDATA" stop -m fast 2>/dev/null || true
    rm -rf "$PGDATA"
    start
    ;;
  status) pg_ctl -D "$PGDATA" status ;;
  *) echo "Usage: $0 start|stop|reset|status" >&2; exit 1 ;;
esac
