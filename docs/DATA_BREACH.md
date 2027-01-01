# After a data breach

What to do when personal data was read, changed, lost or sent by someone who should not have been able to: a stolen
phone, a leaked password, a customer who sees another one's appointments, a file sent to the wrong person, a database
erased by mistake.

**The clock:** when people are at risk, the company tells the CNIL **within 72 hours** of being reasonably certain that
personal data was affected. Do not wait to know everything: what is missing is sent later.

1. [Write down the time, and keep the traces](#1-write-down-the-time-and-keep-the-traces)
2. [Stop the breach](#2-stop-the-breach)
3. [Find who is affected](#3-find-who-is-affected)
4. [Decide who to tell](#4-decide-who-to-tell)
5. [Tell the CNIL](#5-tell-the-cnil)
6. [Tell the customers](#6-tell-the-customers)
7. [Afterwards](#7-afterwards)

**Who does it:** this page names nobody. The person who tells the CNIL is named in the record of processing activities,
which the company keeps outside this public repository
([#222](https://github.com/gbetton/ramonage-web/issues/222)).

**This repository is public:** write nothing about a breach in an issue, a pull request or a commit before it is
stopped, and never who is affected.

**Keep it up to date:** a change that adds a secret, a way to sign in or a place where data is kept updates this page in
the same pull request.

In the commands, replace `<project>` with `ramonage-betton-test` or `ramonage-betton`. They need `gcloud`, signed in
([DEPLOYMENT.md](DEPLOYMENT.md#once)), and run from the root of the repository. The SQL goes in the
[Neon console](https://console.neon.tech): the project of the instance, then "SQL Editor".

## 1. Write down the time, and keep the traces

Write down when the breach was found, by whom, and what was seen. Then copy the logs, which Google Cloud deletes after
30 days, to a folder outside the repository, as they hold personal data:

```sh
gcloud logging read 'resource.type=("cloud_run_revision" OR "cloud_run_job")' --project <project> \
  --freshness 30d --format json > <folder>/logs.json
```

When a session may have been stolen, also keep the list of those open, before they are closed:

```sql
SELECT principal_name, to_timestamp(creation_time / 1000) AS opened, to_timestamp(last_access_time / 1000) AS last_used
FROM spring_session ORDER BY last_used DESC;
```

The name is the identifier of a customer, or, for an administrator, the long number of their Google account.

If the breach goes on, stop it first: the logs can wait, the customers cannot.

## 2. Stop the breach

| What happened | What to do first |
| --- | --- |
| Not known, or a fault in the app | [Stop the back end](#stop-the-back-end) |
| A fault in the customer space or the public site only | In "Administrateurs", "Ouverture aux visiteurs", close the customer account or the public site: every customer is signed out at their next request |
| The phone, the computer or the Google account of an administrator is in other hands | Remove them in "Administrateurs": their access ends at their next request. Closing the sessions is not enough, as the Android app opens a new one by itself. Then have them sign that device out of their [Google account](https://myaccount.google.com/device-activity), and change its password |
| The same, for the primary administrator, who cannot be removed | Sign the device out of the Google account and change its password, [stop the back end](#stop-the-back-end), then [close every session](#close-every-session) and [replace the Google access](#google-access-google-contacts-token-key) |
| A secret was seen | [Replace it](#replace-the-secrets). Stopping the back end does not stop someone who holds the password of the database |
| The Google Cloud, Neon or GitHub account was used by someone else | Change its password, end its other sessions, and delete the access keys and tokens that you do not know. Then [stop the back end](#stop-the-back-end) and [replace every secret](#replace-the-secrets) |
| Data was sent or shown to the wrong person | Stop sharing it, and have them confirm in writing that they deleted it |
| Data was erased or changed | [Stop the back end](#stop-the-back-end), then restore [a backup](DEPLOYMENT.md#database-backup) into a new database. Neon can also go back 6 hours |

### Stop the back end

```sh
gcloud run services update ramonage-backend --project <project> --region europe-west1 --scaling=0
```

The requests being answered end, and every other one is refused: neither the web app, the Android app nor the nightly
backup works until the back end is started again:

```sh
gcloud run services update ramonage-backend --project <project> --region europe-west1 --scaling=auto
```

It reads its secrets when it starts: no deployment is needed after replacing them while it is stopped.

### Close every session

```sql
DELETE FROM spring_session;
```

Everyone, administrators and customers, has to sign in again. An administrator signed in to the Android app does not
notice it: the app opens a new session with their Google account.

When the database or a backup was read, also cancel the passwords of the customers, which are only kept hashed, and the
links sent by email:

```sql
UPDATE customer_account SET password_hash = NULL;
DELETE FROM customer_link;
```

Each customer then chooses a new password with "Mot de passe oublié ?", or signs in with Google.

### Replace the secrets

[Stop the back end](#stop-the-back-end) first, replace what may have been seen, then start it again. When in doubt,
replace all four. `scripts/set-secret.sh` asks for the value without showing it, puts it in every secret that holds it,
and destroys the previous one.

| Secret | What it gives to who holds it |
| --- | --- |
| [`datasource-password`](#database-datasource-password) | The whole database |
| [`google-client-secret`](#google-sign-in-google-client-secret) | The means to pass for the app with Google; nothing by itself |
| [`google-contacts-token-key`](#google-access-google-contacts-token-key) | With a copy of the database: the contacts, the "Ramonage" calendar and the backups of the Google account of the instance, and emails sent in its name |
| [Private key of the backups](#backups-private-key), in the password manager only | With the files in Google Drive: the whole database, as it was in the last 30 days |

The other values of an instance are not secret: `datasource-url`, `datasource-username`, `default-admin-email`,
`google-client-id` and `backup-public-key` open nothing by themselves. Keep the same OAuth client, as the Android app
uses its ID too. Nothing else is stored: GitHub and the service accounts reach Google Cloud without a key.

#### Database: `datasource-password`

1. In Neon, "Postgres database", "Roles", "Reset password" in the menu of the role. Each branch has its own password: do
   it on every branch.
2. "Computes", "Restart compute" in the menu of the compute: until then, the connections already open stay open.
3. `scripts/set-secret.sh <project> datasource-password`

#### Google sign-in: `google-client-secret`

1. In the [Google Cloud console](https://console.cloud.google.com/auth/clients), project of the instance, open the
   client of type "Web application", then "Add secret".
2. `scripts/set-secret.sh <project> google-client-secret`
3. Once the back end is started again and you have signed in, disable then delete the old secret on the same page: it
   works until then.

#### Google access: `google-contacts-token-key`

1. Signed in to Google with the account of the primary administrator, open
   [the apps linked to it](https://myaccount.google.com/connections), choose "Ramonage Gestion", and remove its access:
   what was stolen no longer works, even with the key.
2. Delete the access kept in the database. **Without this step, the sign-in of the primary administrator ends in an
   error**, and Google is never asked for a new access: the back end cannot read with the new key what the old one
   encrypted.

   ```sql
   DELETE FROM google_contacts_account;
   ```

3. Make a new key and store it, without showing it:

   ```sh
   openssl rand -hex 32 | scripts/set-secret.sh <project> google-contacts-token-key
   ```

4. Once the back end is started again, sign in to the web app with that account, and tick every permission that Google
   asks for. Until then, no contact, appointment, email or backup reaches Google.

#### Backups: private key

1. Make a new pair, `age-keygen -pq=false`, and keep the whole output in the password manager.
2. `scripts/set-secret.sh <project> backup-public-key`
3. Once the back end is started again and its [Google access](#google-access-google-contacts-token-key) works, start a
   backup, and check that the new private key reads it
   ([DEPLOYMENT.md](DEPLOYMENT.md#database-backup)).
4. Only then, delete the older backups from Google Drive, and from its trash: the old key still reads them. Keep the old
   key for as long as you keep one of them.

#### Token of the code review

`CLAUDE_CODE_OAUTH_TOKEN`, in the secrets of the repository on GitHub, belongs to no instance and gives no access to the
data. To replace it: `claude setup-token`, then `gh secret set CLAUDE_CODE_OAUTH_TOKEN`.

### Start again

Start the back end once the cause is fixed, not only its effects, then follow
[the checks of a deployment](DEPLOYMENT.md#7-check).

## 3. Find who is affected

| What was reached | Who is affected |
| --- | --- |
| The account of a customer | That customer |
| The session of an administrator | Every customer, unless the logs show otherwise: the lists show them all |
| The database, or a backup with its private key | Everyone in it: customers, people who asked to be called back, administrators |
| The Google account of the primary administrator | Every customer: their contact details, appointments and notes are in its contacts and its calendar |
| A backup without its private key | Nobody, as it cannot be read |

[PERSONAL_DATA.md](PERSONAL_DATA.md#what-is-processed) says which data each of them has. The test instance only holds
made-up customers, but its administrators are real.

**What the traces tell:**

- **The requests**, for 30 days: "Logging" in the [Google Cloud console](https://console.cloud.google.com/logs), or the
  copy made in step 1. They give the time, the browser and the address asked for, with the identifier of each record
  opened (`/api/customers/<identifier>`), but not who was signed in. The IP address is the one of Google's proxy for who
  came through the site, and the real one only for who called the back end directly.
- **The history of the app**, for 6 months: who changed or deleted what. It does not tell who read.
- **The changes to Google Cloud**, for 400 days: who changed a setting, a right or a secret. Reading a secret leaves no
  trace by default.

  ```sh
  gcloud logging read 'log_id("cloudaudit.googleapis.com/activity")' --project <project> --freshness 400d
  ```

- **The emails about repeated attempts**: the IP address, the kind of attempt and the time.
- **The Google account**: its [recent security activity](https://myaccount.google.com/notifications).

The app keeps no trace of who reads the database directly. **When nothing proves that data was not read, count it as
read.** To count the people:

```sql
SELECT (SELECT count(*) FROM customer) AS customers,
       (SELECT count(*) FROM customer_account) AS customer_accounts,
       (SELECT count(*) FROM callback_request) AS callback_requests;
```

## 4. Decide who to tell

The company assesses the risk for the people, case by case: which data, how many people, how easily they are
recognized, and what could be done with it, such as a fraud by phone or a burglary while a date of visit is known.

| Risk for the people | Register of the company | CNIL, within 72 hours | People affected, as soon as possible |
| --- | --- | --- | --- |
| None: the data is encrypted and its key is safe, or it was erased and restored at once | Yes | No | No |
| A risk | Yes | Yes | No |
| A high risk | Yes | Yes | Yes |

**In doubt, tell the CNIL:** it says whether the people must be told. Even at a high risk, they need not be when the
data cannot be read by who took it, or when what was done since removes that risk. When reaching each of them would take
a disproportionate effort, a public message replaces it.

**The register** is internal, and kept with the record of processing activities, outside this repository. For every
breach, it holds the facts, the effects, what was done, and the reason when the CNIL or the people were not told.
The summary of the notification to the CNIL can serve as the entry.

A provider can also be the one that was breached: Google or Neon then tells the company, which still has to do all of
this itself.

## 5. Tell the CNIL

1. Open the CNIL's
   [online service](https://www.cnil.fr/fr/services-en-ligne/notifier-une-violation-de-donnees-personnelles).
   The page also offers a document to prepare the answers.
2. Send a first notification within 72 hours, with what is known:
   - what happened;
   - the kinds of people and of data, and about how many of each;
   - the likely consequences;
   - what was done to stop it and to limit its effects;
   - whom the CNIL can contact.
3. Send the rest in a second notification as soon as it is known, if possible within 72 hours too.
4. After the 72 hours, tell the CNIL all the same: the service asks for the reasons of the delay.

The CNIL acknowledges it by email, and comes back with questions or advice if it has any. After an attack, also file a
complaint with the police or the gendarmerie, and keep the traces of step 1 for them. [17Cyber](https://17cyber.gouv.fr)
helps the victims.

## 6. Tell the customers

Write to each of them, in plain words:

- what happened, and when;
- which of their data is concerned, and what could come of it;
- what was done since;
- what they should do: choose a new password, here and wherever they use the same one, and beware of calls and messages
  that quote their data;
- whom to contact: the address shown in the privacy policy.

Send one email to each, never one to all of them, which would show their addresses to one another: this would be another
breach. The app has no screen for it: send them from the mailbox of the company. Call or write to those without an email
address. To list them:

```sql
SELECT last_name, first_name, email, phone, address FROM customer ORDER BY last_name, first_name;
```

People who asked to be called back only left a phone number:

```sql
SELECT last_name, first_name, phone FROM callback_request;
```

## 7. Afterwards

- Complete the register, and the notification to the CNIL.
- Fix the cause, and add a test for it when it is in the code.
- Delete the copy of the logs once the CNIL and any investigation no longer need it.
- Correct this page with what was missing from it.

## Sources

Checked on 2027-01-01.

- CNIL: [notify a breach](https://www.cnil.fr/fr/services-en-ligne/notifier-une-violation-de-donnees-personnelles),
  [the rules to follow](https://www.cnil.fr/fr/violations-de-donnees-personnelles-les-regles-suivre),
  [manage incidents](https://www.cnil.fr/fr/securite-gerer-les-incidents-et-les-violations), and the
  [articles 33 and 34 of the GDPR](https://www.cnil.fr/fr/reglement-europeen-protection-donnees/chapitre4#Article33).
- Google: [disable a Cloud Run service](https://docs.cloud.google.com/run/docs/configuring/services/manual-scaling),
  [when it reads its secrets](https://docs.cloud.google.com/run/docs/configuring/services/secrets),
  [replace a client secret](https://support.google.com/cloud/answer/15549257),
  [remove the access of an app](https://support.google.com/accounts/answer/13533235).
- Neon: [replace a password after a leak](https://neon.com/docs/security/security-overview#rotate-credentials).
