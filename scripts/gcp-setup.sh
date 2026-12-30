#!/usr/bin/env bash
# Sets up the Google Cloud project of an instance for its deployment by GitHub Actions: the APIs, the image
# registry, the service accounts and their roles, the Cloud Tasks queue, GitHub's access without a key (Workload
# Identity Federation), the secrets, whose values it asks for without showing them, and the nightly start of the
# database backup with the alert on its failures. Can be run again: it only adds what is missing, and asks only for
# the values that are not set. Needs gcloud and jq. See docs/DEPLOYMENT.md.
#
# Usage: scripts/gcp-setup.sh <project> <owner/repository> <instance>
#   scripts/gcp-setup.sh ramonage-betton-test gbetton/ramonage-web test
set -euo pipefail
source "$(dirname "$0")/instance-secrets.sh"

if [[ $# -ne 3 || ! $3 =~ ^(test|production)$ ]]; then
  echo "Usage: $0 <project> <owner/repository> test|production" >&2
  exit 2
fi
project=$1
repository=$2
instance=$3
region=$INSTANCE_REGION

gc() { gcloud --project "$project" --quiet "$@"; }
exists() { gc "$@" >/dev/null 2>&1; }
step() { printf '\n== %s\n' "$1"; }

number=$(gcloud projects describe "$project" --format='value(projectNumber)')
backend="ramonage-backend@$project.iam.gserviceaccount.com"
tasks="ramonage-tasks@$project.iam.gserviceaccount.com"
deployer="github-deploy@$project.iam.gserviceaccount.com"
backup="ramonage-backup@$project.iam.gserviceaccount.com"

step "APIs"
gc services enable run.googleapis.com artifactregistry.googleapis.com cloudtasks.googleapis.com \
  secretmanager.googleapis.com iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com \
  cloudresourcemanager.googleapis.com firebasehosting.googleapis.com people.googleapis.com \
  calendar-json.googleapis.com gmail.googleapis.com drive.googleapis.com cloudscheduler.googleapis.com \
  monitoring.googleapis.com logging.googleapis.com fcm.googleapis.com

step "Image registry (keeps the 5 latest images)"
if ! exists artifacts repositories describe ramonage --location "$region"; then
  gc artifacts repositories create ramonage --repository-format docker --location "$region" \
    --description "Images of the back end"
fi
policy=$(mktemp)
trap 'rm -f "$policy"' EXIT
cat >"$policy" <<'JSON'
[
  {"name": "keep-latest", "action": {"type": "Keep"}, "mostRecentVersions": {"keepCount": 5}},
  {"name": "delete-others", "action": {"type": "Delete"}, "condition": {"tagState": "any"}}
]
JSON
gc artifacts repositories set-cleanup-policies ramonage --location "$region" --policy "$policy" --no-dry-run

step "Service accounts"
for account in ramonage-backend:"Back end on Cloud Run" ramonage-tasks:"Cloud Tasks calls to the back end" \
  github-deploy:"Deployment by GitHub Actions" ramonage-backup:"Database backup"; do
  name=${account%%:*}
  if ! exists iam service-accounts describe "$name@$project.iam.gserviceaccount.com"; then
    gc iam service-accounts create "$name" --display-name "${account#*:}"
  fi
done

step "Roles"
role() { gc projects add-iam-policy-binding "$project" --member "serviceAccount:$1" --role "$2" --condition None >/dev/null; }
# The back end creates the tasks, each with an ID token of the tasks' account.
role "$backend" roles/cloudtasks.enqueuer
gc iam service-accounts add-iam-policy-binding "$tasks" --member "serviceAccount:$backend" \
  --role roles/iam.serviceAccountUser >/dev/null
# It also tells the administrators' phones about the new requests.
role "$backend" roles/firebasecloudmessaging.admin
# GitHub Actions pushes the image, deploys the back end as its account, and deploys the front end.
role "$deployer" roles/run.admin
role "$deployer" roles/artifactregistry.writer
role "$deployer" roles/firebasehosting.admin
role "$deployer" roles/serviceusage.serviceUsageConsumer
for account in "$backend" "$backup"; do
  gc iam service-accounts add-iam-policy-binding "$account" --member "serviceAccount:$deployer" \
    --role roles/iam.serviceAccountUser >/dev/null
done
# The backup's account has no role on the project: it reads only its secret (below), and starts only its own job, a
# right given by the deploy workflow once the job exists.

step "Cloud Tasks queue (one task at a time, tried again for a day)"
queue=(--max-concurrent-dispatches 1 --max-attempts -1 --max-retry-duration 86400s --min-backoff 10s
  --max-backoff 600s)
if exists tasks queues describe background --location "$region"; then
  gc tasks queues update background --location "$region" "${queue[@]}" >/dev/null
else
  gc tasks queues create background --location "$region" "${queue[@]}"
fi

step "GitHub access without a key (Workload Identity Federation)"
if ! exists iam workload-identity-pools describe github --location global; then
  gc iam workload-identity-pools create github --location global --display-name "GitHub Actions"
fi
# Only the jobs of this repository in the instance's GitHub environment, whose rules allow only main (test) or the
# version tags with an approval (production): neither a fork nor a pull request can deploy. Updated when it exists,
# so that a change here reaches the projects already set up.
provider=(
  --location global --workload-identity-pool github
  --attribute-mapping google.subject=assertion.sub,attribute.repository=assertion.repository,attribute.environment=assertion.environment
  --attribute-condition "assertion.repository == '$repository' && assertion.environment == '$instance'"
)
if exists iam workload-identity-pools providers describe github --location global --workload-identity-pool github; then
  gc iam workload-identity-pools providers update-oidc github "${provider[@]}" >/dev/null
else
  gc iam workload-identity-pools providers create-oidc github "${provider[@]}" \
    --issuer-uri https://token.actions.githubusercontent.com
fi
gc iam service-accounts add-iam-policy-binding "$deployer" --role roles/iam.workloadIdentityUser \
  --member "principalSet://iam.googleapis.com/projects/$number/locations/global/workloadIdentityPools/github/attribute.repository/$repository" \
  >/dev/null

step "Secrets"
# Each account reads its own secret, and no other. On an instance set up before #304, the back end's still reads them
# all, which its revision in service needs: docs/DEPLOYMENT.md ("Move an instance to the two secrets") ends that.
create_secret "$BACKEND_SECRET"
create_secret "$BACKUP_SECRET"
gc secrets add-iam-policy-binding "$BACKEND_SECRET" --member "serviceAccount:$backend" \
  --role roles/secretmanager.secretAccessor >/dev/null
gc secrets add-iam-policy-binding "$BACKUP_SECRET" --member "serviceAccount:$backup" \
  --role roles/secretmanager.secretAccessor >/dev/null

# Asked for without being shown, and sent to Secret Manager only: never written to a file or to the history. Asked for
# again when the answer has not the expected form. Shown when typed if "shown" is given.
secret() {
  local name=$1 what=$2 shown=${3:-} value
  if has_value "$name"; then
    echo "$name: already set"
    return
  fi
  while true; do
    if [[ $shown == shown ]]; then
      read -rp "$what ($name): " value
    else
      read -rsp "$what ($name): " value
      echo
    fi
    valid_value "$name" "$value" && break
    echo "This is not the expected value: try again."
  done
  set_value "$name" "$value"
}
secret datasource-url "JDBC URL of the Neon database, direct connection (jdbc:postgresql://<host>/<database>?sslmode=require)"
secret datasource-username "User of the Neon database"
secret datasource-password "Password of the Neon database"
secret default-admin-email "Google account of the primary administrator"
secret google-client-id "Client ID of the instance's Google OAuth client"
secret google-client-secret "Client secret of the instance's Google OAuth client"
secret google-contacts-token-key "Key of the Google Contacts access (openssl rand -hex 32)"
secret backup-public-key "Public key of the backups (age1..., 62 characters)" shown
secret backup-drive-client-id "Client ID of the instance's OAuth client of type Desktop app, for the backups" shown
secret backup-drive-client-secret "Client secret of the same OAuth client (GOCSPX-...)"
# The last value, backup-drive-token, comes from scripts/authorize-backup-drive.sh.

step "Nightly backup (the job itself is deployed by GitHub Actions)"
# Never between 2 and 3 a.m., an hour that the clock changes skip or repeat, nor during Neon's maintenance.
schedule=(--location "$region" --schedule "30 4 * * *" --time-zone Europe/Paris --http-method POST
  --uri "https://run.googleapis.com/v2/projects/$project/locations/$region/jobs/ramonage-backup:run"
  --oauth-service-account-email "$backup" --max-retry-attempts 3)
if exists scheduler jobs describe ramonage-backup --location "$region"; then
  gc scheduler jobs update http ramonage-backup "${schedule[@]}" >/dev/null
else
  gc scheduler jobs create http ramonage-backup "${schedule[@]}" >/dev/null
fi

step "E-mail when a backup fails"
alert="Database backup failed"
# The first beta command installs its component, with messages on the standard output: not in the value read below.
gc beta monitoring channels list >/dev/null
channel=$(gc beta monitoring channels list --filter "displayName=\"$alert\"" --limit 1 --format 'value(name)')
if [[ -z $channel ]]; then
  read -rp "E-mail address to warn when a backup fails: " email
  channel=$(gc beta monitoring channels create --display-name "$alert" --type email \
    --channel-labels "email_address=$email" --format 'value(name)')
fi
if [[ -z $(gc monitoring policies list --filter "displayName=\"$alert\"" --limit 1 --format 'value(name)') ]]; then
  # The job that fails, or Cloud Scheduler that cannot start it.
  cat >"$policy" <<JSON
{
  "displayName": "$alert",
  "combiner": "OR",
  "conditions": [{
    "displayName": "Error of the backup job or of its start",
    "conditionMatchedLog": {
      "filter": "severity>=ERROR AND ((resource.type=\"cloud_run_job\" AND resource.labels.job_name=\"ramonage-backup\") OR (resource.type=\"cloud_scheduler_job\" AND resource.labels.job_id=\"ramonage-backup\"))"
    }
  }],
  "alertStrategy": {"notificationRateLimit": {"period": "3600s"}, "autoClose": "86400s"},
  "documentation": {"content": "The nightly backup of the database of $project failed: see its log in Cloud Run, Jobs, ramonage-backup.", "mimeType": "text/markdown"},
  "notificationChannels": ["$channel"]
}
JSON
  gc monitoring policies create --policy-from-file "$policy" >/dev/null
fi

step "GitHub variables of the environment"
cat <<EOF
GCP_PROJECT=$project
GCP_PROJECT_NUMBER=$number
GCP_WORKLOAD_IDENTITY_PROVIDER=projects/$number/locations/global/workloadIdentityPools/github/providers/github
GCP_DEPLOY_SERVICE_ACCOUNT=$deployer
EOF
