#!/usr/bin/env bash
# Backs up a PostgreSQL database: exports it with pg_dump, encrypts the export with a public key, uploads it with
# rclone, then deletes the old backups. Stops at the first failure, so nothing is deleted unless the new backup is
# uploaded. The restore steps are in docs/DEPLOYMENT.md.
#
# First asks the back end for its daily work, when it has an address for it: one timer then starts both, and the backup
# no longer holds what was too old. The backup is made even when that work fails, and the script then fails at the end.
# Cloud Run then runs it once more (--max-retries): a second chance for that work, and a second backup, harmless.
#
# Then asks the back end for a temporary access to Google Drive, when it has an address for it: no lasting access is
# kept here. Without that access, no backup is made.
#
# Read from the environment:
#   DATABASE_URL        postgresql://<host>/<database>?sslmode=require, or the same as a JDBC URL, without the password
#   DATABASE_USERNAME, DATABASE_PASSWORD
#   BACKUP_INSTANCE     name of the instance, in the name of the files: test or production
#   BACKUP_PUBLIC_KEY   age public key (age1...); the private key is needed only to restore
#   BACKUP_DESTINATION  folder of the backups, as an rclone path: drive:<folder>, or a local folder
#   BACKUP_KEEP_DAYS    age from which a backup is deleted, 30 days by default
#   RCLONE_CONFIG_DRIVE_...  the "drive" remote of rclone, when the destination uses it
#   DAILY_WORK_URL        address of the daily work of the back end, https://<back end>/tasks/daily; none: not asked for
#   DRIVE_ACCESS_URL      address of the access to Google Drive, https://<back end>/tasks/backup-access; none: not asked
#                         for. It replaces RCLONE_CONFIG_DRIVE_TOKEN
#   BACK_END_TOKEN_URL    address that gives the ID token of these calls: the metadata server on Google Cloud
#   BACK_END_RETRY_SECONDS  wait before each of the 3 new attempts of a call, 30 by default
#   BACKUP_SECRETS      any of the variables above, as one JSON object, {"DATABASE_PASSWORD": "..."}: a single secret
#                       then holds them all. They replace the variables of the same name.
set -euo pipefail

if [[ -n ${BACKUP_SECRETS:-} ]]; then
  # Only the names above: another one, such as PATH, would change how this script runs. In base64, which keeps any
  # character of a value on its line. Without jq's own message, which can quote a value.
  if ! entries=$(jq -er 'to_entries | map(
      if (.key | test("^(DATABASE|BACKUP|RCLONE_CONFIG_DRIVE|DAILY_WORK|DRIVE_ACCESS|BACK_END)_[A-Z_]+$"))
        and (.value | type == "string")
      then "\(.key) \(.value | @base64)" else error("") end) | join("\n")' <<<"$BACKUP_SECRETS" 2>/dev/null); then
    echo "BACKUP_SECRETS must be a JSON object of the variables of this script, each with a text." >&2
    exit 2
  fi
  unset BACKUP_SECRETS
  while read -r name value; do
    [[ -z $name ]] || export "$name=$(base64 -d <<<"$value")"
  done <<<"$entries"
fi

: "${DATABASE_URL:?}" "${DATABASE_USERNAME:?}" "${DATABASE_PASSWORD:?}"
: "${BACKUP_INSTANCE:?}" "${BACKUP_PUBLIC_KEY:?}" "${BACKUP_DESTINATION:?}"
keep_days=${BACKUP_KEEP_DAYS:-30}
# Both end up in the choice of the files to delete.
if [[ ! $BACKUP_INSTANCE =~ ^[a-z]+$ || ! $keep_days =~ ^[1-9][0-9]*$ ]]; then
  echo "BACKUP_INSTANCE must be lowercase letters, and BACKUP_KEEP_DAYS a number of days." >&2
  exit 2
fi

daily_work_url=${DAILY_WORK_URL:-}
drive_access_url=${DRIVE_ACCESS_URL:-}
if [[ -n $daily_work_url || -n $drive_access_url ]]; then : "${BACK_END_TOKEN_URL:?}"; fi

umask 077
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# Never the configuration of the computer, when run by hand.
export RCLONE_CONFIG="$work/rclone.conf"

# ask_back_end <url> <seconds>: prints the answer of the back end, waited for so long at each attempt. The token is not
# in the arguments of a command.
ask_back_end() {
  local token request=(curl --fail --silent --show-error --max-time "$2" --retry 3 --retry-all-errors
    --retry-delay "${BACK_END_RETRY_SECONDS:-30}")
  token=$("${request[@]}" --header 'Metadata-Flavor: Google' "$BACK_END_TOKEN_URL") || return
  # An empty body, whose length is then sent: Google refuses a POST without one.
  "${request[@]}" --header @<(printf 'Authorization: Bearer %s\n' "$token") --data '' "$1"
}
# With the new attempts, at most 18 minutes for the work and 6 for the access, out of the 30 of the job.
daily_work_failed=0
if [[ -n $daily_work_url ]]; then
  echo "Asking the back end for its daily work"
  if ! ask_back_end "$daily_work_url" 240; then
    daily_work_failed=1
    echo "The daily work failed: making the backup all the same." >&2
  fi
fi

if [[ -n $drive_access_url ]]; then
  echo "Asking the back end for the access to Google Drive"
  # As rclone keeps it, without a lasting access. It is good for an hour, longer than this job. Never printed.
  if ! RCLONE_CONFIG_DRIVE_TOKEN=$(ask_back_end "$drive_access_url" 60 | jq -ce \
    '{access_token: (.accessToken | strings), token_type: "Bearer", expiry: (.expiresAt | strings)}' 2>/dev/null); then
    echo "The back end gave no access to Google Drive: no backup is made. The primary administrator must sign in to" \
      "the app and accept Google's consent; if that is done, see the log of the back end." >&2
    exit 1
  fi
  export RCLONE_CONFIG_DRIVE_TOKEN
fi

name="ramonage-$BACKUP_INSTANCE-$(date -u +%Y-%m-%dT%H-%M-%SZ).dump.age"

echo "Exporting the database"
PGUSER=$DATABASE_USERNAME PGPASSWORD=$DATABASE_PASSWORD \
  pg_dump --format custom --file "$work/dump" --dbname "${DATABASE_URL#jdbc:}"
# A readable export with data: an empty database is not worth a backup, and hides a mistake in the settings.
pg_restore --list "$work/dump" >"$work/contents"
if ! grep -q ' TABLE DATA ' "$work/contents"; then
  echo "The export holds no table." >&2
  exit 1
fi

echo "Encrypting the export"
age --encrypt --recipient "$BACKUP_PUBLIC_KEY" --output "$work/$name" "$work/dump"

# rclone compares the checksum of the uploaded file with the local one, and fails if they differ.
echo "Uploading $name ($(wc -c <"$work/$name") bytes)"
rclone copyto "$work/$name" "$BACKUP_DESTINATION/$name"

# Only the files named by this script, for this instance; for good, rather than kept in the trash of Drive.
echo "Deleting the backups older than $keep_days days"
rclone delete "$BACKUP_DESTINATION" --max-depth 1 --include "/ramonage-$BACKUP_INSTANCE-*Z.dump.age" \
  --min-age "${keep_days}d" --drive-use-trash=false

echo "Backup done"
if ((daily_work_failed)); then
  echo "The backup is made, but the daily work of the back end failed: see the log of the back end." >&2
  exit 1
fi
