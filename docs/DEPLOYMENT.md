# Deployment

The app runs as two instances, test and production, each in its own Google Cloud and Firebase project, at no cost
within the free quotas:

| Part | Where | Test | Production |
| --- | --- | --- | --- |
| Front end | Firebase Hosting | <https://ramonage-betton-test.web.app> | <https://ramonage-betton.web.app> |
| Back end | Cloud Run, `europe-west1` (Belgium), service `ramonage-backend` | project `ramonage-betton-test` | project `ramonage-betton` |
| Background work | Cloud Tasks, queue `background`, same region | | |
| Database | Neon PostgreSQL 18, `aws-eu-central-1` (Frankfurt) | its own Neon project | its own Neon project |
| Daily work of the back end | asked for by the backup job, before the backup | | |
| Database backup | Cloud Run job `ramonage-backup`, started every night by Cloud Scheduler, same region; encrypted files in Google Drive | folder `ramonage-backups-test` | folder `ramonage-backups-production` |
| Secrets | Secret Manager, same region, secrets `ramonage-backend` and `ramonage-backup` | | |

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
3. **Data access:** add the scopes `https://www.googleapis.com/auth/contacts`,
   `https://www.googleapis.com/auth/calendar.app.created` and `https://www.googleapis.com/auth/gmail.send`.
4. **Clients:** "Create client", type "Web application", with the authorized redirect URIs
   `https://ramonage-betton-test.web.app/login/oauth2/code/google`,
   `https://ramonage-betton-test.web.app/login/oauth2/code/google-customer` and
   `https://ramonage-betton-test.web.app/oauth2/google-contacts/callback`. Keep its ID and secret for step 4.
