# The secrets of an instance in Secret Manager: one JSON object for the back end, one for the backup job, so that the
# test and production instances together stay within its 6 free versions (docs/DEPLOYMENT.md). To be
# sourced, with "project" set. Needs gcloud and jq.
#
# The values never go through the arguments of a command, which every user of the computer can list.
# shellcheck shell=bash

readonly BACKEND_SECRET=ramonage-backend
readonly BACKUP_SECRET=ramonage-backup
# Where everything of an instance is, its secrets included: also read by gcp-setup.sh.
readonly INSTANCE_REGION=europe-west1
# Every value of an instance, by the name that the scripts and the documentation give it.
readonly SECRET_VALUES="datasource-url datasource-username datasource-password default-admin-email google-client-id \
google-client-secret google-contacts-token-key backup-public-key backup-drive-client-id backup-drive-client-secret \
backup-drive-token"

# secret_key <secret> <name>: the key of a value in a secret, or nothing when the secret does not hold it. The back
# end's are Spring properties (SPRING_APPLICATION_JSON), the backup's the variables of backup/backup.sh.
secret_key() {
  case "$1 $2" in
    "$BACKEND_SECRET datasource-url") echo spring.datasource.url ;;
    "$BACKEND_SECRET datasource-username") echo spring.datasource.username ;;
    "$BACKEND_SECRET datasource-password") echo spring.datasource.password ;;
    "$BACKEND_SECRET default-admin-email") echo DEFAULT_ADMIN_EMAIL ;;
    "$BACKEND_SECRET google-client-id") echo GOOGLE_CLIENT_ID ;;
    "$BACKEND_SECRET google-client-secret") echo GOOGLE_CLIENT_SECRET ;;
    "$BACKEND_SECRET google-contacts-token-key") echo GOOGLE_CONTACTS_TOKEN_KEY ;;
    "$BACKUP_SECRET datasource-url") echo DATABASE_URL ;;
    "$BACKUP_SECRET datasource-username") echo DATABASE_USERNAME ;;
    "$BACKUP_SECRET datasource-password") echo DATABASE_PASSWORD ;;
    "$BACKUP_SECRET backup-public-key") echo BACKUP_PUBLIC_KEY ;;
    "$BACKUP_SECRET backup-drive-client-id") echo RCLONE_CONFIG_DRIVE_CLIENT_ID ;;
    "$BACKUP_SECRET backup-drive-client-secret") echo RCLONE_CONFIG_DRIVE_CLIENT_SECRET ;;
    "$BACKUP_SECRET backup-drive-token") echo RCLONE_CONFIG_DRIVE_TOKEN ;;
  esac
}

# secrets_of <name>: the secrets that hold a value. Fails for an unknown name.
secrets_of() {
  local secret found=1
  for secret in "$BACKEND_SECRET" "$BACKUP_SECRET"; do
    if [[ -n $(secret_key "$secret" "$1") ]]; then
      echo "$secret"
      found=0
    fi
  done
  return "$found"
}

# valid_value <name> <value>: whether a value has the form expected for its name, when that form is known.
valid_value() {
  local pattern=.
  case $1 in
    # A classic key: a post-quantum one (age1pq1...) is longer than a line typed in the macOS terminal.
    backup-public-key) pattern='^age1[0-9a-z]{58}$' ;;
    backup-drive-client-id) pattern='^[0-9]+-[0-9a-z]+\.apps\.googleusercontent\.com$' ;;
    backup-drive-client-secret) pattern='^GOCSPX-[A-Za-z0-9_-]+$' ;;
  esac
  [[ $2 =~ $pattern ]]
}

secret_gcloud() { gcloud --project "$project" --quiet secrets "$@"; }

create_secret() {
  secret_gcloud describe "$1" >/dev/null 2>&1 ||
    secret_gcloud create "$1" --replication-policy user-managed --locations "$INSTANCE_REGION"
}

# read_secret <secret>: its JSON object, empty when it has no value yet. A secret that cannot be read is a failure,
# never an empty object: the next change would then erase its other values.
read_secret() {
  local versions content
  versions=$(secret_gcloud versions list "$1" --filter 'state!=DESTROYED' --format 'value(name.basename())') || return
  if [[ -z $versions ]]; then
    echo '{}'
    return
  fi
  content=$(secret_gcloud versions access latest --secret "$1") || return
  # Without jq's own message, which can quote the content.
  if ! jq -e 'type == "object"' <<<"$content" >/dev/null 2>&1; then
    echo "$1 does not hold a JSON object." >&2
    return 1
  fi
  printf '%s\n' "$content"
}

# write_secret <secret> <content>: adds the content as a new version, reads it back, and only then destroys the
# previous ones: a disabled version is billed like an enabled one.
write_secret() {
  local added stored versions version
  added=$(printf '%s' "$2" | secret_gcloud versions add "$1" --data-file - --format 'value(name.basename())') || return
  # Read by its number: "latest" could be another one, added at the same time.
  stored=$(secret_gcloud versions access "${added:?}" --secret "$1") || return
  if [[ $stored != "$2" ]]; then
    echo "$1: the new version is not the one sent. The previous ones are kept." >&2
    return 1
  fi
  versions=$(secret_gcloud versions list "$1" --filter 'state!=DESTROYED' --format 'value(name.basename())') || return
  for version in $versions; do
    if [[ $version != "$added" ]]; then
      secret_gcloud versions destroy "$version" --secret "$1" >/dev/null || return
    fi
  done
}

# get_value <name>: a value, from the first secret that holds it. Fails when it is not set.
get_value() {
  local secret content
  secret=$(secrets_of "$1") || return
  secret=${secret%%$'\n'*}
  content=$(read_secret "$secret") || return
  jq -er --arg key "$(secret_key "$secret" "$1")" '.[$key] // empty' <<<"$content"
}

# has_value <name>: whether every secret that holds this value has the same one, in the expected form.
has_value() {
  local secret content value previous=
  for secret in $(secrets_of "$1"); do
    # Stops the script: a secret that cannot be read must not be asked for again as if it were missing.
    content=$(read_secret "$secret") || exit 1
    value=$(jq -r --arg key "$(secret_key "$secret" "$1")" '.[$key] // empty' <<<"$content")
    valid_value "$1" "$value" || return 1
    [[ -z $previous || $value == "$previous" ]] || return 1
    previous=$value
  done
}

# set_value <name> <value>: changes a value in every secret that holds it, and leaves their other values as they are.
set_value() {
  local secret content
  if ! valid_value "$1" "$2"; then
    echo "$1: this is not the expected value." >&2
    return 1
  fi
  for secret in $(secrets_of "$1"); do
    create_secret "$secret" || return
    content=$(read_secret "$secret") || return
    content=$(VALUE=$2 jq -c --arg key "$(secret_key "$secret" "$1")" '.[$key] = env.VALUE' <<<"$content") || return
    write_secret "$secret" "$content" || return
  done
  echo "$1: set"
}
