# Architecture of the customer interface

How the sub-issues of the epic [#148](https://github.com/gbetton/ramonage-web/issues/148) are built: the public site,
the customer space, and what the administrators get to answer them. The stack, the hosting and the conventions stay
those of [CONVENTIONS.md](CONVENTIONS.md); this page only says what the epic adds to them.

**Status: proposed in [#232](https://github.com/gbetton/ramonage-web/issues/232).** The choices numbered below wait for
the owner's approval.

**How to use it:** read [the line of your issue](#where-each-issue-goes), then the sections it names. An issue that
needs something else changes this page in the same pull request, with the reason, and the owner approves it. The rules
marked **(tested)** fail the build when broken.

## Overview

```mermaid
flowchart LR
  visitor([Visitor]) --> hosting
  customer([Customer]) --> hosting
  admin([Administrator]) --> hosting
  android([Android app]) --> hosting

  subgraph hosting[Firebase Hosting: one front end, three areas]
    public[Public site]
    space[Customer space]
    app[Administrators' app]
  end

  hosting -->|/api, /oauth2, /login/oauth2| backend[Back end on Cloud Run]
  backend --> db[(PostgreSQL on Neon)]
  backend --> files[(Invoices: private Cloud Storage bucket)]
  backend -->|creates a task| tasks[Cloud Tasks]
  scheduler[Cloud Scheduler, once a day] -->|/tasks/daily| backend
  tasks -->|/tasks/...| backend
  backend --> mail[Email provider]
  backend --> google[Google Contacts and Calendar]
```

New: the public site, the customer space, the bucket, Cloud Scheduler and the email provider.

## Choices

| # | Topic | Choice | Why, and what was left out |
| --- | --- | --- | --- |
| 1 | Front end | One application, in three areas loaded separately (`lazy` routes) | A visitor downloads everything today: one script of 707 kB (212 kB compressed). Separate applications would mean several builds, and shared components to package |
| 2 | Search engines | The pages stay written by JavaScript, with a title and a description in the HTML; `noindex` everywhere except a list of public pages, in production only | Writing the pages as HTML at build time adds a second way to render, for three short pages; to reconsider if they are badly indexed |
| 3 | Customer routes | A `customerspace` feature with its own answers, which calls the existing features | Filtering the administrators' answers would leak a field, such as the notes, the day one is added |
| 4 | API contract | One file, `api/openapi.yaml`; the models of the customer space start with `Space` | The Android app pins that single file |
| 5 | Customer account | A `customer_account` table beside `customer`; passwords hashed with bcrypt by Spring Security's `DelegatingPasswordEncoder` | Already in the dependencies, and it can move to another algorithm later; Argon2 needs one more library |
| 6 | Free slots | Worked out by the back end, for the administrators and the customers; the apps keep the search for the *near* ones | One set of rules instead of three. The near slots need the roads, asked little by little: worked out by the back end, the first one would show later |
| 7 | Slot waiting for an answer | Still offered to the other customers | Holding it would let requests block the agenda; the agenda is only taken when an administrator accepts |
| 8 | Daily work | One Cloud Scheduler job per instance, which calls `/tasks/daily` | The back end stops when unused, so a timer inside it does not run. 3 jobs are free per billing account: the two instances use 2 |
| 9 | Limits against abuse | The in-memory count of #137, made reusable, plus a hidden field in the callback form | No visitor data sent to a third party, nothing written to the database by a robot. A challenge such as reCAPTCHA is left for the day robots get through |
| 10 | Invoice files | A private Cloud Storage bucket in Belgium, read and written only by the back end | Same provider and same agreement as the hosting. No free quota in Europe: about 0.02 $ per GB per month, so a few cents a year, to be confirmed in #192. In PostgreSQL they would be free, but would share the 1 GB of the free Neon plan with everything else for 10 years |
| 11 | Delivery | Each finished part goes to `main`, closed in production by a setting | The test instance is only deployed from `main`, and the owner has to try the parts there (#216, #226). A branch kept until the end would be tried and merged all at once |

## Front end

| Area | Addresses | Features | Who |
| --- | --- | --- | --- |
| Public site | `/`, `/mentions-legales`, `/confidentialite` | `home`, `callbackform`, `legal` | Everyone |
| Customer space | `/espace-client`, `/espace-client/connexion`, `/espace-client/mot-de-passe` | `customersignin`, `customerspace` | Customers |
| Administrators' app | The current ones, unchanged | The current ones, `requests`, `invoice`, `notice` | Administrators |

- Each area has its own layout and is loaded on its first visit. The public site and the customer space only import
  from `ui/`, `common/`, `api/`, `auth` and `address`, never from a feature of the administrators: an ESLint rule
  checks it **(tested, once the areas exist)**.
- What two areas need moves to `ui/` (a component) or `common/` (logic); it is not imported from one area by another.
- The public pages show without waiting for the back end, which may be asleep. What they say of the company (phone,
  area served) and which parts are open is therefore set at build time, by a variable of the instance's GitHub
  environment, not asked from the API.
- `GET /api/session`, public, says who is signed in: nobody, an administrator or a customer. It replaces `/api/me` as
  the first question of the home page, since `/api/me` answers 403 to a customer. It never opens a session.
- A visitor has no CSRF token: only `GET /api/instance` opens a session, and gives one. The front end calls it when a
  customer signs in or asks for a link, not when the page opens, so that a mere visit writes nothing to the database.
  `POST /api/callback` needs no token: it relies on no session.

## Back end

```mermaid
flowchart TD
  customerspace --> customer & appointment & appointmentrequest & availability & invoice & customeraccount & address
  appointmentrequest --> appointment & availability & customer & email
  availability --> appointment & absence & workinghours
  customeraccount --> customer & email
  retention --> customer & appointment & customeraccount
  notice --> customer & appointment
  invoice --> customer
  callback --> services
  appointment --> services
  customer --> services
  email --> background
```

`auth` is left out, as almost every feature uses it, and so are the links that already existed.

| New feature | What it does |
| --- | --- |
| `services` | The kinds of service (`chimney-sweeping`, `roof-cleaning`) and how long each takes |
| `callback` | The callback requests: sent by a visitor, listed and handled by the administrators |
| `customeraccount` | The accounts, the links by email, the sign-in with a password or Google |
| `customerspace` | The routes of `/api/customer-space/`, and nothing else: no table, no rule of its own |
| `availability` | The free slots |
| `appointmentrequest` | The appointment requests and their answers |
| `email` | The queue of the emails and the provider |
| `invoice` | The invoices and their files |
| `notice` | What the administrators are told until they dismiss it |
| `retention` | The customers inactive for too long |

- **Dependencies (tested):** `FeatureDependenciesTest` lists which features each feature may import. A new feature, or
  a new dependency, is added there and here. Nothing depends on `customerspace`. To be told of a change, listen to its
  event (`CustomerChanged`, `CustomerDeleting`, `AppointmentChanged`) rather than have the feature call you.
- **Customer routes (tested):** `customerspace` never imports an answer of the administrators, only the `Space...`
  models of the contract. The customer comes from the session (`signedInCustomer()`), and anything that is not theirs
  answers 404.
- **One set of rules:** a customer changes their record through `CustomerBook`, and an accepted request becomes an
  appointment through `AppointmentBook`. The checks, the history, Google Contacts and Google Calendar then follow
  without new code.
- **Who made a change:** the services take an `Author`, an administrator (their address) or the customer, instead of
  the address alone. In the columns that hold an address (`done_by`, `updated_by`), the customer is the word
  `customer`, which is no address and names nobody. In the API, `doneBy` then holds `customer`, which the installed
  Android apps show as it is.

### Routes

[`RouteAccess`](../backend/src/main/kotlin/com/gbetton/ramonage/feature/auth/RouteAccess.kt) decides by address, not by
method: an address is never shared between two kinds of people.

| For | Routes |
| --- | --- |
| Everyone | `GET /api/session`, `POST /api/callback`, `POST /api/customer-sign-in`, `POST /api/customer-sign-in/link`, `POST /api/customer-sign-in/password` |
| Customers | `/api/customer-space/...`: `me`, `appointments`, `contact-details`, `installation`, `free-slots`, `appointment-request`, `invoices`, `personal-data`, `account` |
| Administrators | `/api/callback-requests`, `/api/appointment-requests`, `/api/free-slots`, `/api/service-durations`, `/api/notices`, `/api/waiting-counts`, `/api/customers/{id}/invoices`, `/api/invoices` |

## Data

```mermaid
erDiagram
  customer ||--o| customer_account : "signs in with"
  customer ||--o{ customer_link : "receives"
  customer ||--o{ appointment : has
  customer ||--o{ appointment_request : sends
  appointment_request ||--|{ appointment_request_slot : "1 to 3, in order"
  appointment_request |o--o| appointment : becomes
  customer |o--o{ invoice : has
  callback_request
  admin_notice
  email_queue
  service_duration
```

| Table | Holds | When the customer is deleted |
| --- | --- | --- |
| `customer` | New column `services`; those already recorded need chimney sweeping | Deleted |
| `appointment` | New column `services`; those already recorded are for chimney sweeping | Deleted, as today |
| `customer_account` | Address signed in with (unique), password hash if any, last sign-in | Deleted (`ON DELETE CASCADE`) |
| `customer_link` | Hash of a single-use link, its expiry | Deleted (cascade) |
| `appointment_request`, `appointment_request_slot` | Services, message, slots, state (`waiting`, `accepted`, `refused`, `cancelled`), who answered and when | Deleted (cascade) |
| `invoice` | Date, size, name of the file in the bucket | Kept without a customer, until the end of the legal period (#202) |
| `callback_request` | What the visitor gave, when it was sent and handled | Not linked to a customer; deleted after its own period |
| `admin_notice` | What happened, and when it was dismissed | Kept, without the name |
| `email_queue` | What to send, never the text | Deleted (cascade) |
| `service_duration` | Minutes for a sweeping, a roof cleaning, and both | Does not apply |

- A list of services is a `TEXT[]` with a `CHECK`, like `customer.inserts`; a missing one means chimney sweeping, so
  that the calls of the Android app still work.
- "One waiting request at most" is a unique index on the customer where the state is `waiting`, not only a check in the
  code.
- A migration takes the next number of `main`. A branch that is behind renumbers its own when it is rebased, before it
  is merged: nothing is deployed from a branch. Each one must work with the version of the back end already deployed.

## Customer accounts

- **Signing in** puts a `SignedInCustomer` in the session, with a password or with Google. With Google, Spring Security
  first gives an `OidcUser`, which is what an administrator is in `RouteAccess`: it must be replaced before the session
  is saved, and a test must show that such a customer gets 403 on the administrators' routes.
- **Google** uses a second registration, `google-customer`, with the same OAuth client and only `openid`, `email` and
  `profile`. Its return address is added to the client in the Google console (#216).
- **`auth` does not depend on `customeraccount`**: it declares what it needs as an interface, which `customeraccount`
  implements.
- **Links by email**, for the first password and for a forgotten one, are the same thing: 32 random bytes, of which the
  database only keeps the SHA-256 hash. The token is made when the email is sent, so that it never waits in the queue.
  It is placed after the `#` of the address, which the browser does not send to the servers, so it is in no log.
- **Known or unknown address:** the request does exactly the same work, that is, queue the address; the background work
  then looks for the customer. Neither the answer nor its duration tells which.
- **Closing the sessions** of a customer deletes those of their id, by which Spring Session indexes them
  (`FindByIndexNameSessionRepository`): when the password changes, when the address of the record changes, and when the
  customer is deleted. When the address changes, the account goes too, and the customer opens it again with the new
  one.
- **Proposed until #213 is decided:** only the customers already recorded have an account; an address shared by two
  records opens none, and the link email asks to call the company. *Anyone could have one* would need a sign-up form,
  and accounts without a record.

## Free slots and requests

- `availability` gives the free slots of 30 minutes between two dates, from the working hours, the absences and the
  appointments, in the time of France. For the administrators, a slot says whether it falls in an absence, since they
  can still book it, and which customers have an appointment beside it, for the apps to look for the near ones. For a
  customer, it only gives the starts where the whole duration fits, outside the absences.
- A request takes nothing in the agenda. Accepting it, in a single transaction, locks the request, checks that it is
  still `waiting`, calls `AppointmentBook.create`, which locks the appointments and refuses a slot taken meanwhile,
  then closes the request and queues the email. Two administrators at once, or a customer who cancels meanwhile, get
  409.
- `appointment_request_slot` holds one to three slots from the start: whether the form offers several (#182) changes no
  table.
- **Proposed until #217 and #218 are decided:** durations set by the administrators, with one for both services
  together; slots offered from 2 days to 3 months ahead. Other values change settings, not the architecture.

## Background and daily work

- What is new follows the existing way: the work waits in a table, written in the same transaction as its cause, and a
  `BackgroundWorker` does it all. Two kinds are added to `BackgroundWork`: `EMAILS` and `DAILY`.
- **Emails:** `email_queue` keeps the kind and what it is about, and the text is written when it is sent, by the
  feature that asked for it. A failure is tried again a few times, then logged without the address or the text. Except
  in production, an email only goes to the address of an administrator; locally, it is only logged.
- **Every day,** each feature removes what is too old, in a worker of its own for `DAILY`: the history (#206), the
  callback requests (#203), the invoices past the legal period (#202), the expired links, the inactive customers
  (#204). One that fails does not stop the others. Locally, it runs when the back end starts.
- **Proposed until #220 is decided:** the periods are constants of the code, listed in the page of #195.

## Limits against abuse

`GoogleSignInAttempts` becomes a reusable count, with a maximum, a period and a key. It stays in memory, with the
limits already accepted in CONVENTIONS.md ("Sign-in attempts"). Beyond it, the API answers 429.

| What | Counted by | Proposed limit |
| --- | --- | --- |
| Callback requests | Client address | 5 in an hour |
| Passwords | Client address, and account | 20 and 10 in 10 minutes |
| Links by email | Client address, and email address | 5 and 3 in an hour |

The count by account stops an attack that comes from many addresses. It also lets someone lock a customer out for ten
minutes: the link by email still works meanwhile.

## Invoice files

- The back end checks the size (5 MB at most) and that the content is a PDF, gives the file a random name, and keeps it
  behind an `InvoiceFiles` interface: a bucket when deployed, a folder locally. It calls Cloud Storage with
  `RestClient` and the token of its service account, as it does for Cloud Tasks: no library is added.
- A download goes through the back end, which checks whose invoice it is. There is no public or signed address.
- The row is deleted before the file: a failure leaves a file nobody can reach, removed by the daily work, never a line
  without its file.
- **Proposed until #219 is decided:** PDF files made elsewhere. Making them in the app would be another project.

## Delivery

- A part is closed or open per instance: `public-site`, `callback`, `customer-space`. It is closed unless the variables
  of the instance's GitHub environment say otherwise; the deployment gives them to the back end and to the build of the
  front end.
- Closed, its routes are refused to everyone by `RouteAccess`, and its links and pages do not show. With `public-site`
  closed, `/` leads to the administrators' sign-in, as today.
- The test instance has everything open. In production, each part opens once the conditions of the epic are met, with
  the owner's approval (#226), without a new version of the code.
- `noindex` is only removed from the public pages of an instance whose public site is open, in production.
  `scripts/check-hosting.sh` checks both cases.

## Where each issue goes

"Front" is the area. The features are those of the back end, unless said otherwise.

| Issue | Front | Features | Tables | Routes |
| --- | --- | --- | --- | --- |
| #149, #150, #151, #152 | Public | None | None | None |
| #153, #196 | Public (`legal`) | None | None | None |
| #154, #155, #156, #157 | Public (`callbackform`) | `callback`, `services` | `callback_request` | `POST /api/callback` |
| #158 | Public | `callback`, `auth` (count) | None | `POST /api/callback` |
| #159, #160, #162 | Administrators (`requests`) | `callback` | `callback_request` | `/api/callback-requests` |
| #161 | Administrators | `customer`, `services` | `customer` | `/api/customers` |
| #164 | None | `email`, `background` | `email_queue` | `/tasks/emails` |
| #165, #168 | Customer space (`customersignin`) | `customeraccount`, `email` | `customer_account`, `customer_link` | `/api/customer-sign-in/link`, `/password` |
| #166, #169 | Customer space (`customersignin`) | `customeraccount`, `auth` | `customer_account` | `/api/customer-sign-in`, `/api/session` |
| #167 | Customer space | `customeraccount`, `auth` (count) | None | `/api/customer-sign-in` |
| #170, #171, #178 | Customer space | `customerspace`, `appointment` | None | `.../appointments` |
| #172, #173, #174 | Customer space | `customerspace`, `customer` | None | `.../contact-details` |
| #175, #201 | Administrators (`notice`) | `notice` | `admin_notice` | `/api/notices` |
| #176 | Customer space | `customerspace`, `customer` | None | `.../installation` |
| #177 | Administrators | `appointment`, `services` | `appointment` | `/api/appointments` |
| #179 | Administrators | `services` | `service_duration` | `/api/service-durations` |
| #233 | Administrators | `availability` | None | `/api/free-slots` |
| #180 | Customer space | `customerspace`, `availability` | None | `.../free-slots` |
| #181, #182, #183, #184, #185 | Customer space | `customerspace`, `appointmentrequest` | `appointment_request`, `appointment_request_slot` | `.../appointment-request` |
| #186, #187, #188 | Administrators (`requests`) | `appointmentrequest` | `appointment_request` | `/api/appointment-requests` |
| #189, #190 | None | `appointmentrequest`, `email` | `email_queue` | None |
| #191 | Administrators (`requests`) | `callback`, `appointmentrequest` | None | `/api/waiting-counts` |
| #192, #193 | Administrators (`invoice`) | `invoice` | `invoice` | `/api/customers/{id}/invoices` |
| #194 | Customer space | `customerspace`, `invoice` | None | `.../invoices` |
| #195, #207 | None | Pages of `docs/` | None | None |
| #197 | Public (`callbackform`) | None | None | None |
| #198 | Customer space | None | None | None |
| #199 | Customer space | `customerspace` | None | `.../personal-data` |
| #200 | Customer space | `customerspace`, `customer` | None | `.../account` |
| #202 | Administrators (`invoice`) | `invoice` | `invoice` | `/api/invoices` |
| #203 | None | `callback` | `callback_request` | `/tasks/daily` |
| #204 | Administrators | `retention` | `customer`: those an administrator chose to keep | `/tasks/daily`, `/api/inactive-customers` |
| #205 | None | `history`, `contacts`, `calendar` | `change_log`, `contact_sync`, `calendar_sync` | None |
| #206 | None | `history`, `background` | `change_log` | `/tasks/daily` |
| #234 | Public | None (`firebase.json`, deployment) | None | None |

### Still open

- **#202 and #205 contradict each other.** #202 wants the invoices of a deleted customer found again; #205 wants no
  table to hold the name. Proposed: the invoice keeps the name once the customer is deleted, as the only exception,
  written in the privacy policy; otherwise the invoices are only found by their date.
- **#179 sets two durations, #217 asks for three.** Proposed: three, as both services in one visit may take less than
  their sum.
