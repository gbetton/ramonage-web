#!/usr/bin/env bash
# Tests the backup image against a real PostgreSQL, with a local folder instead of Google Drive: a backup restored
# into an empty database gives the same rows, only the old backups are deleted, and none is after a failure. A made-up
# back end is asked for its daily work.
# Needs Docker only.
set -euo pipefail

readonly IMAGE=ramonage-backup-test
readonly PASSWORD=made-up-password
id="ramonage-backup-test-$$"
failures=0

cleanup() {
  docker rm --force "$id-tools" >/dev/null 2>&1 || true
  docker rm --force "$id" >/dev/null 2>&1 || true
  docker volume rm "$id" >/dev/null 2>&1 || true
  docker network rm "$id" >/dev/null 2>&1 || true
}
trap cleanup EXIT

check() {
  local description=$1 expected=$2 actual=$3
  if [[ $actual == "$expected" ]]; then
    echo "ok   $description"
  else
    echo "FAIL $description: expected '$expected', got '$actual'"
    failures=$((failures + 1))
  fi
}

docker build --quiet --tag "$IMAGE" "$(dirname "$0")" >/dev/null
docker network create "$id" >/dev/null
docker volume create "$id" >/dev/null
docker run --detach --name "$id" --network "$id" --env POSTGRES_PASSWORD="$PASSWORD" postgres:18 >/dev/null
# The backup image kept running, to look at the folder of the backups without starting a container each time.
docker run --detach --name "$id-tools" --network "$id" --volume "$id:/backups" --user root --init \
  --env PGPASSWORD="$PASSWORD" --entrypoint sleep "$IMAGE" infinity >/dev/null
# Over TCP: the temporary server of the image's first start only listens on its socket.
ready=0
for _ in {1..60}; do
  if docker exec "$id" pg_isready --quiet --host 127.0.0.1; then
    ready=1
    break
  fi
  sleep 1
done
((ready)) || { echo "PostgreSQL did not start." >&2; exit 1; }

sql() { docker exec "$id" psql --username postgres --dbname "$1" --quiet --tuples-only --no-align --command "$2"; }
shell() { docker exec --interactive "$id-tools" bash -euo pipefail -c "$1"; }
files() { shell 'cd /backups && ls'; }
# backup [<docker options>...]: the last value given to a variable wins.
backup() {
  docker run --rm --network "$id" --volume "$id:/backups" \
    --env DATABASE_URL="jdbc:postgresql://$id/source?sslmode=disable" \
    --env DATABASE_USERNAME=postgres --env DATABASE_PASSWORD="$PASSWORD" \
    --env BACKUP_INSTANCE=test --env BACKUP_PUBLIC_KEY="$public_key" --env BACKUP_DESTINATION=/backups \
    "$@" "$IMAGE" 2>&1
}
# Prints 1 if the backup fails, 0 otherwise.
fails() { if backup "$@" >/dev/null; then echo 0; else echo 1; fi; }

sql postgres 'CREATE DATABASE source'
sql postgres 'CREATE DATABASE empty'
sql postgres 'CREATE DATABASE restored'
sql source "CREATE TABLE customer (id INT PRIMARY KEY, name TEXT);
  INSERT INTO customer SELECT n, 'Zoé ' || n FROM generate_series(1, 500) n"

# The key pair of the test, outside the folder of the backups.
key=$(docker run --rm --entrypoint age-keygen "$IMAGE" 2>/dev/null)
public_key=$(sed -n 's/^# public key: //p' <<<"$key")

# Old and recent backups of the instance, and old files that are not.
shell 'cd /backups && chmod 777 .
  touch -d "@$(($(date +%s) - 31 * 86400))" ramonage-test-old-Z.dump.age ramonage-production-old-Z.dump.age other.txt
  touch -d "@$(($(date +%s) - 29 * 86400))" ramonage-test-recent-Z.dump.age'

# All at once, as each of them must leave the folder as it is.
results=$(mktemp -d)
before=$(files)
fails --env DATABASE_PASSWORD=wrong >"$results/a wrong database password" &
fails --env DATABASE_URL="postgresql://$id/empty" >"$results/a database without tables" &
fails --env BACKUP_PUBLIC_KEY=age1wrong >"$results/a wrong public key" &
fails --env BACKUP_DESTINATION=/proc/backups >"$results/a destination that cannot be written" &
fails --env BACKUP_PUBLIC_KEY= >"$results/a missing public key" &
fails --env 'BACKUP_INSTANCE=*' >"$results/an instance name that matches other files" &
wait
for result in "$results"/*; do
  check "fails with ${result##*/}" 1 "$(cat "$result")"
done
rm -r "$results"
check "deletes and adds nothing after a failure" "$before" "$(files)"

