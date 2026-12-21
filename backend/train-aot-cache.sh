#!/usr/bin/env bash
# Writes the JVM's AOT cache of the back end, while its image is built (backend/Dockerfile): a training run starts the
# application on an empty, temporary PostgreSQL, sends it a few requests, then stops it. It needs neither the network
# nor any secret of an instance: every value below is made up, and serves this run only.
#
# Usage: backend/train-aot-cache.sh <cache>, from the folder of app.jar, as the postgres user of the postgres image
set -euo pipefail

cache=$1
work=$(mktemp -d)
log=$work/application.log
app=
cleanup() {
  if [[ -n $app ]]; then kill "$app" 2>/dev/null || true; fi
  pg_ctl -D "$work/database" -m immediate stop >/dev/null 2>&1 || true
  rm -rf "$work"
}
trap cleanup EXIT

fail() {
  echo "$1" >&2
  cat "$log" >&2
  exit 1
}

# Prints the status code of a GET request (the image has no curl).
status() {
  local code
  exec 3<>/dev/tcp/127.0.0.1/8080
  printf 'GET %s HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n' "$1" >&3
  read -r _ code _ <&3
  exec 3>&-
  echo "$code"
}

initdb -D "$work/database" --username ramonage --auth trust >/dev/null
pg_ctl -D "$work/database" -o "-c listen_addresses=127.0.0.1 -c unix_socket_directories=$work" -w start >/dev/null

export SPRING_PROFILES_ACTIVE=test
export SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/postgres
export SPRING_DATASOURCE_USERNAME=ramonage SPRING_DATASOURCE_PASSWORD=training
export DEFAULT_ADMIN_EMAIL=training@example.com
export GOOGLE_CLIENT_ID=training GOOGLE_CLIENT_SECRET=training
GOOGLE_CONTACTS_TOKEN_KEY=$(printf '0%.0s' {1..64})
export GOOGLE_CONTACTS_TOKEN_KEY

# The same collector as the ENTRYPOINT, and a small heap whatever the memory of the machine: the cache depends on both.
java -XX:AOTCacheOutput="$cache" -XX:+UseSerialGC -Xmx768m -jar app.jar >"$log" 2>&1 &
app=$!
for ((i = 0; ; i++)); do
  if grep -q 'Started RamonageApplication' "$log"; then break; fi
  if ((i == 240)) || ! kill -0 "$app" 2>/dev/null; then fail "The training run did not start."; fi
  sleep 0.5
done

# The first requests of the apps, before signing in: the session, the database and the security filters are used.
for request in /api/status:200 /api/instance:200 /api/customers:401; do
  code=$(status "${request%:*}")
  if [[ $code != "${request#*:}" ]]; then fail "GET ${request%:*} answered $code during the training run."; fi
done

# The JVM writes the cache when it stops: 143 is its exit code after SIGTERM.
kill -TERM "$app"
code=0
wait "$app" || code=$?
app=
if [[ $code -ne 143 || ! -s $cache ]]; then fail "The training run wrote no cache (exit code $code)."; fi
