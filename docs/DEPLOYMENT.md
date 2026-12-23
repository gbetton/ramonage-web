# Deployment

The app runs as two instances, test and production, each in its own Google Cloud and Firebase project, at no cost
within the free quotas:

| Part | Where | Test | Production |
| --- | --- | --- | --- |
| Front end | Firebase Hosting | <https://ramonage-betton-test.web.app> | <https://ramonage-betton.web.app> |
| Back end | Cloud Run, `europe-west1` (Belgium), service `ramonage-backend` | project `ramonage-betton-test` | project `ramonage-betton` |
| Background work | Cloud Tasks, queue `background`, same region | | |
| Database | Neon PostgreSQL 18, `aws-eu-central-1` (Frankfurt) | its own Neon project | its own Neon project |
| Secrets | Secret Manager, same region | | |

Firebase Hosting serves the front end and forwards `/api`, `/oauth2` and `/login/oauth2` to the back end
([`firebase.json`](../firebase.json)). The [Deploy workflow](../.github/workflows/deploy.yml) deploys the test
instance after every push on `main` whose CI passed, and the production instance when a version tag `vX.Y.Z` is
pushed on a commit of `main` whose CI passed, once you approve it. It reaches Google Cloud through Workload Identity
Federation: no key is stored in GitHub.