# The values in one JSON object, as on Google Cloud: they replace the wrong ones given beside it.
secrets() {
  shell "jq -nc --arg url 'jdbc:postgresql://$id/source?sslmode=disable' --arg key '$public_key' '$1'"
}
as_json=(--env DATABASE_URL=wrong --env DATABASE_USERNAME=wrong --env DATABASE_PASSWORD=wrong --env BACKUP_PUBLIC_KEY=wrong)
values='{DATABASE_URL: $url, DATABASE_USERNAME: "postgres", DATABASE_PASSWORD: env.PGPASSWORD, BACKUP_PUBLIC_KEY: $key}'
check "fails with secrets that are not JSON" 1 "$(fails --env BACKUP_SECRETS="$PASSWORD")"
check "fails with a secret of another name" 1 "$(fails --env BACKUP_SECRETS="$(secrets "$values + {PATH: \"/tmp\"}")")"
check "does not print secrets that it cannot read" 0 \
  "$(backup --env BACKUP_SECRETS="\"$PASSWORD\"" | grep -c "$PASSWORD" || true)"

output=$(backup "${as_json[@]}" --env BACKUP_SECRETS="$(secrets "$values")") || { echo "$output"; exit 1; }
check "never prints the password" 0 "$(grep -c "$PASSWORD" <<<"$output" || true)"
new=$(files | grep -E '^ramonage-test-[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}-[0-9]{2}-[0-9]{2}Z\.dump\.age$' || true)
check "adds one backup, and deletes only the old one of the instance" \
  "$(printf '%s\n' "$new" other.txt ramonage-production-old-Z.dump.age ramonage-test-recent-Z.dump.age | sort)" \
  "$(files | sort)"
check "encrypts it" age-encryption.org/v1 "$(shell "head -n 1 '/backups/$new'")"

# As described in docs/DEPLOYMENT.md.
shell "age --decrypt --identity <(echo '$(grep AGE-SECRET-KEY <<<"$key")') '/backups/$new' \
  | pg_restore --no-owner --no-privileges --exit-on-error --dbname 'postgresql://postgres@$id/restored'"
rows="SELECT count(*), md5(string_agg(id || name, ',' ORDER BY id)) FROM customer"
check "restores the same rows" "$(sql source "$rows")" "$(sql restored "$rows")"

# The made-up back end, and what gives the token: keeps each call, and only does the work with the token.
shell "cat >/tmp/answer && chmod +x /tmp/answer" <<'ANSWER'
#!/usr/bin/env bash
read -r method path _
authorization= flavor= length=
while IFS= read -r line && line=${line%$'\r'} && [[ -n $line ]]; do
  case ${line,,} in
    authorization:*) authorization=${line#*: } ;;
    metadata-flavor:*) flavor=${line#*: } ;;
    content-length:*) length=${line#*: } ;;
  esac
done
echo "$method $path" >>/tmp/calls
status='500 Error' body=
case "$method $path $flavor$authorization$length" in
  'GET /token?audience=back-end&format=full Google') status='200 OK' body=made-up-token ;;
  'POST /tasks/daily Bearer made-up-token0') status='204 No Content' ;;
esac
printf 'HTTP/1.1 %s\r\nContent-Length: %d\r\nConnection: close\r\n\r\n%s' "$status" "${#body}" "$body"
ANSWER
docker exec --detach "$id-tools" nc -lk -p 8080 -e /tmp/answer
daily=(--env DAILY_WORK_TOKEN_URL="http://$id-tools:8080/token?audience=back-end&format=full"
  --env DAILY_WORK_RETRY_SECONDS=1)
# Without the backups made before: two of the same second have the same name.
forget_backups() { shell 'rm -f /backups/ramonage-test-2*'; }
count() { files | grep -c '^ramonage-test-2' || true; }

forget_backups
output=$(backup "${daily[@]}" --env DAILY_WORK_URL="http://$id-tools:8080/tasks/daily") || { echo "$output"; exit 1; }
check "asks for the daily work once, with the token" \
  $'GET /token?audience=back-end&format=full\nPOST /tasks/daily' "$(shell 'cat /tmp/calls')"
check "never prints the token" 0 "$(grep -c made-up-token <<<"$output" || true)"
check "then makes the backup" 1 "$(count)"

shell 'rm /tmp/calls'
forget_backups
check "fails when the daily work does" 1 "$(fails "${daily[@]}" --env DAILY_WORK_URL="http://$id-tools:8080/tasks/broken")"
check "after 3 new attempts" 4 "$(shell 'grep -c "POST /tasks/broken" /tmp/calls')"
check "and still makes the backup" 1 "$(count)"

((failures == 0))
