#!/usr/bin/env bash
# Tests the scripts that write the secrets of an instance, with a made-up gcloud that keeps the versions in a folder:
# one version left after each change, none lost after a failure, and no value in the arguments or in the output.
# Needs jq.
set -euo pipefail

readonly SCRIPTS="$(cd "$(dirname "$0")" && pwd)"
readonly FOLDER="$(mktemp -d)"
trap 'rm -rf "$FOLDER"' EXIT
failures=0

check() {
  local description=$1 expected=$2 actual=$3
  if [[ $actual == "$expected" ]]; then
    echo "ok   $description"
  else
    echo "FAIL $description: expected '$expected', got '$actual'"
    failures=$((failures + 1))
  fi
}

mkdir "$FOLDER/bin"
# Each version is a file, <secret>/<number>; a destroyed one is removed. FAIL: the start of a command that fails.
cat >"$FOLDER/bin/gcloud" <<'GCLOUD'
#!/usr/bin/env bash
set -euo pipefail
echo "$*" >>"$STORE.log"
words=()
secret= member=
while (($#)); do
  case $1 in
    --project | --format | --filter | --data-file | --role | --locations | --replication-policy) shift ;;
    --secret) secret=$2; shift ;;
    --member) member=$2; shift ;;
    --*) ;;
    *) words+=("$1") ;;
  esac
  shift
done
command="${words[*]}"
if [[ -n ${FAIL:-} && $command == "$FAIL"* ]]; then
  echo "made-up failure" >&2
  exit 1
fi
newest() { ls "$STORE/$1" | sort -n | tail -n 1; }
case $command in
  'secrets describe '*) [[ -d $STORE/${words[2]} ]] ;;
  'secrets create '*) mkdir -p "$STORE/${words[2]}" ;;
  'secrets add-iam-policy-binding '*) echo "${words[2]} $member" >>"$STORE.access" ;;
  'secrets versions list '*) ls "$STORE/${words[3]}" ;;
  'secrets versions add '*)
    # The numbers are never used again, even once their version is destroyed.
    number=$(($(cat "$STORE.count" 2>/dev/null || echo 0) + 1))
    echo "$number" >"$STORE.count"
    cat >"$STORE/${words[3]}/$number"
    echo "$number"
    ;;
  'secrets versions access latest') cat "$STORE/$secret/$(newest "$secret")" ;;
  'secrets versions access '*) cat "$STORE/$secret/${words[3]}" ;;
  'secrets versions destroy '*) rm "$STORE/$secret/${words[3]}" ;;
  # The rest of the project, as if it were already set up.
  'projects describe '*) echo 123 ;;
  *' list'*) echo made-up ;;
