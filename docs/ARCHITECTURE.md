# Architecture of the customer interface

How the sub-issues of the epic [#148](https://github.com/gbetton/ramonage-web/issues/148) are built: the public site,
the customer space, and what the administrators get to answer them. The stack, the hosting and the conventions stay
those of [CONVENTIONS.md](CONVENTIONS.md); this page only says what the epic adds to them.

**Status:** the choices numbered below were approved by the owner in December 2026
([#232](https://github.com/gbetton/ramonage-web/issues/232)). What still waits for a decision is marked
"Proposed until".

**How to use it:** before an issue of the epic, read the sections that concern it: its area of the front end, its
features, its tables and its routes. An issue that needs something else changes this page in the same pull request, with
the reason, and the owner approves it. The rules marked **(tested)** fail the build when broken.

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
  backend --> invoicing[Invoicing tool]
  backend -->|creates a task| tasks[Cloud Tasks]
  scheduler[Cloud Scheduler, every night] --> nightly[Backup job on Cloud Run]
  nightly -->|/tasks/daily, /tasks/backup-access| backend
  tasks -->|/tasks/...| backend
  backend --> mail[Email provider]
  backend --> google[Google Contacts and Calendar]
  backend --> firebase[Firebase Cloud Messaging]
  firebase --> android
```

New: the public site, the customer space, the daily work, the email provider, the invoicing tool and the messages to the
administrators' phones.

## Choices

| # | Topic | Choice | Why, and what was left out |
| --- | --- | --- | --- |
| 1 | Front end | One application, in three areas loaded separately (`lazy` routes) | A visitor downloads everything today: one script of 707 kB (212 kB compressed). Separate applications would mean several builds, and shared components to package |
| 2 | Search engines | The pages stay written by JavaScript, with a title and a description in the HTML; `noindex` everywhere except a list of public pages, in production only | Writing the pages as HTML at build time adds a second way to render, for three short pages; to reconsider if they are badly indexed |
| 3 | Customer routes | A `customerspace` feature with its own answers, which calls the existing features | Filtering the administrators' answers would leak a field, such as the notes, the day one is added |
| 4 | API contract | One file, `api/openapi.yaml`; the models of the customer space start with `Space` | The Android app pins that single file |
| 5 | Customer account | A `customer_account` table beside `customer`; passwords hashed with bcrypt by Spring Security's `DelegatingPasswordEncoder` | Already in the dependencies, and it can move to another algorithm later; Argon2 needs one more library |
| 6 | Free slots | Worked out by the back end, for the administrators and the customers; the apps keep the search for the *near* ones for the administrators, and the back end does it for the customers (#302) | One set of rules instead of three. The near slots need the roads, asked little by little: worked out by the back end, the first one would show later. A customer must not learn whose appointments are near, nor where: their slots are asked month by month instead |
| 7 | Slot waiting for an answer | Still offered to the other customers | Holding it would let requests block the agenda; the agenda is only taken when an administrator accepts |
| 8 | Daily work | The nightly backup job (#230) calls `/tasks/daily`, then makes the backup | The back end stops when unused, so a timer inside it does not run. 3 Cloud Scheduler jobs are free per billing account: one job of its own per instance would make 4. The backup is made even when the daily work fails, but it needs the back end for its access to Google Drive (#316) |
| 9 | Limits against abuse | The in-memory count of #137, made reusable, plus a hidden field in the callback form | No visitor data sent to a third party, nothing written to the database by a robot. A challenge such as reCAPTCHA is left for the day robots get through |
| 10 | Invoices | Read from a third-party invoicing tool through its API when they are asked for; the app stores none, only the link between a customer and the tool | Decided by the owner (#219). The tool stays replaceable, and keeps the invoices for the legal period. Files stored by the app would need a storage, its deletion on time, and an exception to the erasure of names |
| 11 | Delivery | Each finished part goes to `main`, closed to the visitors by a feature flag (#249, #250) until it is opened | Decided by the owner, in place of a branch kept until the epic is finished: small merges, few conflicts, and each part can be tried on the test instance |
| 12 | Opening | A switch per part, kept in the database of each instance and changed in the app by the primary administrator only: the public site first (#249), then the customer account (#250). Closed until it is used | Opens each part on its own, on each instance, without a deployment. A setting of the deployment needs one at each change |
| 13 | New requests on the phones | The back end tells the Android app through Firebase Cloud Messaging, by the Firebase installation ID (FID) of each phone; the message only gives the kind of request | Decided by the owner (#307). A regular check by the app is often 15 minutes late or more. Google has deprecated the registration tokens in favor of the FID. The app writes the text, so that it changes without a deployment, and nothing about the customer leaves |

## Front end

| Area | Addresses | Features | Who |
| --- | --- | --- | --- |
| Public site | `/`, `/mentions-legales`, `/confidentialite` | `home`, `callbackform`, `legal` | Everyone |
| Customer space | `/espace-client`, `/espace-client/rendez-vous`, `/espace-client/rendez-vous-passes`, `/espace-client/compte-supprime`, `/espace-client/connexion`, `/espace-client/mot-de-passe`, `/espace-client/mot-de-passe-oublie` | `customersignin`, `customerspace` | Customers |
| Administrators' app | The current ones, unchanged | The current ones, `requests`, `invoice`, `notice`, `company` | Administrators |

- Each area has its own layout and is loaded on its first visit. The public site and the customer space only import
  from `ui/`, `common/`, `api/`, `auth` and `address`, never from a feature of the administrators: an ESLint rule
  checks it **(tested)**.
- The screens of an area are listed in one file, `publicSite.ts`, `customerSpace.ts` or `adminApp.ts`, which `App.tsx` imports on the first
  visit; `App.tsx` itself only imports the addresses of the pages **(tested)**. When that file cannot be downloaded,
  `AreaErrorScreen` offers to try again.
- What two areas need moves to `ui/` (a component) or `common/` (logic); it is not imported from one area by another.
- The appointment panel of the home page and the sign-in of the customers share `CompanyPanelLayout`, as chosen by the
  owner (#296): going from one to the other only changes the white panel. Its dark side has the same title and area
  served as the home page (`CompanyTitle`, #244). `?pour=rendez-vous` in the address opens that
  panel, and tells the sign-in that the customer wants an appointment, to lead them to the free slots rather than to
  their space (`common/appointmentPurpose.ts`). Through Google, the session keeps it (`AppointmentPurpose`), since
  Google only sends back what Spring Security gave it.
- `RequirePublicSite` goes around every public page: it asks `GET /api/session` whether the public site is open, and
  sends everybody to the administrators' app while it is closed. The pages wait for that answer, under the logo and the
  name of the company, even when the back end is asleep: keeping the last answer in the browser could show a closed site
  again for a moment, and a public file on Cloud Storage is one more service per instance (#249).
- How to reach the company (phone, contact address) is set by the administrators in the app, so that it changes without a
  deployment: it is asked from `GET /api/company`, and shows once the back end answers. Setting it at build time, which
  would show it at once, was left out by the owner (#152). The name of the company, its activities and the area served
  are fixed texts of the front end, which show at once (#209, #244). So is the legal notice, with its own phone number
  and address: what the administrators set can be empty, and the law wants them there (#153). The privacy policy is a
  fixed text too, except the address to write to, which is the contact address set by the administrators (#223); until
  it is known, or when none is set, the page gives the postal address of the legal notice (#196).
- `GET /api/session`, public, says who is signed in, nobody, an administrator or a customer, and whether the public site
  and the customer account are open. It replaces `/api/me` as the first question of the home page, since `/api/me`
  answers 403 to a customer. It never opens a session.
- A visitor has no CSRF token: only `GET /api/instance` opens a session, and gives one. The front end calls it when a
  customer signs in or asks for a link, not when the page opens, so that a mere visit writes nothing to the database.
  `POST /api/callback` needs no token: it relies on no session.
- The callback form suggests towns while typing, asked from `GET /api/towns`, a public route of the `address` feature
  with nothing but names of towns. `GET /api/addresses` stays for the administrators.

## Back end

```mermaid
flowchart TD
  customerspace --> customer & appointment & appointmentrequest & availability & callback & invoice & customeraccount & address
  appointmentemail --> appointment & email & history
  appointmentrequest --> appointment & availability & email
  availability --> appointment & absence & workinghours & location
  customeraccount --> customer & email & company
  retention --> customer & appointment & customeraccount
  notice --> customer & appointment
  invoice --> customer
  callback --> customer & services
  waiting --> appointmentrequest & callback
  phone --> appointmentrequest & callback & background & admin
  sample --> callback & services
  appointment --> services
  alert --> admin & background & customer & email
  email --> background & contacts & admin & company & customer
```

`auth` is left out, as almost every feature uses it, and so are the links that already existed. `auth` itself uses
`background`, to delete the expired sessions with the daily work (#264).

| New feature | What it does |
| --- | --- |
| `services` | The kinds of service (`chimney-sweeping`, `roof-cleaning`) and how long each takes |
| `company` | What the public pages say of the company: its phone number, shown by the home page, and its contact address, shown by the customer space and its emails |
| `opening` | What the primary administrator opened to the visitors: the public site and the customer account |
| `callback` | The callback requests: sent by a visitor, listed and handled by the administrators, who create a customer from them |
| `customeraccount` | The accounts, the links by email, the sign-in with a password or Google |
| `customerspace` | The routes of `/api/customer-space/`, and nothing else: no table, no rule of its own |
| `availability` | The free slots, and how near another appointment one is offered to a customer |
| `appointmentrequest` | The appointment requests and their answers |
| `appointmentemail` | The emails about an appointment cancelled or moved: no table |
| `waiting` | How many callback and appointment requests wait for the administrators, for the menu of the app: no table |
| `phone` | The phones of the administrators, and the messages that tell them about a new callback or appointment request |
| `email` | The queue of the emails, and their sending through the connection of `contacts` to Google; `admin` tells whom a test may write to. Also what the emails about the visits share: the address of the customer, the links to their space and the contact address of the company |
| `alert` | The emails that tell the administrators of a client that goes on far beyond a limit |
| `invoice` | The link between a customer and the invoicing tool, and what is read from it |
| `notice` | What the administrators are told until they dismiss it |
| `retention` | The customers inactive for too long, deleted every night: no table, no route |

- **Dependencies (tested):** `FeatureDependenciesTest` lists which features each feature may import. A new feature, or
  a new dependency, is added there and here. Nothing depends on `customerspace`. To be told of a change, listen to its
  event (`CustomerChanged`, `CustomerDeleting`, `AppointmentChanged`, `CallbackRequested`, `AppointmentRequested`,
  `AdminRemoved`, `AttemptsRepeated`) rather than have the feature call you.
- **Customer routes (tested):** `customerspace` never imports an answer of the administrators, only the `Space...`
  models of the contract. The customer comes from the session (`signedInCustomer()`), and anything that is not theirs
  answers 404.
- **One route for the page:** `GET /api/customer-space/me` gives everything the customer space shows when it opens (name,
  contact details, installation, next and last appointments), as decided by the owner (#172), rather than a route for
  each part. `contact-details` and `installation` only change them, and answer the same thing. The routes of the
  administrators are not opened to the customers for that: they give and take the whole record, the notes included.
- **The past appointments apart:** `GET /api/customer-space/past-appointments` gives all of them, only when the customer
  opens their page (#285), since the list grows with each visit and the home of the space shows the last one only.
- **The personal data apart:** `GET /api/customer-space/personal-data` gives what is kept about the customer, for the
  file they download (#199). It is the only answer of the customer space with the notes, which a customer has the
  right to read; the front end writes the file from it. Hence its link to `callback`: a record created from a callback
  request is given with it.
- **Suggestions of addresses:** a customer who changes their address gets those of `GET /api/customer-space/addresses`,
  the same search as `GET /api/addresses`, which stays for the administrators.
- **One set of rules:** a customer changes their record through `CustomerBook`, and an accepted request becomes an
  appointment through `AppointmentBook`. The checks, the history, Google Contacts and Google Calendar then follow
  without new code.
- **Who made a change:** the services take an `Author`, an administrator (their address), the customer or the app by
  itself, instead of the address alone. In the columns that hold an address (`done_by`, `updated_by`), the customer is the word
  `customer`, which is no address and names nobody, and the app by itself (#204) is the word `automatic`. In the API,
  `doneBy` then holds this word, which the installed Android apps show as it is.

### Routes

[`RouteAccess`](../backend/src/main/kotlin/com/gbetton/ramonage/feature/auth/RouteAccess.kt) decides by address, not by
method: an address is never shared between two kinds of people. While the public site is closed, it refuses the routes
that only serve it, to everyone **(tested)**. The routes of the customers, sign-in included, are refused in the same way
unless both the public site and the customer account are open **(tested)**. `auth` declares what it needs to know as two
interfaces, `PublicSite` and `CustomerAccounts`, which `opening` implements. They are asked at each request, so `opening`
keeps the answer in memory for 10 seconds: a robot that calls in a loop does not make a query each time. A change applies
at once on the instance of the back end that receives it, and within 10 seconds on another one.

| For | Routes |
| --- | --- |
| Everyone, while the public site is open | `GET /api/company`, `POST /api/callback`, `GET /api/towns` |
| Everyone | `GET /api/session` |
| Everyone, while the customer account is open | `POST /api/customer-sign-in`, `POST /api/customer-sign-in/link`, `POST /api/customer-sign-in/password` |
| Customers, while the customer account is open | `/api/customer-space/...`: `me`, `past-appointments`, `contact-details`, `installation`, `addresses`, `free-slots`, `appointment-request`, `invoices`, `personal-data`, `account` |
| Administrators | `/api/company-settings`, `/api/site-opening` (changed by the primary one only), `/api/callback-requests`, `/api/appointment-requests`, `/api/free-slots`, `/api/service-durations`, `/api/customer-nearness`, `/api/notices`, `/api/waiting-counts`, `/api/phones`, `/api/phones/removal`, `/api/customers/{id}/invoicing`, `/api/invoicing-customers` |

## Data

```mermaid
erDiagram
  customer ||--o| customer_account : "signs in with"
  customer ||--o{ customer_link : "receives"
  customer ||--o{ appointment : has
  customer ||--o{ appointment_request : sends
  appointment_request ||--|{ appointment_request_slot : "1 to 3, in order"
  appointment_request |o--o| appointment : becomes
  customer ||--o| invoicing_link : "is, in the tool"
  customer |o--o| callback_request : "created from"
  admin_notice
  email_queue
  admin_phone ||--o{ phone_message_queue : "is told by"
  customer |o--o{ attempt_alert : "is signed in for"
  attempt_alert ||--o{ attempt_alert_email : "is told by"
  customer_link_request
  service_duration
  customer_nearness
  company_settings
  site_opening
```

| Table | Holds | When the customer is deleted |
| --- | --- | --- |
| `customer` | No new column: the insert types and heating systems are optional, for those who only want roof cleaning; no service is recorded, as decided by the owner (#161) | Deleted |
| `appointment` | New column `services`; those already recorded are for chimney sweeping | Deleted, as today |
| `customer_account` | Password hash, none for who only signs in with Google, and last sign-in | Deleted (`ON DELETE CASCADE`) |
| `customer_link` | Hash of a single-use link, the address it was sent to, its expiry | Deleted (cascade) |
| `customer_link_request` | The address typed to get a link, a customer's or not, and whether it is for a forgotten password, for the few seconds until the background work looks for its customer | Does not apply: emptied at each run |
| `appointment_request`, `appointment_request_slot` | Services, message, slots, state (`waiting`, `accepted`, `refused`, `cancelled`), who answered and when | Deleted (cascade) |
| `invoicing_link` | Identifier of the customer in the invoicing tool (unique) | Deleted (cascade); the invoices stay in the tool |
| `callback_request` | What the visitor gave, when it was sent and handled, and the customer created from it, at most one; the customer who has its phone number is looked for at each reading, never stored | Deleted with the customer created from it (cascade), or at the end of its own period, whichever comes first |
| `admin_notice` | What happened, and when it was dismissed | Deleted if it is about them (cascade); the one that tells of the deletion only holds the date and time freed |
| `email_queue` | The kind of email, the customer, and the change of the history that it tells, if any; never the address nor the text | Deleted (cascade) |
| `admin_phone` | The Firebase installation ID of a phone, and the administrator who signed in on it | Does not apply |
| `phone_message_queue` | The kind of request and the phone to tell, nothing about the customer | Does not apply: emptied once sent |
| `attempt_alert`, `attempt_alert_email` | The kind of attempt, the IP address, when, and the signed-in customer, for a day; the administrators still to be told | Deleted if they were signed in (cascade) |
| `change_log`, `contact_sync`, `calendar_sync` | The identifier of the customer, new in `change_log` and `calendar_sync`, without a foreign key | Kept without the name, which is erased by that identifier (#205) |
| `company_settings` | A single row: the phone number and the contact address of the company | Does not apply |
| `site_opening` | A single row: whether the public site and the customer account are open, and who last changed them | Does not apply |
| `service_duration` | Minutes for a sweeping and for a roof cleaning | Does not apply |
| `customer_nearness` | The longest road to another appointment for a slot to be offered to a customer, in kilometers or minutes | Does not apply |

- A list of services is a `TEXT[]` with a `CHECK`, like `customer.inserts`; a missing one means chimney sweeping for
  a new appointment, and changes nothing for an existing one, so that the calls of the Android app still work.
- "One phone number, one customer" is a unique index on `national_phone(customer.phone)`, which gives the two forms of a
  number the same value (#256). An email address is only checked in the code, as some records shared one before (#253).
- "One waiting request at most" is a unique index on the customer where the state is `waiting`, not only a check in the
  code.
- A migration takes the next number free on `main`. When `main` takes it first, the migration is renumbered while its
  branch is rebased. Once on `main`, it is deployed: it is never changed nor renumbered. Each one must work with
  the version of the back end already deployed.

### Deleting a customer

The customer (#200), an administrator, and the retention period (#204) all delete through `CustomerBook.delete`, in a
single transaction.

- **A planned appointment** keeps a customer from deleting their account (#201), by the same rule as their address
  (#175): nobody would be told of the visit cancelled. An administrator still can, and is told of it before confirming.
- **The retention period** (#204) deletes a customer by itself, as decided by the owner: no administrator is told
  before, nor can keep someone. Whether they are still inactive is checked again once their record is locked, so that an
  appointment or a sign-in of the last moment keeps them.
- **A new table that holds something about a customer** has a `customer_id` with `ON DELETE CASCADE`. A table that must
  outlive the customer has no foreign key, holds neither a name nor contact details, and says why in its migration.
- **The history** finds the lines of a customer by their identifier, never by their name, which another customer may
  share. The migration that adds the column fills it: from the line itself for a change of a customer, from
  `appointment` for a change of an appointment. An appointment already deleted cannot be linked any more, nor can a line
  written before its appointment was given to another customer: these lines lose their name at once. What is written
  about a customer outside of their own transaction, such as what became of a change sent to Google, first checks that
  they are still there with `CustomerStore.findToChange`.
- **The queues** only hold the identifier of a deleted customer. That is enough to delete the Google contact, through
  `google_contact_link`, and the calendar events. The changes of the same customer that still wait are dropped.
- **The sessions** are closed after the transaction. Since one may be opened meanwhile, each request of a customer also
  checks that their account still exists, and signs them out otherwise (`RemovedCustomerFilter`), as
  `RemovedAdminFilter` does for the administrators.
- **A test** creates a customer with something in every table, deletes them, runs the background work, then looks for
  the name, the phone number, the email address and the address in every text column of the database: a table added
  later is covered without a change.

## Customer accounts

- **Signing in** puts a `SignedInCustomer` in the session, with a password or with Google. With Google, Spring Security
  first gives an `OidcUser`, which is what an administrator is in `RouteAccess`: it never reaches the session, as the
  sign-in of the customers has a filter chain of its own, which keeps it for the request only. A test shows that such a
  customer gets 403 on the administrators' routes **(tested)**.
- **Google** uses a second registration, `google-customer`, with the same OAuth client and only `openid`, `email` and
  `profile`. Its return address, `/login/oauth2/code/google-customer`, is added to the client in the Google console.
- **A Google account** signs in the customer whose record has its address, once Google has verified it, and opens their
  account without a password if they have none. They can still choose one later, with the link for a first password. An
  account that is no customer's, or whose address several records share, is refused with the same message, which does
  not name the address, as chosen by the owner (#169).
- **`auth` does not depend on `customeraccount`**: it declares what it needs as two interfaces, `CustomerAccountHolders`
  and `GoogleCustomers`, which `customeraccount` implements.
- **A wrong password or an address without an account** gets the same answer, 401, after the same work: a password is
  checked against a made-up hash when there is no account. Neither the answer nor its duration tells which.
- **Links by email**, for the first password and for a forgotten one, are the same thing: 32 random bytes, of which the
  database only keeps the SHA-256 hash. The token is made when the email is sent, so that it never waits in the queue.
  It is placed after the `#` of the address, which the browser does not send to the servers, so it is in no log.
  It works for 1 hour, as chosen by the owner, and choosing a password uses up all the links of the customer. The link
  leads to `/espace-client/mot-de-passe` for the first password, and to `/espace-client/mot-de-passe-oublie` for a
  forgotten one; without a token, that same page asks for one. A customer who asks for a first password but has one gets
  an email that says so, without a token, as chosen by the owner (#168): the screen cannot tell them.
- **Known or unknown address:** the request does exactly the same work, that is, keep the address in
  `customer_link_request`; the background work `CUSTOMER_LINKS` then looks for the customer, and queues the email if
  there is one. Neither the answer nor its duration tells which. `email_queue` cannot hold the address: it only knows
  customers.
- **The passwords** have at least 8 characters, of 3 kinds among lower case, upper case, digits and others, as chosen by
  the owner. The CNIL accepts it when the attempts are limited: #167 comes before the customer account is opened. The
  same rule is checked by the front end (`common/password.ts`) and by the back end (`CustomerPasswords`).
- **One address, one record (#253):** `CustomerBook` refuses the address of another customer, with that address locked
  while it checks, so that two administrators at once cannot both take it. There is no unique index: the records that
  shared an address before the rule are kept as they are, and the list of customers shows them to the administrators
  until they are corrected.
- **The address signed in with** is the one of the record, read through `customer_id`: the account does not copy it.
  `CustomerBook` announces a changed address with `CustomerEmailChanged`, and the account and its links go with the
  previous one. A link keeps the address it was sent to, and only works while the record still has it.
- **Closing the sessions** of a customer deletes those of their id, by which Spring Session indexes them
  (`FindByIndexNameSessionRepository`), when the password changes or the customer deletes their account (`CustomerSessions`). When the address of the record
  changes, the account goes, and the customer opens it again with the new one; when the customer is deleted, it goes
  too. Without an account, `RemovedCustomerFilter` ends the session at its next request.
- **Who can have one,** as decided by the owner (#213): only the customers already recorded. An address shared by two
  records opens none, and the email asks to write to the contact address of the company, which `company` keeps. The
  screens tell everyone to write there when no email arrives. *Anyone could have one* would need a sign-up form, and
  accounts without a record.
- **Closed by default (#250):** the customer account is open only while its own switch and the one of the public site are
  both on. Closing the public site keeps the setting of the customer account, which opens again with it, as chosen by
  the owner. `CustomerAccounts.areOpen()` gives the answer, and what is not a route asks it too: the worker that sends
  the links by email (#165) and the sign-in with Google (`ClosedCustomerGoogleSignInFilter`). The pages under
  `/espace-client` go inside a `RequireCustomerAccount`, like `RequirePublicSite`, which sends everybody to the home
  page while it is closed. Once closed, `ClosedCustomerAccountsFilter` ends the session of a customer at their next
  request.

## Free slots and requests

- `availability` gives the starts, every half hour, where an appointment of a given duration fits, from the working
  hours, the absences and the appointments, in the time of France. For the administrators (`/api/free-slots`), a slot
  says whether it falls in an absence, since they can still book it, whether to suggest it, and which customers have an
  appointment beside it, for the apps to look for the near ones. For a customer (`/api/customer-space/free-slots`), it
  only gives the slots to suggest that are near another appointment, each with its start and its end, from the next day
  to 3 months ahead (#180), and nothing else. Nothing is suggested on a Sunday nor on a public holiday of metropolitan France, which `PublicHolidays`
  works out for each year.
- A slot is near for a customer when the road to the previous or to the next appointment of the half-day is within
  `customer_nearness`, one maximum for the whole instance, in kilometers or minutes; a half-day without any appointment
  is always offered (#302). In doubt, the slot is offered, as decided by the owner, since an administrator answers every
  request: for an address not located, and by the distance as the crow flies alone when the routing service does not
  answer. The customers beyond the maximum as the crow flies are far without their road being measured.
- The free slots of a customer are asked one month at a time, so that a month never waits for the roads of the others.
  Without a month, the back end gives the first one that has a slot.
- Sending a request checks that its slots are all still offered to this customer, and answers 409 with the reason otherwise, as when
  another request of the customer already waits.
- A request takes nothing in the agenda. Accepting it, in a single transaction, locks the request, checks that it is
  still `waiting`, calls `AppointmentBook.create`, which locks the appointments and refuses a slot taken meanwhile,
  then closes the request and queues the email. Two administrators at once, or a customer who cancels meanwhile, get
  409. The appointment takes the message of the customer as its notes.
- Refusing a request locks it in the same way, closes it and queues its email. Both answers are given at once, without a
  confirmation, as chosen by the owner. The email of an accepted request gives the appointment as it is when the email is
  sent, with no link while the customer space is closed. The one of a refused request is only a link to choose other
  slots: it is not sent while the space is closed, nor once the customer has sent another request.
- A request holds one to three slots, in order of preference, as decided by the owner (#182), and a message if the
  customer adds one, as long as the notes of an appointment (#183). Only the starts are kept: the end shown follows the
  durations of the services, like the appointment that accepting the request would make.
- The administrators read the waiting requests, the oldest first, from `GET /api/appointment-requests`, each slot free,
  taken by an appointment since, or past. A slot in an absence stays free, as they can book it. The app shows them on a
  page of their own, apart from the callback requests, and each one in the agenda (#186). `GET /api/waiting-counts`
  gives the two numbers shown in the menu, without loading the lists (#191).
- A customer cancels the request while it waits, with a single `UPDATE` on that state: nothing changes once an
  administrator has answered, the API then says so with 409, and the customer sees the answer (#185).
- An appointment for both services lasts the sum of the two durations, as decided by the owner (#179): 1 hour for a
  sweeping and 2 hours for a roof cleaning, until the administrators change them.

## Background and daily work

- What is new follows the existing way: the work waits in a table, written in the same transaction as its cause, and a
  `BackgroundWorker` does it all. Five kinds are added to `BackgroundWork`: `EMAILS`, `CUSTOMER_LINKS`,
  `PHONE_MESSAGES`, `ATTEMPT_ALERTS` and `DAILY`.
- **Emails:** `email_queue` keeps the kind, the customer and the change of the history to tell, if any, and the text is
  written when it is sent, by the feature that asked for it: its `EmailWriter`. A failure is tried again, up to 10 times
  in all, then logged without the address or the text. Except in production, an email only goes to the address of an
  administrator; locally, it is only logged, unless the developer has it sent.
- **Appointments cancelled or moved:** `appointmentemail` listens to `AppointmentChanged`, whoever made the change, and
  takes the dates from the history, as the appointment may be gone or moved again by the time the email is sent (#312).
  Each move has its own email. A change of the duration, the services or the notes alone sends none, nor does one of a
  visit already past, or moved to the past. An appointment given to another customer is cancelled for the previous one.
- **Phones:** a new request adds to `phone_message_queue` one message for each phone, so that only those that failed are
  tried again, up to 10 times in all, then logged without the identifier of the phone. A phone that Firebase no longer
  knows is removed, and so are those of an administrator who loses their access, which is checked again at each sending.
  Without a Firebase project, as locally by default, the messages are only logged.
- **Every day,** each feature removes what is too old, in a worker of its own for `DAILY`: the history (#206), the
  callback requests (#203), the expired links, the expired sessions (#264), the alerts on repeated attempts (#321), the
  inactive customers (#204). One that fails does not stop the others. Locally, it runs when the back end starts.
- The periods, decided by the owner (#220), are constants of the code, listed in [PERSONAL_DATA.md](PERSONAL_DATA.md).

## Limits against abuse

`ClientAttempts`, in `auth`, is a reusable count, with a maximum and a period, by any key. It stays in memory, with the
limits already accepted in CONVENTIONS.md ("Limits by client"). What is counted by client address only is a line of
`ClientLimitFilter`. Beyond the limit, the API answers 429.

| What | Counted by | Limit |
| --- | --- | --- |
| Callback requests | Client address | 5 in an hour, in place |
| Searches for towns, and for addresses by the customers | Client address, together | 100 in 10 minutes, in place |
| Passwords, and returns from Google | Client address, and email address for the passwords | 20 and 10 in an hour, in place |
| Links by email | Client address, and email address | 5 and 3 in an hour, in place |
| Changes of phone number by the customers | Client address, and customer | 20 and 5 in an hour, in place |

`ClientLimit`, in `auth`, counts by address, and publishes `AttemptsRepeated` once an address reaches twice its limit.
The `alert` feature then emails the administrators, as chosen by the owner (#321): see CONVENTIONS.md, "Alert on
repeated attempts".

The count of the passwords by email address, a customer's or not, stops an attack on an account that comes from many
network addresses. It also lets someone keep a customer from signing in for up to an hour. The customer has a way out:
choosing a new password with a link by email starts the count of their address again, but not the one of the network
address. Using up the links of the customer does not close it, as each one reaches their mailbox and works for an hour.
Someone who insists can still use up both counts again once a password is chosen, and so keep the customer out until the
links are accepted again, an hour after the first: a risk accepted, as the sessions already open go on.

## Invoices

- The invoices are made and kept in a third-party tool, still to be chosen (#219). The back end reads them when they are
  asked for, and stores none.
- What is specific to the tool stays behind an `InvoicingTool` interface of the `invoice` feature: look for a customer,
  list their invoices, get a PDF. It is called with `RestClient`, with a timeout, like the other services. Locally and
  on the test instance, made-up invoices answer instead.
- An administrator links each customer to the tool (#192). The app never does it from a name or an email address, which
  two customers may share. The identifier is unique in `invoicing_link`.
- A customer asks for an invoice by its identifier; the back end first checks that it is in the list of the customer
  linked to the session, else it answers 404. The PDF goes through the back end, and the address in the tool is never
  given.
- When the tool does not answer, the API says so (503), and the rest of the page works. The key of the tool is in the
  Secret Manager of the production instance only, read-only if the tool allows it.
- **Still open:** #202 is only needed if the tool does not keep the invoices for the legal period. Keeping them in the
  app would contradict #205, which wants no table to hold the name of a deleted customer.

## Delivery

- The branch `epic/148-customer-interface`, which kept the first parts, goes to `main` with the flag of the public
  site (#249), and is not used after that.
- Then each issue has its own branch, which starts from `main` and goes back to it through a pull request, as for the
  rest of the app.
- What visitors or customers could reach before it is ready goes to `main` behind a flag that is closed by default, and
  that the back end checks too: #249 for the public site, #250 for the customer account.
- `main` deploys the test instance, where each part is tried with its flag open, on made-up data. The owner goes
  through the opening conditions there (#226).
- A version tag deploys production and opens nothing by itself: each flag is opened there once its conditions are met.
- `noindex` is only removed from the public pages, and only by the deployment of production.
  `scripts/check-hosting.sh` checks both instances.
