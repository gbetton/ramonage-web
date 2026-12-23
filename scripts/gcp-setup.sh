#!/usr/bin/env bash
# Sets up the Google Cloud project of an instance for its deployment by GitHub Actions: the APIs, the image
# registry, the service accounts and their roles, the Cloud Tasks queue, GitHub's access without a key (Workload
# Identity Federation), and the secrets, whose values it asks for without showing them. Can be run again: it only
# adds what is missing, and asks only for the secrets without a value. See docs/DEPLOYMENT.md.
#
# Usage: scripts/gcp-setup.sh <project> <owner/repository> <instance>
#   scripts/gcp-setup.sh ramonage-betton-test gbetton/ramonage-web test
set -euo pipefail

if [[ $# -ne 3 || ! $3 =~ ^(test|production)$ ]]; then
  echo "Usage: $0 <project> <owner/repository> test|production" >&2
  exit 2
fi
project=$1
repository=$2
instance=$3
region=europe-west1

gc() { gcloud --project "$project" --quiet "$@"; }
exists() { gc "$@" >/dev/null 2>&1; }
step() { printf '\n== %s\n' "$1"; }

number=$(gcloud projects describe "$project" --format='value(projectNumber)')
backend="ramonage-backend@$project.iam.gserviceaccount.com"
tasks="ramonage-tasks@$project.iam.gserviceaccount.com"
deployer="github-deploy@$project.iam.gserviceaccount.com"

step "APIs"
gc services enable run.googleapis.com artifactregistry.googleapis.com cloudtasks.googleapis.com \
  secretmanager.googleapis.com iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com \
  cloudresourcemanager.googleapis.com firebasehosting.googleapis.com people.googleapis.com \
  calendar-json.googleapis.com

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
  github-deploy:"Deployment by GitHub Actions"; do
  name=${account%%:*}
  if ! exists iam service-accounts describe "$name@$project.iam.gserviceaccount.com"; then
    gc iam service-accounts create "$name" --display-name "${account#*:}"
  fi
done

step "Roles"
role() { gc projects add-iam-policy-binding "$project" --member "serviceAccount:$1" --role "$2" --condition None >/dev/null; }
# The back end reads its secrets and creates the tasks, each with an ID token of the tasks' account.
role "$backend" roles/secretmanager.secretAccessor
role "$backend" roles/cloudtasks.enqueuer
gc iam service-accounts add-iam-policy-binding "$tasks" --member "serviceAccount:$backend" \
  --role roles/iam.serviceAccountUser >/dev/null
# GitHub Actions pushes the image, deploys the back end as its account, and deploys the front end.
role "$deployer" roles/run.admin
role "$deployer" roles/artifactregistry.writer
role "$deployer" roles/firebasehosting.admin
role "$deployer" roles/serviceusage.serviceUsageConsumer
gc iam service-accounts add-iam-policy-binding "$backend" --member "serviceAccount:$deployer" \
  --role roles/iam.serviceAccountUser >/dev/null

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
# Asked for without being shown, and sent to Secret Manager only: never written to a file or to the history.
secret() {
  local name=$1 what=$2 value
  if ! exists secrets describe "$name"; then
    gc secrets create "$name" --replication-policy user-managed --locations "$region"
  fi
  if [[ -n $(gc secrets versions list "$name" --filter state=enabled --limit 1 --format 'value(name)') ]]; then
    echo "$name: already set"
    return
  fi
  read -rsp "$what ($name): " value
  echo
  printf '%s' "$value" | gc secrets versions add "$name" --data-file - >/dev/null
  echo "$name: set"
}
secret datasource-url "JDBC URL of the Neon database, direct connection (jdbc:postgresql://<host>/<database>?sslmode=require)"
secret datasource-username "User of the Neon database"
secret datasource-password "Password of the Neon database"
secret default-admin-email "Google account of the primary administrator"
secret google-client-id "Client ID of the instance's Google OAuth client"
secret google-client-secret "Client secret of the instance's Google OAuth client"
secret google-contacts-token-key "Key of the Google Contacts access (openssl rand -hex 32)"

step "GitHub variables of the environment"
cat <<EOF
GCP_PROJECT=$project
GCP_PROJECT_NUMBER=$number
GCP_WORKLOAD_IDENTITY_PROVIDER=projects/$number/locations/global/workloadIdentityPools/github/providers/github
GCP_DEPLOY_SERVICE_ACCOUNT=$deployer
EOF