5. For the Android app, also create a client of type "Android", as the README describes ("Google sign-in").
6. For the database backups, create a client of type "Desktop app", named `Ramonage Backup`. Keep its ID and secret
   for step 4. Its scope, `https://www.googleapis.com/auth/drive.file`, only reaches the files that the backup itself
   creates. As long as the app stays in "Testing" (point 2), the backups stop 7 days after each authorization: see
   "Access to Google Drive lost" [below](#database-backup).

### 4. Google Cloud setup

First, create the key pair of the backups, one per instance:

```sh
brew install age rclone jq
age-keygen -pq=false
```

`-pq=false` gives a classic key, short enough to be typed in a terminal. Keep the whole output in a password manager,
never in a file, in GitHub, in Google Cloud or in Google Drive: **without the private key (`AGE-SECRET-KEY-...`), no
backup can be read**. The script below asks only for the public key (`age1...`).

From the root of the repository:

```sh
gcloud config set project ramonage-betton-test
scripts/gcp-setup.sh ramonage-betton-test gbetton/ramonage-web test
```

The script enables the APIs, creates the image registry, the service accounts and their roles, the Cloud Tasks queue,
the nightly start of the backup, and GitHub's access, which only this repository's jobs in the instance's GitHub
environment can use. It then asks for each value, without showing the secret ones: the Neon JDBC URL, user and
password, the primary administrator's Google account, the OAuth client ID and secret, and a new key for the Google
Contacts access (`openssl rand -hex 32`, one per instance), then the public key and the OAuth client of the backups,
and the e-mail address to warn when a backup fails. It can be run again: it adds only what is missing.

It keeps the values in two secrets, each a JSON object that only its own service account can read: `ramonage-backend`,
which the back end receives as `SPRING_APPLICATION_JSON`, and `ramonage-backup`, which the backup job receives as
`BACKUP_SECRETS`. The database's are in both.

Then give the backups their access to Google Drive, signing in with the primary administrator's account, the one of
Google Contacts and Google Calendar; the script refuses any other:

```sh
scripts/authorize-backup-drive.sh ramonage-betton-test
```

Both scripts come before the deployment, which needs both secrets. On an instance already deployed, run them again
before merging a change that adds a value. Add a value to one of the two secrets (`scripts/instance-secrets.sh`), never
in a secret of its own, which would use up the free quota.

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

**Address of the emails:** they come from the primary administrator's Google account. To use another address, such as
`contact@<domain>`:

1. in Gmail, signed in with that account: "Settings", "Accounts", "Send mail as", add the address and confirm it. Gmail
   puts the account's own address in place of one that is not there;
2. set it on the instance, then deploy again. It is a public address, shown in the log of the deployment:

   ```sh
   gh variable set EMAIL_SENDER --env production --body <address>
   ```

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
4. Start a backup, `gcloud run jobs execute ramonage-backup --region europe-west1 --wait`: a file
   `ramonage-test-<date>.dump.age` reaches the folder in Google Drive. Restore it once, as described
   [below](#database-backup). The job's log shows "Asking the back end for its daily work", without a failure after it.

The back end's log: `gcloud run services logs read ramonage-backend --region europe-west1`, or "Cloud Run",
`ramonage-backend`, "Logs" in the console.

## Database backup

Every night at 4:30 (Paris time), the job `ramonage-backup` first asks the back end for its daily work, such as deleting
the old history. It then exports the database, encrypts the export, uploads it to Google Drive, then deletes for good
the backups older than 30 days ([`backup/backup.sh`](../backup/backup.sh)). When a step fails, no backup is deleted, and
an e-mail warns you. When only the daily work fails, the backup is made all the same, and the e-mail is sent too: the
job's log says which of the two failed. A failed job runs once more: two backups of the same night are then normal. The
files hold customers' data: do not share the folder.

**Start one by hand:** the command of step 7. **Read the log:** "Cloud Run", "Jobs", `ramonage-backup` in the console.

**Restore a backup:** always into a new, empty database, never over the one in use.

1. Download the file from Google Drive.
2. Create an empty PostgreSQL 18 database: a new Neon project, or a local one to only look at the data.
3. Decrypt and restore it, with the tools of PostgreSQL 18 (`brew install postgresql@18`; `pg_restore` is then in
   `$(brew --prefix postgresql@18)/bin`). Replace `<file>`, `<user>`, `<host>` and `<database>`. The private key and the
   password are asked for, and stay out of the history:

   ```sh
   read -rs "key?Private key: "; echo
   age --decrypt --identity <(print -r -- "$key") <file> |
     pg_restore --no-owner --no-privileges --exit-on-error --dbname "postgresql://<user>@<host>/<database>?sslmode=require"
   unset key
   ```

4. Compare a few tables with what you expect, for example the number of customers.
5. To use it for the instance, change the three `datasource-...` values, then deploy again (see "Later").

**Access to Google Drive lost** (the log says `invalid_grant`): run `scripts/authorize-backup-drive.sh` again. While
the app is in "Testing", Google ends the access after 7 days: run it every week, or the backups fail, with an e-mail
each time, until you do. The backups already in Google Drive stay there.

**On another host:** the image only needs a container host and a timer. Build it with `docker build backup`, and start
it every night with the variables listed at the top of `backup.sh`; the timer, the secrets and the e-mail are the only
parts that belong to Google Cloud.

## Later

- **Open or close the public site and the customer account:** sign in to the instance with the primary administrator's
  account, then use the switches of "Administrateurs", "Ouverture aux visiteurs". A change applies at once, to this
  instance only, without a deployment. A new instance is closed: its address leads to the administrators' app, and the
  back end refuses the routes of the public site and of the customers. The customer account is only open while the public
  site is too: closing the site also closes it, signs out the customers at their next request, and keeps its switch for
  when the site opens again.
- **Change a secret value:** `scripts/set-secret.sh ramonage-betton-test <name>`, then type the value; without a name,
  the script lists them. Then deploy again: the back end reads its values at start. The backup job reads them at each
  run. Never change a secret with `gcloud secrets versions add` or in the console: that replaces all its values, and
  keeps the previous version, which is billed. The script destroys it, once the new one is read back: a destroyed
  value cannot be recovered, so keep in a password manager the ones that you cannot create again.
- **Roll back:** in "Cloud Run", `ramonage-backend`, "Revisions", send all the traffic to an earlier revision; the
  registry keeps the 5 latest images. The database is never rolled back: a migration must work with the previous
  version of the back end.

## Move an instance to the two secrets

Only for an instance set up before #304, with one secret per value (`datasource-url`, `backup-drive-token`...) and a
back end whose account could read every secret of the project. In practice the test instance, once: then remove this
section.

1. If its billing was unlinked, link it again, and keep the Deploy workflow disabled for now.
2. From the root of the repository, copy the values, without typing them again, then set up the rest. If Google has
   deleted the old secrets, skip the loop: `gcp-setup.sh` asks for the values.

   ```sh
   project=ramonage-betton-test
   names=(datasource-url datasource-username datasource-password default-admin-email google-client-id
     google-client-secret google-contacts-token-key backup-public-key backup-drive-client-id
     backup-drive-client-secret backup-drive-token)
   for name in "${names[@]}"; do
     gcloud --project "$project" secrets versions access latest --secret "$name" | scripts/set-secret.sh "$project" "$name"
   done
   scripts/gcp-setup.sh "$project" gbetton/ramonage-web test
   scripts/authorize-backup-drive.sh "$project"
   ```

3. Enable the Deploy workflow (`gh workflow enable Deploy`), deploy, then sign in and run the backup job
   ([Check](#7-check)).
4. Only once both work, in the same terminal, delete the old secrets, which are billed, and the old access. Not before:
   the previous revision of the back end needs both to start, and can no longer be rolled back to afterwards.

   ```sh
   for name in "${names[@]}"; do gcloud --project "$project" secrets delete "$name" --quiet; done
   gcloud projects remove-iam-policy-binding "$project" --condition None --role roles/secretmanager.secretAccessor \
     --member "serviceAccount:ramonage-backend@$project.iam.gserviceaccount.com"
   ```