esac
GCLOUD
# The consent screen of Google Drive, and the account that signed in.
cat >"$FOLDER/bin/rclone" <<'RCLONE'
#!/usr/bin/env bash
[[ "$1 $2" == 'config dump' ]] || exit 0
jq -n '{drive: {token: ({access_token: "made-up-access", refresh_token: "made-up-refresh"} | tojson)}}'
RCLONE
cat >"$FOLDER/bin/curl" <<'CURL'
#!/usr/bin/env bash
echo '{"user": {"emailAddress": "Admin@example.com"}}'
CURL
chmod +x "$FOLDER"/bin/*
export PATH="$FOLDER/bin:$PATH" STORE="$FOLDER/store"

versions() { ls "$STORE/$1" | wc -l | tr -d ' '; }
content() { cat "$STORE/$1"/*; }
value() { content "$1" | jq -r --arg key "$2" '.[$key] // "none"'; }
# Prints 1 if the command fails, 0 otherwise.
fails() { if "$@" >/dev/null 2>&1; then echo 0; else echo 1; fi; }
set_secret() { printf '%s' "$2" | "$SCRIPTS/set-secret.sh" made-up-project "$1"; }

# Characters that JSON or a shell could change.
readonly PASSWORD='made-up "p\ss" $word'
readonly PUBLIC_KEY="age1$(printf 'q%.0s' {1..58})"
readonly TOKEN='{"access_token":"made-up-access","refresh_token":"made-up-refresh"}'
setup() { "$SCRIPTS/gcp-setup.sh" made-up-project owner/repository test 2>&1; }

mkdir "$STORE"
output=$(printf '%s\n' jdbc:postgresql://host/base user "$PASSWORD" admin@example.com client-id client-secret \
  token-key age1wrong "$PUBLIC_KEY" 1-a.apps.googleusercontent.com GOCSPX-made-up | setup) ||
  { echo "$output"; exit 1; }
check "the setup makes two secrets" $'ramonage-backend\nramonage-backup' "$(ls "$STORE")"
check "with one version for the back end" 1 "$(versions ramonage-backend)"
check "and one for the backup" 1 "$(versions ramonage-backup)"
check "with the values of the back end" \
  'DEFAULT_ADMIN_EMAIL GOOGLE_CLIENT_ID GOOGLE_CLIENT_SECRET GOOGLE_CONTACTS_TOKEN_KEY spring.datasource.password spring.datasource.url spring.datasource.username' \
  "$(content ramonage-backend | jq -r 'keys | join(" ")')"
check "and those of the backup" \
  'BACKUP_PUBLIC_KEY DATABASE_PASSWORD DATABASE_URL DATABASE_USERNAME RCLONE_CONFIG_DRIVE_CLIENT_ID RCLONE_CONFIG_DRIVE_CLIENT_SECRET' \
  "$(content ramonage-backup | jq -r 'keys | join(" ")')"
check "keeps every character of a value" "$PASSWORD" "$(value ramonage-backend spring.datasource.password)"
check "asks again for a value without its form" "$PUBLIC_KEY" "$(value ramonage-backup BACKUP_PUBLIC_KEY)"
check "lets each account read its own secret only" \
  "ramonage-backend serviceAccount:ramonage-backend@made-up-project.iam.gserviceaccount.com
ramonage-backup serviceAccount:ramonage-backup@made-up-project.iam.gserviceaccount.com" "$(cat "$STORE.access")"
check "gives no access to the secrets of the whole project" 0 \
  "$(grep '^--project.* projects add-iam-policy-binding' "$STORE.log" | grep -c secretAccessor || true)"

before=$(cat "$STORE.count")
output+=$(setup </dev/null)
check "run again, asks for nothing and changes nothing" "$before" "$(cat "$STORE.count")"

output+=$("$SCRIPTS/authorize-backup-drive.sh" made-up-project 2>&1)
output+=$("$SCRIPTS/authorize-backup-drive.sh" made-up-project 2>&1)
check "keeps the access to Google Drive" "$TOKEN" "$(value ramonage-backup RCLONE_CONFIG_DRIVE_TOKEN | jq -c .)"
check "and one version, even when it is given again" 1 "$(versions ramonage-backup)"

output+=$(set_secret datasource-password "$PASSWORD-2" 2>&1)
check "changes a value for the back end" "$PASSWORD-2" "$(value ramonage-backend spring.datasource.password)"
check "and for the backup" "$PASSWORD-2" "$(value ramonage-backup DATABASE_PASSWORD)"
check "leaves the other values" client-secret "$(value ramonage-backend GOOGLE_CLIENT_SECRET)"
check "leaves one version" "1 1" "$(versions ramonage-backend) $(versions ramonage-backup)"

before=$(content ramonage-backend)
for command in "secrets versions add" "secrets versions list" "secrets versions access"; do
  check "fails when \"$command\" does" 1 "$(FAIL=$command fails set_secret google-client-id other)"
  if [[ $command != *add ]]; then continue; fi
  check "and keeps the previous version" "$before" "$(content ramonage-backend)"
done
check "never loses the previous values" "$before" "$(cat "$STORE/ramonage-backend/$(ls "$STORE/ramonage-backend" | sort -n | head -n 1)")"
check "refuses an unknown name" 1 "$(fails set_secret unknown value)"
check "refuses an empty value" 1 "$(fails set_secret google-client-id '')"

check "never prints a value" 0 "$(grep -cE 'made-up "p|made-up-(access|refresh)|client-secret$|GOCSPX-made-up' <<<"$output" || true)"
check "nor gives one to gcloud as an argument" 0 \
  "$(grep -cE 'made-up "p|made-up-(access|refresh)|GOCSPX|token-key' "$STORE.log" || true)"

((failures == 0))
