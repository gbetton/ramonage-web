#!/usr/bin/env bash
# Gives the backup job of an instance its access to Google Drive: opens Google's consent screen in the browser, then
# keeps the token in Secret Manager, without showing it. Only the instance's Google account is accepted, the one of
# Google Contacts and Google Calendar. To run once scripts/gcp-setup.sh has set the OAuth client of
# the backups, and again if Google ends the access. Needs rclone, jq, curl and gcloud. See docs/DEPLOYMENT.md.
#
# Usage: scripts/authorize-backup-drive.sh <project>
#   scripts/authorize-backup-drive.sh ramonage-betton-test
set -euo pipefail

if [[ $# -ne 1 ]]; then
  echo "Usage: $0 <project>" >&2
  exit 2
fi
project=$1

secret() { gcloud --project "$project" secrets versions access latest --secret "$1"; }

umask 077
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# In a temporary file: the rclone configuration of this computer stays as it is.
export RCLONE_CONFIG="$work/rclone.conf"
# Assigned before the export, so that a secret that cannot be read stops the script.
client_id=$(secret backup-drive-client-id)
client_secret=$(secret backup-drive-client-secret)
account=$(secret default-admin-email | tr "[:upper:]" "[:lower:]")
# Through the environment rather than the arguments, which every user of the computer can list.
export RCLONE_DRIVE_CLIENT_ID=$client_id RCLONE_DRIVE_CLIENT_SECRET=$client_secret

echo "In the browser, sign in with $account."
rclone config create drive drive scope=drive.file >/dev/null
token=$(rclone config dump | jq -er '.drive.token | select(fromjson.refresh_token)') || {
  echo "Google gave no lasting access: nothing was changed." >&2
  exit 1
}
# The header goes through a file descriptor, never in the arguments.
signed_in=$(curl --silent --show-error --fail \
  --config <(jq -r '"header = \"Authorization: Bearer \(.access_token)\""' <<<"$token") \
  'https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)' |
  jq -er '.user.emailAddress | ascii_downcase')
if [[ $signed_in != "$account" ]]; then
  echo "$signed_in was used, but this instance uses $account: nothing was changed. Run the script again." >&2
  exit 1
fi
printf '%s' "$token" | gcloud --project "$project" --quiet secrets versions add backup-drive-token --data-file - \
  >/dev/null
echo "backup-drive-token: set"
