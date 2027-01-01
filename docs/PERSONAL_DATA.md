# Personal data

The personal data that the app processes: why, on which legal basis, for how long, and who receives it. The company
fills in its record of processing activities from this page, and the privacy policy says the same in plain words. The
record itself is kept by the company, outside this public repository. After a data breach, follow
[DATA_BREACH.md](DATA_BREACH.md).

**Keep it up to date:** a change that adds a personal data, a recipient or a place where data is kept updates this page
in the same pull request. When the visitors or the customers are concerned, it also updates the text of the privacy
policy, under `privacy` in `frontend/src/i18n/locales/fr.json`, with the date shown under its title.

It describes the code of the `main` branch, for both instances. The test instance only holds made-up customers. What is
decided but not built yet is marked **planned**, with its issue.

## What is processed

"In place" means that the app deletes the data by itself today. The recipients are detailed [below](#who-receives-it).

| Data | Purpose | Legal basis | Kept for | Recipients |
| --- | --- | --- | --- | --- |
| **Callback requests:** last name, first name, phone number, town, services needed, insert types | Call back a visitor who asks for it | Steps taken at the person's request before a contract | 6 months after they are sent, handled or not, or until the customer created from them is deleted: in place | Google Cloud, Neon |
| **Customers:** name, phone number, email address, address and its position on the map, inserts, flue pipe and heating systems, notes | Know whom to visit, where, and for which appliances | Contract | 3 years after the last appointment or sign-in, or after the record was created if that is later, or until the customer or an administrator deletes it: in place | Google Cloud, Neon, Google Contacts, the address service, Google Maps |
| **Appointments:** customer, date, duration, services, notes, road to the next one | Plan the visits and the rounds | Contract | As long as the customer, and deleted with them: in place | Google Cloud, Neon, Google Calendar, the address service, Google Maps |
| **Appointment requests:** customer, services, one to three slots asked for, message, date sent, answer, with the address of the administrator who gave it and when | Let a customer ask for a visit | Steps taken at the person's request before a contract | As long as the customer, and deleted with them: in place | Google Cloud, Neon |
| **History** of the changes to the customers and appointments, and of their sending to Google: name of the customer, fields changed (not their values), dates of the appointment, administrator | Know who changed what, and correct a mistake | Legitimate interest: security and traceability | 6 months after the change, the older entries being deleted every night: in place. The name of a deleted customer leaves at once, with them: in place | Google Cloud, Neon |
| **Administrators:** Google address, name, who added them, their settings (including the address where their rounds start), the absences and their text, their name on what they changed | Give access to the app, and plan the rounds | Legitimate interest: run and secure the app | The access, until it is removed: in place. The settings, and their address on what they changed, stay after that: **no period decided** (#265) | Google Cloud, Neon, Google (sign-in), the address service |
| **Phones of the administrators:** Firebase installation ID of the Android app, Google address of the administrator, date it was registered | Tell them about a new request | Legitimate interest: answer the customers quickly | Until they sign out of the app, lose their access, or Firebase no longer knows the phone, which is found out at the next message: in place | Google Cloud, Neon, Firebase Cloud Messaging |
| **Sessions** of the administrators and of the customers: Google identity, or identifier of the customer, dates of the session | Stay signed in | Legitimate interest: secure the app | Ended after 30 minutes without use, the expired ones being deleted every night: in place | Google Cloud, Neon |
| **Technical logs:** see [below](#technical-logs) | Find failures and abuse | Legitimate interest: security | 30 days in Google Cloud, "a few months" in Firebase Hosting: in place | Google Cloud, Firebase |
| **Alerts on repeated attempts:** IP address, kind of attempt, time, and the customer if one is signed in; never what was typed | Tell the administrators of a possible attack | Legitimate interest: security | A day, then deleted the next night: in place. The email stays in the mailboxes of the administrators, and in the "Sent" folder of the connected account, until someone deletes it | Google Cloud, Neon, Gmail |
| **Customer accounts:** the email address of the record, password hash and last sign-in | Let customers follow their appointments and invoices | Contract | As long as the customer's record, and deleted with it, or once the record has another address. The hash of a link by email works for 1 hour, and is deleted the next night; an address typed to get a link, a customer's or not, is deleted within seconds: in place | Google Cloud, Neon, Google (sign-in), the email provider |
| **Invoices:** **planned** (#192, #194). Read from the invoicing tool, never stored by the app | Give customers their invoices | Legal obligation | 10 years from the end of the financial year, in the invoicing tool | The invoicing tool, Google Cloud |

The notes are free text: they must only hold what is factual and useful, since a customer reads them in the file of
their personal data, downloaded from their space (#199, #225).

### Why these periods

They were approved by the company ([#220](https://github.com/gbetton/ramonage-web/issues/220)).

- **Callback requests, 6 months from the sending:** enough to call back and agree on a visit. The CNIL allows at most
  3 years for a prospect
  ([commercial management, section 7](https://www.cnil.fr/sites/default/files/atoms/files/referentiel_traitements-donnees-caractere-personnel_gestion-activites-commerciales.pdf)).
- **Inactive customers and their account, 3 years** from the last appointment or sign-in, or from the creation of the
  record if that is later: the period of the same section. The CNIL finds 2 years proportionate for an inactive
  online account. The account is kept as long as the record, because it only gives access to that record: deleting it
  earlier would erase almost nothing, and would shut out a customer whose data is still there.
- **History, 6 months** from the change: the CNIL recommends
  [6 months to 1 year](https://www.cnil.fr/fr/la-cnil-publie-une-recommandation-relative-aux-mesures-de-journalisation)
  for logs.
- **Invoices, 10 years** from the end of the financial year: the legal period for accounting documents
  ([Service Public](https://entreprendre.service-public.gouv.fr/vosdroits/F10029)).

### What outlives a deletion

- **The backups** hold the deleted data until they are deleted themselves, after 30 days by default. A backup that is
  restored brings back what was deleted since: delete it again.
- **Neon** can go back 6 hours on its Free plan. It also keeps the previous versions of its storage files for
  [30 days](https://neon.com/docs/security/compliance), for its own recovery: the app cannot restore them.
- **The technical logs** keep for 30 days what they already hold, including a name that was searched (#263).
- **The history** still tells that a customer was deleted, when and by whom ("the customer", without more, when they did
  it, and "automatic" at the end of their period), and when their appointments were, without their name. The identifier
  it keeps leads to nobody once the record is gone, except in a backup.
- **Google Contacts and Google Calendar** are updated in the background, a few seconds later. When Google cannot be
  reached, or the account is no longer connected, the contact and the events stay until the app reaches it again.

## Who receives it

The app sells nothing, sends no advertising and measures no audience. The pages load nothing from another site: the
fonts, the pictures and the map come through the app, so these services never see the visitor's IP address. A visitor of
the public site gets no cookie; an administrator or a customer gets only the two that the sign-in needs (`__session`
and `XSRF-TOKEN`).

| Recipient | What it receives | Where it processes it | Data processing agreement |
| --- | --- | --- | --- |
| **Google Cloud** (Cloud Run, Cloud Tasks, Secret Manager, Cloud Logging) | Everything that goes through the back end, and the technical logs. The tasks hold no personal data | Belgium (`europe-west1`), except the logs, in a `global` storage without a chosen region | [Cloud Data Processing Addendum](https://cloud.google.com/terms/data-processing-addendum) |
| **Firebase Hosting** | Every request on its way to the back end, and the IP address of every visitor | Worldwide: [no region can be chosen](https://firebase.google.com/support/privacy#data_storage_and_processing_locations) | [Firebase Data Processing and Security Terms](https://firebase.google.com/terms/data-processing-terms) |
| **Firebase Cloud Messaging** | The installation ID of the phone of each administrator, and the kind of the new request, callback or appointment: nothing about the visitor or the customer | Worldwide: [no region can be chosen](https://firebase.google.com/support/privacy#data_storage_and_processing_locations) | [Firebase Data Processing and Security Terms](https://firebase.google.com/terms/data-processing-terms) |
| **Neon** (Databricks) | The whole database | Germany (Frankfurt, `aws-eu-central-1`); some [subprocessors](https://www.databricks.com/legal/databricks-subprocessors) are elsewhere, including the United States | [Databricks DPA](https://www.databricks.com/legal/dpa), part of the [Neon Platform Terms](https://neon.com/platform-terms) |
| **Google Contacts** | Name, phone number, email address, address and notes of each customer | Worldwide | Production: [Cloud Data Processing Addendum](https://workspace.google.com/terms/dpa_terms.html), once the instance uses a Google Workspace account (#340). **Missing** for a personal Google account, such as the one of the test instance |
| **Google Calendar** | Name, phone number and address of the customer, date and notes of each appointment | Worldwide | Same as Google Contacts |
| **Google Drive** | The nightly backups of the whole database, encrypted: Google does not hold the key. The app only reaches the files it creates there | Worldwide | Same as Google Contacts |
| **Google sign-in** | The Google account of the administrators, and of the customers who choose it, when they sign in | Worldwide | **Missing:** Google handles the account of each person under its own [privacy policy](https://policies.google.com/privacy) |
| **Address service** (IGN Géoplateforme, a French public body) | The addresses and towns typed, the customers' addresses, and the positions between which a road is measured, and the parts of the map shown; never a name nor a phone number, nor the IP address of the person | Not stated in its [terms](https://cartes.gouv.fr/cgu/) | **Missing:** the terms of this open service offer none |
| **Google Maps** | From the Android app, the address of a customer or the stops of a round, when the administrator opens the route in it | Worldwide | **Missing:** Google handles it under its own [privacy policy](https://policies.google.com/privacy) |
| **Gmail** | The email address of a customer, or of an administrator for an alert, and the text of the email, kept in the "Sent" folder of the connected account until someone deletes it | Worldwide | [Cloud Data Processing Addendum](https://workspace.google.com/terms/dpa_terms.html), once the instance uses a Google Workspace account (#340) |
| **Invoicing tool:** **planned**, not chosen (#219) | Name, contact details and invoices of the customers | To check when it is chosen: in the European Union | **Missing:** to get from the publisher of the tool (#219) |

**Outside the European Union:** Google relies on the
[EU-U.S. Data Privacy Framework](https://firebase.google.com/support/privacy) and on its agreement, Databricks on the
standard contractual clauses of its own.

The agreements of Google Cloud, Firebase, Google Workspace and Neon are part of their terms of service: whoever opens the
account accepts them, without a separate signature
([#221](https://github.com/gbetton/ramonage-web/issues/221)). They only cover the holder of the account, so the accounts
of production are opened in the company's name, and the company keeps a copy of each agreement
([#340](https://github.com/gbetton/ramonage-web/issues/340)).

The administrators see all the data in the app, on the web and on Android. The Android app keeps on the phone the
session and the account last signed in, both encrypted, but no customer. It uses the position of the car to draw the
map, and does not send it: only the parts of the map around it are asked for.

## Technical logs

- **Requests, in Google Cloud:** the date, the browser and the full address of each request, with the IP address of the
  proxy of Firebase Hosting, or the one of a client that calls the back end directly, without the site. The full address
  holds what is searched: the name of a customer in the list or the history, the postal address or the town typed in a
  form. It also holds the Google address of an administrator who is renamed or removed. What is sent in a form, such as a
  callback request, is not in it.
- **Back end, in Google Cloud:** the identifiers of the customers and appointments that could not be sent to Google,
  without their name or contact details, and the Google address of an account that is refused or signed out, but
  never the one of a customer. A message that could not be sent to a phone is logged without the identifier of the phone.
- **Firebase Hosting:** the IP addresses, [for a few months](https://firebase.google.com/support/privacy).
- **Limits against abuse:** the IP address of a client, the email address typed to sign in or to get a link, and the
  identifier of a customer who changes their phone number, are counted in memory only, for an hour at most. What is
  typed is never written.
- **Alert on repeated attempts:** the log tells which kind of attempt goes on far beyond a limit, without the IP
  address. The back end also remembers in memory, for a day at most, that it told of this address.
