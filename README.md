# Ramonage web

[![Back end coverage](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fgbetton%2Framonage-web%2Fbadges%2Fbackend-coverage.json)](https://github.com/gbetton/ramonage-web/actions/workflows/ci.yml?query=branch%3Amain)
[![Front end coverage](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fgbetton%2Framonage-web%2Fbadges%2Ffrontend-coverage.json)](https://github.com/gbetton/ramonage-web/actions/workflows/ci.yml?query=branch%3Amain)

Web app (back end, front end and API) for chimney sweeping.

Contributions follow [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/CONVENTIONS.md](docs/CONVENTIONS.md).

## Development

Requirements: a JDK 17 or later to run Gradle (it downloads JDK 25 for the build), Node.js 26 (see
`frontend/.nvmrc`) and Docker, for the local PostgreSQL and the integration tests.

Before the first start, set up the Google sign-in (see below), then:

```sh
./gradlew :backend:bootRun          # back end on http://localhost:8080, starts PostgreSQL from compose.yaml
cd frontend && npm install && npm run dev   # front end on http://localhost:5173, proxies /api to the back end
```

Outside development, the back end reads its database connection from `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`.

### Deployment

The test and production instances run on Firebase Hosting, Cloud Run and Neon, deployed by GitHub Actions: the test
instance after each push on `main`, the production instance on a version tag `vX.Y.Z`, once approved.
[docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) describes their setup, step by step, and
[docs/DATA_BREACH.md](docs/DATA_BREACH.md) what to do after a data breach.

### Instances

The app runs as two separate instances, test and production, each deployed on its own with its own database.
The back end serves the test instance by default; set `SPRING_PROFILES_ACTIVE=production` for the production
instance. It refuses to start if its database already belongs to the other instance.

### Sample data

To try the app with realistic data, add `SAMPLE_DATA_DEPARTURE_ADDRESS`, the address the visits start from, to
`config/application-local.yaml`. At its next start, the back end adds to the local database 100 fictitious customers at
real addresses within 60 km of it, some in groups of close neighbors and the others scattered, and their appointments,
from 5 weeks ago to 7 weeks ahead, plus a visit a year ago for some: empty days and half-days, half-days partly taken or
full, and neighbors near or far from one another. It takes about a minute, in the background, and the log tells when it
is done, or why not. The customers are added once, again only if some were deleted, and never sent to Google Contacts;
their upcoming appointments do go to Google Calendar. The back end refuses to start with this setting on the production
instance. To add more, at any time, use the [Données de test](#test-data) page instead.

### Google sign-in

Administrators sign in with their Google account only, and customers can too. Each instance needs its own OAuth client,
created in the [Google Cloud console](https://console.cloud.google.com/apis/credentials) ("Create credentials", "OAuth
client ID", "Web application"), with the authorized redirect URIs `<address of the app>/login/oauth2/code/google`, for
the administrators, and `<address of the app>/login/oauth2/code/google-customer`, for the customers:
`http://localhost:5173/login/oauth2/code/google` and `http://localhost:5173/login/oauth2/code/google-customer` locally.

The back end does not start without the client ID and secret. Locally, copy
[`config/application-local.example.yaml`](config/application-local.example.yaml) to
`config/application-local.yaml` (ignored by Git) and fill it in; elsewhere, set `GOOGLE_CLIENT_ID` and
`GOOGLE_CLIENT_SECRET`. The primary administrator of the instance, who can always sign in and then add the others
in the app, is set the same way: `DEFAULT_ADMIN_EMAIL`. The back end does not start without it.

The Android app signs in with the same OAuth client: it gives its client ID to Google as `serverClientId`, and the
back end accepts only the ID tokens addressed to it. In the same Google Cloud project, also create an OAuth client of
type "Android", with the package name and the SHA-1 fingerprint of the app's signing certificate; it needs no setting
in the back end.

### Google Contacts, Google Calendar and Gmail

Each change to a customer is sent to the contacts of the primary administrator's Google account
(`DEFAULT_ADMIN_EMAIL`), and each appointment to a "Ramonage" calendar that the app creates in it. The same
account sends the emails of the app, without letting it read the mailbox. The account is connected when it signs in to
the app. In the Google Cloud project of the instance's OAuth client:

1. enable the [People API](https://console.cloud.google.com/apis/library/people.googleapis.com), the
   [Google Calendar API](https://console.cloud.google.com/apis/library/calendar-json.googleapis.com) and the
   [Gmail API](https://console.cloud.google.com/apis/library/gmail.googleapis.com);
2. in "Google Auth Platform", "Data access", add the scopes `https://www.googleapis.com/auth/contacts`,
   `https://www.googleapis.com/auth/calendar.app.created`, `https://www.googleapis.com/auth/gmail.send` and
   `https://www.googleapis.com/auth/drive.file`, for the backups of the deployed instances;
3. while the app is in "Testing", as locally, add the instance's account to the test users in "Audience": Google then
   ends the connection after 7 days, and the first sign-in of the account from the 5th day asks for it again. An app
   published "In production" keeps the connection (see [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md));
4. add the authorized redirect URI `<address of the app>/oauth2/google-contacts/callback` to the OAuth client:
   `http://localhost:5173/oauth2/google-contacts/callback` locally.

The access to that account is kept in the database, encrypted with a key of 64 hexadecimal characters,
one per instance (`openssl rand -hex 32`): `GOOGLE_CONTACTS_TOKEN_KEY` in `config/application-local.yaml` locally, as an
environment variable elsewhere. The back end does not start without it. To change the key, first delete the access that
the old one encrypted (`DELETE FROM google_contacts_account;`), then sign in with the account again.

### Messages to the administrators' phones

The back end tells the Android app about each new callback or appointment request, through Firebase Cloud Messaging.
Locally, this is only written to the log, unless you set it up:

1. in the [Firebase console](https://console.firebase.google.com), register the debug version of the Android app in the
   project of the test instance;
2. give the back end your access to Google Cloud: `gcloud auth application-default login`
   (`gcloud auth application-default revoke` ends it);
3. set `ramonage.phones.firebase-project` in `config/application-local.yaml`, then restart the back end.

The deployed instances are set up by the deployment: see [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).

## User guide

The main features are described here, with screenshots and made-up data, as they are added.

### Home page

While the [public site](#administrators) is open, anyone who opens the site sees its public page, with the name of the
company, the area it serves and its two activities, chimney sweeping and roof cleaning. Two buttons, at the top, or
under the title on a phone, lead to the [customer space](#customer-space) and to an appointment. **Accès
administrateur**, at the bottom, leads to the sign-in of the administrators; it does not show on a phone, where they use
the mobile app. **Mentions légales** and **Politique de confidentialité**, on the left, open the
[legal notice](#legal-notice) and the [privacy policy](#privacy-policy). An administrator already signed in goes straight
to the app instead.

![The public home page, all on a dark background: the buttons to open the customer space and to make an appointment at the top right, then the title, the area served and the two activities with their pictures](docs/images/home.png)

**Prendre un rendez-vous** opens a white panel beside the activities, with the ways to get one:

- **Me connecter**, while the [customer account](#administrators) is open: once signed in, the customer goes straight to
  the [free slots](#customer-space).
- **Appeler** calls the company: it shows once an administrator has set the number, in
  [Coordonnées de l'entreprise](#administrators).
- **Être rappelé** opens a form to leave a phone number.

**Retour**, at the top of the panel, goes back one step.

![The panel to make an appointment, beside the activities: to sign in, to call the company, or to be called back](docs/images/appointment-choice.png)

To be called back, check **Ramonage**, **Nettoyage de toit** or both, give a last name, a first name, a phone number and
a town, then choose **Demander un appel**. With **Ramonage**, the form also asks for the insert types, wood, gas or oil:
the answer is optional. Towns are suggested while typing, with their department. Above the button, a sentence tells what
the data is for, with a link to the [privacy policy](#privacy-policy), which opens in a new tab: what was typed stays. The
confirmation shows what was sent. The administrators find the request in [Demandes de rappel](#callback-requests).

![The form to be called back, in the panel of the home page: the services needed, with the insert types under chimney sweeping, then the last name and the first name](docs/images/callback-form.png)

### Legal notice

**Mentions légales**, at the bottom of the home page, of the panel to make an appointment and of the sign-in of the
customers, opens a page that tells who runs the site and how to reach them, who is responsible for what it publishes,
who hosts it, and the consumer mediator. From the panel and the sign-in, it opens in a new tab, and so does the privacy
policy, named **Confidentialité** there: what was typed stays. Where a sentence above the button already links to the
policy, it is not repeated at the bottom. **Retour** goes to the home page.

![The legal notice: under a dark bar with the name of the company, a white card with a part for the company, one for the person responsible for the publication, one for the host and one for the consumer mediator](docs/images/legal-notice.png)

### Privacy policy

**Politique de confidentialité**, beside **Mentions légales**, opens a page that tells how the data of the visitors and
of the customers is used. **L'essentiel** sums up why, for how long, what is never done and the rights. Below, each part
unfolds under its title: who is responsible, what is used in each situation, who receives it, the transfers outside the
European Union, the cookies, the rights, and how to complain to the CNIL.

The address to write to is the one set in [Coordonnées de l'entreprise](#administrators); without it, the page only
gives the postal address. **Retour** goes to the home page.

![The privacy policy: a white card that sums up the essentials, then a second one whose parts unfold, the first one being open](docs/images/privacy-policy.png)

### Customer space

While the [customer account](#administrators) is open, **Mon espace client**, on the home page, leads to the sign-in of the
customers, in the same white panel as an appointment. **Se connecter avec Google** opens the space of the
customer whose record has the address of the Google account, without a password, even the first time. Otherwise, the
customer types the email address of their record and their password; the message is the same for a wrong address and a
wrong password.

![The sign-in of the customers: the button to sign in with Google, the email address, the password, the link for a forgotten password, and the one to activate an account for the first sign-in](docs/images/customer-sign-in.png)

The customer space greets the customer and shows the date, the time, the services and the address of their next
appointment, when the last one took place and what for, then what their record holds: the phone number, the email address
and the address under **Votre compte**, the insert types, the heating systems and the connecting flue pipe under **Vos
appareils**. They stay signed in when they reload the page; **Se déconnecter** ends the session, as do 30 minutes without
use.

**Modifier** turns **Votre compte** into a form in place, to change the phone number and the address, suggested while
typing, and **Vos appareils**, to choose the insert types, the heating systems and whether there is a connecting flue
pipe, with the buttons of the customer record. The administrators then see the new values in the record, and the change
in the [history](#history), made by "Client". While an appointment is planned, until it ends, the address cannot be
changed, since the visit takes place there: the form shows it as a text, and suggests cancelling the appointment or
calling.

The name of the company, at the top of the customer space and of its sign-in, leads back to the home page.

![The customer space: the bar with the company and the sign-out button, the greeting and the button to ask for an appointment on a dark band, the last appointment with the link to all the past ones, then the account of the customer, with their contact details, and their appliances](docs/images/customer-space.png)

**Tous vos rendez-vous passés**, under the last appointment, opens the list of all of them, the most recent first, by
year, each with its day, its time and its services. The link only shows once an appointment has taken place.

![The past appointments of the customer: under each year, a card with the day, the time and the services of each appointment](docs/images/customer-past-appointments.png)

**Demander un rendez-vous** opens the page to ask for one. The customer says what is needed, **Ramonage**, **Nettoyage
de toit** or both: the calendar then shows the days with a free slot long enough for it, from the next day to 3 months
ahead, the others being struck through, and beside it the times of the day chosen. A click on a time adds it to **Votre
demande**, up to three of them, on the same day or not, in order of preference; another click on it, or its cross in the
list, removes it. A line above the times says how many can still be added. **Votre demande** sums up the services, the
slots, each from its start to its end, and the address, and has room for a **Message**, such as how to get in. **Envoyer
la demande** sends it. The slots leave out the Sundays and the public holidays, and follow the working hours, the
absences and the appointments of the agenda, and the [duration of the services](#administrators), at the time in France.
To group the visits, a slot is offered only when the appointment before or after it is
[near the customer](#administrators), or when nothing is planned that morning or that afternoon.

![The page to ask for an appointment: the services, the calendar with the days that have a free slot, and the times of the day chosen](docs/images/customer-request.png)

The space then shows the request, **En attente de réponse**, with its slots and its message: it is not an appointment
yet, and its slots are still offered to the other customers. A customer has one waiting request at a time. **Annuler la
demande** cancels it, once confirmed, and another one can be sent. An accepted request becomes the next appointment. A
refused one says so, and **Choisir un autre créneau** opens the page again with the same services. An email tells the
customer of either answer.

![The customer space with a request that waits for an answer: the service, the slots in order of preference, the message, and the button to cancel it](docs/images/customer-request-waiting.png)

**Mot de passe oublié ?** and, for the first sign-in, **Activer mon compte** each open a page that sends a link by
email: the customer gives the address of their record, chooses **Recevoir le lien**, and receives a link that works
once, for 1 hour. The screen says the same whether the address is known or not; without an email, or without an address
on their record, it asks to write to the company, at the address set in [Coordonnées de l'entreprise](#administrators).
For the first sign-in, whoever types a Gmail address is offered to sign in with Google instead, without a password.

![The page that activates an account: a Gmail address, the offer to sign in with Google, the button to receive the link, and the one to write to the company](docs/images/customer-link.png)

The link opens the page where the customer types their password twice; the eye shows what is typed. It has at least 8
characters, of 3 kinds among lower case, upper case, digits and special characters. When several records share the
address, the email asks to write to the company instead: an administrator corrects one of them, found from the
[list of customers](#customers). For the first sign-in, a sentence above the button tells what the data is for, with a
link to the [privacy policy](#privacy-policy), which opens in a new tab: what was typed stays.

![The page to choose a first password, typed twice, with the rule it follows, then what the data is for](docs/images/customer-password.png)

Changing a forgotten password signs the customer out on all their devices. A customer who already has a password but
chooses **Activer mon compte** receives an email that says so, and leads to **Mot de passe oublié**.

A customer whose record gets another address is signed out, and signs in with the Google account of the new address, or
chooses a password again with it.

**Politique de confidentialité**, at the bottom of each page of the space, opens the [privacy policy](#privacy-policy)
in a new tab.

**Télécharger mes données**, under **Votre compte**, saves what is kept about the customer in a file that opens in any
browser and prints: their contact details, their appliances, the notes of the administrators, all their appointments and
requests, and their last sign-in. The file holds the same data as JSON, for software.

![The downloaded file: the contact details, the appliances, the notes and the appointments of the customer, on a white page made to be printed](docs/images/customer-personal-data.png)

**Supprimer mon compte**, under it, deletes the account once confirmed, with the record, the past appointments and the
requests of the customer. The customer is signed out on all their devices, and a page says that the account is deleted.
While an appointment is planned, the account cannot be deleted: a message gives its date, and asks to call to cancel it
first.

![The confirmation to delete one's account: what is deleted at once, and when nothing is left](docs/images/customer-delete-account.png)

### Signing in

Choose **Accès administrateur** on the home page, except on a phone, or open any page of the app, then choose **Se
connecter avec Google** and the Google account of an administrator: Google asks which account every time. **Retour à
l'accueil** goes back to the home page. While the [public site](#administrators) is closed, there is no home page: the
address of the site leads here. No other way to sign in is offered. An account that is not an administrator of the
instance is refused.

| Sign-in screen | Account that is not an administrator |
| --- | --- |
| ![Sign-in screen with the button to sign in with Google](docs/images/sign-in.png) | ![Sign-in screen with the "Accès refusé" alert](docs/images/sign-in-access-denied.png) |

Once signed in, the app opens on the customers. The sidebar shows the pages and your account. On every page, the orange
badges beside **Demandes de RDV** and **Demandes de rappel** give the number of [appointment
requests](#appointment-requests) that wait for an answer and of [callback requests](#callback-requests) to handle;
without any, there is no badge. **Se déconnecter** ends the session.

![The app after signing in: the sidebar, with the number of appointment and of callback requests that wait, and the list of customers](docs/images/app-shell.png)

### Customers

**Clients** lists the customers by name, ten at a time, with their phone, address, insert types and **Prochain
rendez-vous**: a link that opens it in the agenda, or "Aucun" when none is scheduled. The count beside the title gives
how many there are; "Page 1 sur 2" and the arrows ‹ and ›, left of the search box, move from page to page. The calendar
button at the end of a row opens the form of a new appointment for that customer, without opening its details. The
search box finds a customer among all of them by name, phone, e-mail or address, whatever the accents, the capitals and
the spaces, and starts again from the first page of what it finds. Clicking a customer shows its details next to the
list: phone, e-mail, address, the **Prochain rendez-vous** and the **Dernier rendez-vous**, appliances and notes. Each
of the two appointments is a link that opens it in the agenda, or reads "Aucun" when there is none; an appointment in
progress is the last one. **Planifier**, in the details, schedules an appointment for the customer (see
[Appointments](#appointments)); **×**, beside the name, closes the details.

![The customers page: a page of the list and the details of the selected customer](docs/images/customers.png)

**Historique des rendez-vous**, at the bottom of the details, opens a page with all the appointments of the
customer, the most recent first: the upcoming ones at the top, then the past ones. Each shows its day, its times and
its notes; clicking its day opens it in the agenda. A customer without appointments shows "Aucun rendez-vous pour ce
client.", and **‹ Retour au client** comes back to the details.

![The appointments of a customer, the most recent first](docs/images/customer-appointments.png)

The customer can read the notes of their record and of their appointments, in the file of their
[personal data](#customer-space): the forms say so above the notes, which must only hold what is exact and useful.

When customers share the same e-mail address, a notice above the list says how many: none of them can open a customer
account until one of the records is corrected. **Afficher ces clients** shows only them, those with the same address one
after the other, and **Afficher tous les clients** comes back to the whole list.

**+ Nouveau client** adds a customer, and **Modifier** changes the one shown. The last name, the phone and the
address are required. The phone is a French number, 06 12 34 56 78 or +33 6 12 34 56 78: type the digits, the spaces
are added for you. A number can only be the one of a single customer, whatever its form: otherwise, the message under it
names that customer, with a link that opens their record in a new tab. The people of a household who share a number have
a single record. The e-mail is optional, written in lower case, and can only be the one of a single customer. Each field is checked while you type, with a message under it
when something is wrong. While you type the address,
addresses from the Base Adresse Nationale are suggested: pick one with a click, or with the arrows and **Entrée**.
While the customer has an appointment planned, until it ends, the address cannot be changed, so that the visit stays at
the right place: the form shows it as a text, with a link that opens the appointment in a new tab.
**Enregistrer** saves at once. **Supprimer** deletes the customer shown, with their account, their
appointments and their requests, and removes their name from the [history](#history). The confirmation says so, and
gives the appointment planned, if any: it is cancelled, without any email to the customer.

A customer without an appointment or a sign-in to their space for 3 years is deleted in the same way by the app, the
night after, without a confirmation, unless they were added less than 3 years ago.

![The customer form, with address suggestions](docs/images/customer-form.png)

Below the address, the form records the customer's appliances, as buttons highlighted in orange when selected:

- **Inserts**: Bois, Gaz and Mazout; touch one to select it, and again to deselect it;
- **Tuyau de raccordement**: Oui or Non, "Non" for a new customer;
- **Systèmes de chauffage**: Poêle à bois, Insert, Cheminée ouverte, Poêle à mazout, Chaudière à mazout, Fourneau and
  CESA system, selected like the inserts.

The details of the customer show them under **Appareils**. The inserts and the heating systems are optional: a
customer without any, such as for roof cleaning only, shows "—".

![The appliances in the customer form: inserts, flue pipe and heating systems](docs/images/customer-appliances.png)

### Appointments

**Rendez-vous**, in the sidebar, shows the appointments of a week, Monday to Saturday, during the [working
hours](#administrators), at the time in France; the break between the morning and the afternoon is shaded. Each
appointment is a block on its time slot, with its customer and the town, in the same text size whatever its duration: a
text too long ends with "…". After the town comes the road to the next appointment of the day, followed by **↓**:
the distance, such as "12 km ↓", or the driving time, such as "18 min ↓", as your [planning settings](#administrators)
say; there is none after the last appointment of the day, nor while the road is not known, such as when an address has
not been located yet. The road is measured once, then kept with the appointment until the appointments of the day or the
addresses change. Sunday and earlier or later hours are added when an appointment falls there. **‹** and **›** change
the week, and **Aujourd'hui** comes back to the current one. Clicking the week, between the arrows, opens the calendar
of its month, with the week shown highlighted and today in bold, and **‹** **›** for the other months: a click on a day,
Monday to Saturday, shows its week, with that day circled in the agenda and offered first for a new appointment, until
the week changes. Clicking an appointment highlights it and shows its details next to the agenda: day and times, the
customer (a link to their details), duration, services, phone, address and notes; **×** closes them. A free half hour of the grid,
the break and the hours outside the working hours included, is lit when pointed at: a click on it opens the form of a
new appointment of 30 minutes there. Holding the button down and moving over the next free half hours of the day makes
it longer: they are lit as they are covered, and the form opens on release with that start and end. An
[absence](#administrators) is a gray band on its time slot, with its text at the top; an absence of a whole day covers
the whole column. It stays bookable: the half hours under it can still be clicked.

![The agenda of a week, with an absence of a whole day, an absence of an hour, the distance from appointments to the
next ones of their day and the details of the selected appointment](docs/images/appointments.png)

![The calendar of the week, opened from the week's label: December 2026, the week shown highlighted and the day chosen
filled](docs/images/appointments-calendar.png)

Each day with appointments has a map button after its date, **Voir la tournée**: it opens the route of that day, from
your departure address, set in [Tournée](#administrators), to the customers of the day in the order of their
appointments, and back. On the left, the departure, each appointment numbered with its times, customer and town, and the
return; on the right, the same numbers on the Plan IGN map, with the road by car, the shortest or the fastest as chosen
in [Planification](#administrators), and, after the title, its total length and driving time, such as "63 km · 1 h 48 de
route". A click on an appointment of the list, or on its number on the map, highlights it in both. A customer whose
address is not located stays in the list, marked "Adresse introuvable sur la carte", and the road goes without it. **‹**
and **›** show the previous and the next day, and **‹ Agenda** comes back to the week of the day. Without a departure
address, the page links to where to enter it; a day without any appointment says so.

![The route of a day: the appointments in order between the departure and the return, and the road on the Plan IGN map](docs/images/day-route.png)

**+ Nouveau rendez-vous** adds an appointment, and **Modifier** changes the one shown. Type a name, a phone or a town in
**Client**: the first ten customers that match are suggested, and the pill at the right end of the field tells how many
match, such as "37 clients". Pick the customer in the suggestions, with a click or with the arrows and **Entrée**: the
field then shows the customer's name and town, such as "Durand Camille - Annecy". **Prestations** tells what the
appointment is for, **Ramonage**, chosen first for a new one, **Nettoyage de toit** or both. Above the calendar,
**Proche jusqu'à** sets with a slider, from 10 to 60 by tens, up to how many kilometers or minutes, as the road shown,
another appointment is near: 10 at each opening of the form. Under it, **Créneaux proposés** gives one or two free slots
of 30 minutes, from the next half hour on and within the next 3 months, without those during an absence or on a public
holiday: the earliest, and once the customer is chosen and the roads are measured, the earliest near another appointment
when it comes later, by the same rule as the colors below. A click on one chooses its day and its start, and the
calendar shows its month. When an appointment is changed, its own slot is not proposed. Then choose the day in the
calendar, which opens on the month of the day proposed: **‹** and **›** change month. Under each day, a bar for its
morning and one for its afternoon tell how busy it is: green when free, orange when it already has appointments, gray
when it has no free time left; a day with no free time left at all is circled in gray. A public holiday, or a day with an
[absence](#administrators) of a whole day, is a gray cell without bars, whether a customer is chosen or not, but can
still be chosen. Once the customer is chosen, the
colors also tell where a visit would be near another one: a bar is green when the half-day has a free slot next to an
appointment of that customer or of a customer near it, and orange when it has free slots but none near; a morning or an
afternoon without any appointment is green, free for the visit, and a day with a green bar is circled in green. For the
slots proposed and these colors, a customer farther as the crow flies than the nearness is far without its road being
measured; as a time, one whose straight line takes longer than the nearness at 70 km/h, an estimate that may leave out a
customer reached by a fast road. The days gone by show no bars. Sundays cannot be chosen. Under the calendar, the chosen
day is shown as a column, like a day of the agenda: each free slot of 30 minutes is green, or once the customer is
chosen, green only when the appointment before or after it in its half-day is near, and pale orange with a dashed border
otherwise; each appointment is an orange block with its customer and town, and the break and the times outside the
working hours are gray. A free slot during an [absence](#administrators) is gray too, with "absent" and the text of the
absence, such as "absent · Formation", but can still be chosen. A click on a free slot chooses it as the start. Once the
customer is chosen, each appointment of another customer next to a free slot, just before or after it, also shows on its
right the road by car to the customer, followed by **→**: its length such as "12 km →" or its driving time such as "25
min →" as chosen in [Planification](#administrators), to group nearby visits; a slot during an absence counts as free,
the break does not. After the town, each appointment but the last of the day shows the road to the next one, as in the
agenda, such as "· 4,2 km ↓". An appointment of an hour or more has the town and this road on a line of their own, and
from an hour and a half its times too. The customers' addresses are located a few seconds after they are saved, and a
road is missing while an address is not located or cannot be found. The start and the end can also be chosen in
**Début** and **Fin**, in slots of 30 minutes within the morning or the afternoon of the working hours, so that an
appointment never spans the break: the end is proposed from the [duration of the services](#administrators), and the
duration is shown under it. **Enregistrer** saves at once and shows the appointment in its week. Two appointments can
never overlap: one over an appointment already there is refused, with a message, and another time must be chosen.
**Supprimer** deletes the appointment shown, after a confirmation. **Planifier**, in the details of a customer, opens
the same form with that customer already chosen. An appointment is deleted with its customer.

An email tells the customer when an upcoming appointment is deleted, with a link to ask for another slot, or when its
day or its start changes, with the new and the previous dates. Such a move is saved after a confirmation, which gives
both dates. When the customer has no email address, the confirmation says so, before a move or a deletion, with the
phone number to call.

![The appointment form: the services, two free slots proposed, the availability calendar colored by
proximity, with a day of absence and Christmas in gray, and the chosen day with its free slots, near or not, a training absence grayed, its appointments with the
road to the next one and, next to a free slot, to the customer](docs/images/appointment-form.png)

### Appointment requests

**Demandes de RDV**, in the sidebar, lists the appointments asked for in the [customer space](#customer-space), the
oldest request first: the services, the customer with their phone number and address, when the request was sent, their
message if any, and one to three slots in order of preference. A slot that another appointment has taken since says
**Déjà pris**, and one that has gone by **Passé**: neither can be chosen any more. The count beside the title gives how
many requests wait.

**Valider** makes the appointment at once on the slot chosen, with the services of the request, and the message of the
customer as its notes; **Refuser** closes the request without an appointment. The request leaves the list, and a message
in green above the others says so, with a link to the new appointment. The customer receives an email: the date, the
times and the services of the appointment, or a link to choose other slots.

![The appointment requests: three cards, each with the customer, the message if any, the slots in order of preference, one of them already taken, and the buttons to see them in the calendar, to accept the slot chosen and to refuse the request](docs/images/appointment-requests.png)

**Voir dans le calendrier** opens the agenda on the week of the slot chosen, which is filled; the other slots of the
request are dashed. The appointments just before and after it stand out, with the road from one to the slot and from the
slot to the other, as a distance or a driving time like in the agenda. Clicking another slot, in the calendar or in the
panel on the right, goes to it, and the arrows ‹ and › show the other weeks. On a phone, only the day of the slot shows.
**Valider** and **Refuser**, in the panel, do the same as in the list, then lead back to it.

![The agenda of an appointment request: the slot chosen filled, below the appointment before it with the road between them, and the panel with the customer, the slots and the buttons to answer](docs/images/request-calendar.png)

### Callback requests

**Demandes de rappel**, in the sidebar, lists the requests sent from the [home page](#home-page) by the visitors who want
to be called back, the oldest first: when it was sent, the name, the phone number, the town and what is needed, chimney
sweeping, roof cleaning or both, with the insert types under it when the visitor gave them. The count beside the title
gives how many there are. Clicking a number starts the call, on a device that can.

The check at the end of a row marks the request as handled, after a confirmation: it moves under **Traitées**, with the
time it was handled, the latest first. The arrow there puts it back among the requests to handle. Every administrator
sees the same lists, and the count beside the title, like the badge of the sidebar, only gives the requests to handle.

A page shows ten requests at most, the handled ones after the last ones to handle; "Page 1 sur 2" and the arrows ‹ and ›,
left of the search box, move from page to page. The search box finds a request among all of them, handled or not, by
name, phone number or town, whatever the accents, the capitals and the spaces, and starts again from the first page of
what it finds. The counts beside the titles then give how many it found; the badge of the sidebar still counts every
request to handle.

When the number is the one of a customer, **Client**, under the name, leads to their record: the person to call back is
already known, and the row has no button to create them.

The person with a plus sign opens the form of a new customer, already filled in with the name, the phone number, the
insert types and the town, to be completed with the street. Once the customer is saved, the request is marked as handled
and their page opens. From then on, the name in the list leads to the customer, and deleting the customer deletes the
request too. A request handled without a customer can still get one from **Traitées**.

A request is deleted 6 months after it was sent, handled or not; the customer created from it stays.

![The callback requests to handle, with the page number, the arrows and the search box beside the title, the first one with a link to the customer who has its number, the other with a button to create the customer, each with a check at the end of its row, then the first handled ones in grey, each with an arrow to put it back, some of them with a link to their customer](docs/images/callback-requests.png)

### History

Each customer added, changed or deleted is copied a few seconds later to the contacts of the instance's Google account.
That account connects when it signs in to the app: Google then asks it for access to its contacts and to a calendar of
the app, to send emails, and to keep the backups of the app in its Google Drive, and the app opens, while the customers
already in the app are copied too, one every few seconds. Until it grants every permission asked, that account cannot
get into the app: the sign-in screen says so ("Autorisations manquantes"). If the access is withdrawn, the next sign-in
of the account asks again; while Google only gives it for 7 days, so does a sign-in from the 5th day. A contact with the
same e-mail or phone is updated instead of duplicated, unless it is already the contact of another customer.

Each appointment is copied the same way to a **Ramonage** calendar, which the app creates in that Google account: the
customer's name, with the address, the phone and the notes. The app cannot see the other calendars of the account, which
can hide this one or change its color. The event follows the appointment, and the customer's name, phone and address,
and is deleted with it. When the account connects, the upcoming appointments are copied too, not the past ones; the
calendar deleted in Google Calendar is created again at the next appointment changed.

**Historique**, in the sidebar, lists the latest changes to the customers and the appointments, the latest first: when,
**Client** or **Rendez-vous**, the customer, the action (**Création**, **Modification**, **Déplacé** for an appointment
moved to another time, **Suppression**), who made it, "Client" for one who changed their own record or deleted their
account in the [customer space](#customer-space), "Automatique" for an inactive customer deleted by the app, and a
**Détail**: the fields a change touched, such as "téléphone, adresse", or when an appointment takes place, with its old
and new start once moved. The **Synchro** column reads "Réussie" or "Échec". Many changes at once, such as generated
customers, are sent one every few seconds. A change that Google could not take for now, or refused for too many
requests, is sent again a few minutes later, and shows as one line until it is sent, for about forty minutes at most; a
customer that Google refused otherwise is sent again at its next change, or, if it has no contact yet, at the next
connection of the account. The contact of a customer deleted while Google could not be reached is deleted at the next
connection or start of the app. An appointment that failed goes again by itself in the same cases, or at once with
**Réessayer** on its line. The customers copied when the account connects are listed too. Changes are kept for 6 months,
even once the customer or the appointment is deleted; deleting a customer lists the deletion of each of its appointments
too. The name of a deleted customer is removed at once from all their changes, which then read "Client supprimé".

![The history page: the latest changes to the customers and the appointments, with their synchronization](docs/images/history.png)

**Filtres**, above the table, shows a filter under each column header but **Détail**: two dates, **Du** and **Au**, both
included; a list for **Type**, **Action** and **Synchro** ("Non envoyé" for a change that Google never received, such as
the one of a sample customer); a text for **Client** and **Par**, which matches any part of the name or address and
suggests those of the history; "Client supprimé" finds the changes of the deleted customers. The filters search the
whole history kept, not only the lines shown, and the button hides them again, which clears them.

![The history filters: only the appointments](docs/images/history-filters.png)

### Administrators

**Administrateurs**, in the sidebar, lists the Google accounts allowed to sign in. To add one, enter its Gmail
address and, if you like, the name to show, then choose **Ajouter**: the account can sign in at once. The pencil
next to a name changes it in place: **Entrée** saves it, **Échap** cancels. **Retirer**,
after a confirmation, removes an account; if it is signed in, its session ends at its next action. The primary
administrator of the instance ("Principal") and your own account ("Vous") cannot be removed.

Under the accounts, **Ouverture aux visiteurs** tells what is open. Only the primary administrator can change it, with a
switch for each, after a confirmation: it applies at once. A new instance is closed.

- **Site public:** the visitors can see the [home page](#home-page). The number below can be set before opening.
- **Compte client:** the customers can choose their password, sign in and open their space (see
  [Customer space](#customer-space)). It needs the public site: closing the site closes the customer account too, which
  opens again with it.

![The administrators page: the accounts, the switches of the public site, open, and of the customer account, closed, and how to reach the company](docs/images/site-opening.png)

Under it, **Coordonnées de l'entreprise** sets how to reach the company, the same for all the administrators: choose
**Enregistrer**. A field left empty shows nothing.

- **Numéro de téléphone:** the number that the [home page](#home-page) shows to the visitors.
- **Adresse e-mail de contact:** where the customers write, shown in the
  [privacy policy](#privacy-policy), in their space and in its emails.

Under them, **Horaires de travail** sets the morning and the afternoon in which appointments are scheduled,
8 h 00 to 12 h 00 and 13 h 00 to 18 h 00 for a new instance: choose the start and the end of each, every half hour
from 6 h 00 to 22 h 00, then **Enregistrer**. Each period must end after it starts, and the morning before the
afternoon starts. Appointments already scheduled outside the new hours stay, and are still shown.

Under the working hours, **Durée des prestations** sets how long a chimney sweeping and a roof cleaning take, 1 h and 2
h for a new instance: **−** and **+** change each by half an hour, from 30 min to 8 h, then **Enregistrer** saves them.
An appointment for both lasts their sum. The slots offered to the customers leave room for it, and the appointment form
proposes the end from it.

![The administrators page, scrolled to the working hours and the duration of each service](docs/images/service-durations.png)

Under the durations, **Planification** chooses how the road to the other appointments of the day is shown in the
appointment form and the agenda: **Distance (km)**, the default, or **Temps de trajet (min)**, the driving time, such
as "25 min" or "1 h 05", and the road of your [day routes](#appointments): the shortest, or the fastest. Choose one,
then **Enregistrer**: the setting applies to your own account only, each administrator having theirs.

In the same card, **Créneaux proposés aux clients** sets how near another appointment a slot is offered to a customer who
asks for an appointment: up to 10 km by the road for a new instance, from 10 to 60, in kilometers or in minutes of
driving with **Proximité mesurée en**. This one applies to the whole instance, whoever changes it, and to the slots
offered from then on: the requests already sent stay.

![The administrators page, scrolled to the planning settings: the road shown, then how near another appointment a slot is offered to a customer](docs/images/customer-nearness.png)

Under the planning settings, **Tournée** sets **Adresse de départ et de retour**, where your [day routes](#appointments)
start and end, with the same suggestions as the address of a customer: choose **Enregistrer**. The address is located
when it is saved; emptied, it is forgotten. It applies to your own account only, each administrator having theirs.

Under the route settings, **Absences** lists the days or slots to come when nobody is available, for the whole
instance: the date, the times or "Journée entière", and the text. **+ Nouvelle absence** opens a form: choose the date,
then **Journée entière** or **Créneau** with its **Début** and **Fin**, every half hour from 6 h 00 to 22 h 00, and if
you like a **Texte**, such as "Formation", then **Ajouter**. The pencil of a row opens the same form to change it, and
the cross deletes it, after a confirmation. An absence is grayed in the [appointment form](#appointments), but stays
bookable.

| | |
| --- | --- |
| ![The administrators page, scrolled to the route settings and the absences: a slot, a whole day and an afternoon, each with its text](docs/images/admins.png) | ![The form of a new absence: its date, a whole day or a slot with its start and end, and its text](docs/images/absence-form.png) |

### Test data

On the test instance only, locally too, **Données de test**, at the bottom of the sidebar, generates fictitious
customers, appointments and [callback requests](#callback-requests). **Générer des données** takes:

- **Nombre de clients**, from 0 to 200: new customers at real addresses around the departure address of the primary
  administrator (set in [Tournée](#administrators)), some in groups of close neighbors and the others scattered;
- **Distance maximale à vol d'oiseau (km)**, from 1 to 100: the farthest they live from it;
- **Ajouter des rendez-vous**: an appointment for each of them, within the working hours, around the appointments and
  absences already there, from tomorrow to **Rendez-vous jusqu'à (jours après aujourd'hui)**, from 1 to 180;
- **Demandes à traiter** and **Demandes déjà traitées**, from 0 to 50 each: callback requests sent over the last weeks.
  When customers are added too, about a third of the handled requests link to one of them.

With 0 customers and **Ajouter des rendez-vous**, an appointment is added to each existing customer without one to come.
**Générer** starts the generation in the background: the customers are added as if typed, so they reach Google Contacts
and the history, under your account. **Dernières générations** lists the latest ones, what they added so far, and their
state: "En attente", "En cours", "Terminé" or "Échec", with the reason. Without a departure address for the primary
administrator, the page says so and the form stays grayed.

![The test data page: the form, with 20 customers within 30 km, appointments up to 60 days ahead, 5 callback requests to handle and 10 already handled, beside the latest generations](docs/images/test-data.png)

### Instance

Apart from the [Données de test](#test-data) page, which only the test instance has, the screens do not say which
instance is in use: only its address tells the test instance from the production one. Data entered in the test
instance never appears in production.