The choices behind this setup are in [CONVENTIONS.md](CONVENTIONS.md#technical-decisions) ("Hosting").

## Once

1. Install the Google Cloud CLI and sign in (the Firebase CLI is only used by the deployment, in GitHub Actions):

   ```sh
   brew install --cask google-cloud-sdk
   gcloud auth login
   ```

2. In the [Google Cloud console](https://console.cloud.google.com/billing), create a billing account (a card is
   needed, even for the free quotas), then a **budget** on it, for example 5 €, with e-mail alerts at 50 %, 90 % and
   100 %. A budget only warns: it never stops anything.

## For each instance

Do it all for the test instance first, check it, then again for production: replace `ramonage-betton-test` with
`ramonage-betton` and `test` with `production`.

### 1. Firebase and Google Cloud project

In the [Firebase console](https://console.firebase.google.com), "Create a project", with the project ID
`ramonage-betton-test` (click the ID under the name to set it), without Google Analytics. Then switch it to the
**Blaze** plan, on the billing account: Cloud Run and Firebase Hosting's forwarding need it. The Firebase project is
also the Google Cloud project.

### 2. Neon database

In [Neon](https://console.neon.tech), create a project in **AWS Europe Central 1 (Frankfurt)**, with
**PostgreSQL 18**. In "Connect", **turn "Connection pooling" off**: the back end needs a direct connection, as its
migrations and its background work take PostgreSQL locks that last for a whole session, which a pooled connection
does not keep. Keep the host, the database, the user and the password for step 4; the JDBC URL is
`jdbc:postgresql://<host>/<database>?sslmode=require`, without the user and the password. Never send them by
e-mail or in a chat: they go straight into Secret Manager.

### 3. Google sign-in

In the [Google Cloud console](https://console.cloud.google.com), project `ramonage-betton-test`, "Google Auth
Platform":

1. **Branding:** app name `Ramonage Gestion`, the same on both instances: nothing on the screens tells test from
   production. Support and contact e-mail: the primary administrator's.
2. **Audience:** "External", then **"Publish app"**, so that it is "In production": in "Testing", Google ends the
   Google Contacts access after 7 days. The app is not verified by Google: the consent screen says so, and the
   administrator continues through "Advanced". Verification is not needed for the few accounts that use it.
3. **Data access:** add the scopes `https://www.googleapis.com/auth/contacts` and
   `https://www.googleapis.com/auth/calendar.app.created`.
4. **Clients:** "Create client", type "Web application", with the authorized redirect URIs
   `https://ramonage-betton-test.web.app/login/oauth2/code/google` and
   `https://ramonage-betton-test.web.app/oauth2/google-contacts/callback`. Keep its ID and secret for step 4.
5. For the Android app, also create a client of type "Android", as the README describes ("Google sign-in").

### 4. Google Cloud setup

From the root of the repository:

```sh
gcloud config set project ramonage-betton-test
scripts/gcp-setup.sh ramonage-betton-test gbetton/ramonage-web test
```

The script enables the APIs, creates the image registry, the service accounts and their roles, the Cloud Tasks
queue, and GitHub's access, which only this repository's jobs in the instance's GitHub environment can use. It then
asks for each secret, without showing what you type: the Neon JDBC URL, user and password, the primary
administrator's Google account, the OAuth client ID and secret, and a new key for the Google Contacts access
(`openssl rand -hex 32`, one per instance). It can be run again: it adds only what is missing.

At the end, it prints the four GitHub variables of the instance.

### 5. GitHub environment

Create the environment, with the only refs it may deploy, and its variables, with the values the script printed.

For test, `main` only:

```sh
gh api -X PUT repos/gbetton/ramonage-web/environments/test --input - <<'JSON'
{"deployment_branch_policy": {"protected_branches": false, "custom_branch_policies": true}}
JSON
gh api -X POST repos/gbetton/ramonage-web/environments/test/deployment-branch-policies -f name=main -f type=branch
gh variable set GCP_PROJECT --env test --body ramonage-betton-test
gh variable set GCP_PROJECT_NUMBER --env test --body <number>
gh variable set GCP_WORKLOAD_IDENTITY_PROVIDER --env test --body <provider>
gh variable set GCP_DEPLOY_SERVICE_ACCOUNT --env test --body <account>
```

For production, the version tags only, and you as required reviewer: each deployment then waits for your approval.

```sh
gh api -X PUT repos/gbetton/ramonage-web/environments/production --input - <<JSON
{"deployment_branch_policy": {"protected_branches": false, "custom_branch_policies": true},
 "reviewers": [{"type": "User", "id": $(gh api user --jq .id)}]}
JSON
gh api -X POST repos/gbetton/ramonage-web/environments/production/deployment-branch-policies \
  -f 'name=v*.*.*' -f type=tag
```

Then set its four variables as above, with `--env production`.

### 6. Deploy

- **Test:** every push on `main` deploys it once CI passes, if it is still the latest commit of `main`. For the first time, run it by hand: "Actions",
  "Deploy", "Run workflow", from `main`.
- **Production:** tag a commit of `main` whose CI passed, with the next version:

  ```sh
  git fetch origin
  git tag v1.0.0 origin/main
  git push origin v1.0.0
  ```

  The tag gives the version that the back end shows (`/api/status`), here `1.0.0`; the test instance shows `dev`.
  The workflow checks that the commit is on `main` and that its CI passed, then waits for your approval: "Actions",
  "Deploy", "Review deployments", "Approve and deploy". A tag on another commit, or before its CI has passed, is
  refused: wait for the CI, then "Re-run all jobs".

The first deployment of an instance creates its Cloud Run service; its database is set up by the back end at its
first start.

### 7. Check

1. Open `https://ramonage-betton-test.web.app` and sign in with the primary administrator's account.
2. On the history page, connect Google Contacts, then add a customer: it reaches the contacts within a few seconds,
   and an appointment the "Ramonage" calendar.
3. Open the route of a day with an appointment: the addresses are located on the map.

The back end's log: `gcloud run services logs read ramonage-backend --region europe-west1`, or "Cloud Run",
`ramonage-backend`, "Logs" in the console.

## Later

- **Change a secret:** `gcloud secrets versions add <name> --data-file -`, type the value, end with Ctrl-D, then
  deploy again: the back end reads its secrets at start.
- **Roll back:** in "Cloud Run", `ramonage-backend`, "Revisions", send all the traffic to an earlier revision; the
  registry keeps the 5 latest images. The database is never rolled back: a migration must work with the previous
  version of the back end.
