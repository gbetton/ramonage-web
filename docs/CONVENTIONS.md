# Project conventions

These are the defaults for this project. Change them through a pull request that also updates this document.

## Technical decisions

The web app has three parts: a back end, a front end and an API; the Android app lives in ramonage-android. Each
decision is recorded here, with its reason, in the pull request that introduces it. The code is mostly written with
an AI assistant and little reviewed by hand, so the stack favors strict typing and compile-time checks: the compiler,
static analysis and tests catch most mistakes instead of a human reviewer.

| Topic | Decision | Reason |
| --- | --- | --- |
| Back end | Kotlin with Spring Boot 4, on Java 25 | Strict typing; batteries included; same language as Android |
| Build | Gradle Kotlin DSL with a version catalog (`gradle/libs.versions.toml`); the Java toolchain is downloaded by Gradle | The same kind of build as the Android app of ramonage-android; one place for dependency versions |
| Database | PostgreSQL, migrations with Flyway | Relational data; versioned schema |
| API | REST over JSON, contract-first: `api/openapi.yaml` generates the Spring interfaces (openapi-generator) and the TypeScript types (openapi-typescript + openapi-fetch) | One API for web and Android |
| Front end | React with TypeScript in strict mode, built with Vite; React Router for navigation, TanStack Query for API calls | Compile-time checks on the web too; the most common React setup |
| Styles | CSS Modules, typed by typed-css-modules; design tokens in `frontend/src/styles/global.css`; fonts from Fontsource | Plain CSS scoped per component; an unknown class fails the type check |
| Sign-in | Google account only (OpenID Connect) through Spring Security `oauth2Login`; sessions kept in the database by Spring Session JDBC, under the `__session` cookie; CSRF token kept in the session and given to the front end in the `XSRF-TOKEN` cookie | No password to store; administrators already have Google accounts; a session outlasts a restart of the back end, and `__session` is the only cookie Firebase Hosting forwards |
| Sign-in from the Android app | A Google ID token obtained by Credential Manager, checked by the back end with Google's library (`com.google.api-client`, `GoogleIdTokenVerifier`), which then opens the same session as the web sign-in (`POST /api/sign-in/google`); to sign in again without a panel, a one-time server code that the back end exchanges for an ID token (`POST /api/sign-in/google/code`) | Google's own check of its tokens; the app then uses the API exactly as the browser does |
| Sign-in attempts | At most 20 sign-ins with a Google code per client address (per /64 network in IPv6) in 10 minutes, the web and the Android app together, counted in memory by the back end, without a library; no limit for all the clients together | Made-up codes sent in a loop cannot have Google limit the OAuth client; a count in the database would let robots keep it awake, one in front of Cloud Run needs a paid load balancer, and a limit for everyone would let one robot block every administrator |
| Address suggestions | Base Adresse Nationale, through the IGN Géoplateforme geocoding service (`data.geopf.fr/geocodage`), asked by the back end (`GET /api/addresses`, `GET /api/customer-space/addresses` for the customers, and `GET /api/towns` for the visitors, towns only) | Free and official; the IGN never sees the users' IP addresses, and its URL lives in one place |
| Road distances | Customers' addresses located by the same IGN geocoding service, in the background, and kept in `customer_location`; the road by car between two customers measured by the IGN Géoplateforme routing service (`data.geopf.fr/navigation/itineraire`, `bdtopo-osrm`), asked by the back end (`GET /api/customers/{id}/distances`, and to offer a customer only the slots near another appointment) | Free, official and without a key, like the addresses; gives the driving time too; the IGN never sees the users' IP addresses |
| Day route map | Leaflet with react-leaflet; the Plan IGN v2 tiles of the IGN Géoplateforme (WMTS, Web Mercator), asked by the back end (`GET /api/map-tiles/{z}/{x}/{y}`); the road through the day's customers measured by the same IGN routing service (`GET /api/day-route`) | Light and common map library; free and official tiles without a key, from the same provider as the addresses and the roads; the IGN never sees the users' IP addresses |
| Google Contacts | Google People API, called by the back end with Spring's `RestClient`; access granted in the app by the instance's Google account, its refresh token stored in the database, encrypted (AES-GCM) with a key from the configuration; changes sent in the background | No extra library; the token never reaches the browser; saving a customer never waits for Google |
| Google Calendar | Google Calendar API, called with Spring's `RestClient` like Google Contacts, with the same consent and the same background work; a separate calendar created by the app, with the scope `calendar.app.created` | No access to the other calendars of the account; the owner can hide it or change its color; nothing more to install |
| Emails | Gmail API, called with Spring's `RestClient` like Google Contacts, with the same consent and the same background work; scope `gmail.send`; from the address of the connected account, a Google Workspace one in production, or from another one set per instance (`EMAIL_SENDER`) | No price beyond the Workspace subscription, no new secret, and no reading of the mailbox, unlike SMTP with an app password; works with the free account of the test instance, unlike the SMTP relay of Workspace; no library, the message being plain text |
| Messages to the administrators' phones | Firebase Cloud Messaging, through its HTTP v1 API called with Spring's `RestClient`, as the service account of the back end; each phone known by its Firebase installation ID (FID); messages with data only, in the background | Tells a phone at once, even asleep, at no cost; no new library or secret, unlike the Firebase Admin SDK; the registration tokens are deprecated; the app writes the text of the notifications |
| Agenda | A weekly grid written for the app (CSS grid), no calendar library | One view, the week; no dependency; same style as the other pages |
| Dates (front end) | Native `Date` and `Intl.DateTimeFormat`, no date library | Enough for weeks and times; nothing to install |
| Appointment times | Start stored as `TIMESTAMPTZ` with a duration in minutes; ISO 8601 date-times with an offset in the API; shown in the time of France, whatever the time zone of the browser (`common/franceTime.ts`) | One unambiguous instant, even at the clock changes; the end always follows the start; the visits take place in France |
| Empty fields (API) | An empty optional field is left out of the JSON, never `null` (`spring.jackson.default-property-inclusion: non_null`) | As `api/openapi.yaml` and the generated TypeScript types describe it |
| Instances | One deployment per instance (test, production) of the same app, each with its own PostgreSQL database; selected by the Spring profile | Test data can never reach production |
| Hosting | One Google Cloud and Firebase project per instance (`ramonage-betton-test`, `ramonage-betton`); the front end on Firebase Hosting (`<project>.web.app`), which forwards the back end's paths to the back end on Cloud Run in Belgium (`europe-west1`); the database on Neon in Frankfurt (`aws-eu-central-1`), through a direct connection; the background work through Cloud Tasks, in the same region; the secrets in Secret Manager (see "Secrets"); the back end's container image built from a multi-stage `Dockerfile` (Gradle build, a training run that writes the JVM's AOT cache, then a JRE-only image, see "Back end start"); deployed by GitHub Actions through Workload Identity Federation, the test instance on every merge on `main`, the production instance on a version tag `vX.Y.Z` of a commit of `main`, after a manual approval, the tag giving the version of the back end (`dev` elsewhere) | No cost within the [free quotas](DEPLOYMENT.md#free-quotas); no server to maintain; data in the European Union; no stored key; `europe-west1` rather than Paris, which has no Cloud Tasks and which Firebase Hosting does not recommend for its forwarding; the advisory locks and the migrations need a session that a pooled connection does not keep; an image built the same way locally (`docker build`) and in CI |
| Secrets | Two per instance in Secret Manager, one for the back end and one for the backup job, each a JSON object with all its values and a single version, the previous one destroyed at each change; read by Spring Boot itself (`SPRING_APPLICATION_JSON`), and with `jq` by the backup | Only 6 versions are free for both instances together, and one secret per value took 11 per instance; JSON takes any character, in a format that every tool reads, unlike `NAME=value` lines; each service account reads only its own values |
| Database backup | Every night, a Cloud Run job started by Cloud Scheduler: `pg_dump`, encrypted with `age`, uploaded with `rclone` to the Google Drive of the instance's Google account (scope `drive.file`), with a temporary access given by the back end, kept 30 days; a log-based alert of Cloud Monitoring e-mails the failures | Out of Neon, whose Free plan only goes back 6 hours; renewed by the consent of the app, without a script to run every week; a job that never holds the lasting access, at the price of no backup while the back end is down; no access to the database for GitHub, unlike a scheduled workflow; Google never holds the private key; a plain container image, easy to move to another host |
| Back end start | An AOT cache of the JVM, written by a training run while the image is built, and only the JVM's quick compiler (`-XX:TieredStopAtLevel=1`) | The back end stops when nobody uses it: the first answer comes sooner, without an instance billed all the time; long computations would be slower, but the back end mostly waits for the database and other services |
| Customer interface (epic #148) | The public site, the customer space and the administrators' app are three areas of one front end, loaded separately; the customer space has its own routes and answers | A visitor does not download the administrators' app, and a customer never receives a field meant for the administrators; see [ARCHITECTURE.md](ARCHITECTURE.md) |
| Customers' passwords | Hashed with bcrypt by Spring Security's `DelegatingPasswordEncoder` | Already in the dependencies; can move to another algorithm later |
| Free slots | Worked out by the back end for the administrators and the customers; the apps only look for the near ones | One set of rules for the web, the Android app and the customer space |
| Daily work | The nightly backup job calls `/tasks/daily` before the backup | The back end stops when unused, so a timer inside it does not run; no second Cloud Scheduler job per instance, which would leave the free quota; the backup is made even when that work fails |
| Limits against abuse | The in-memory count of the sign-in attempts, made reusable: for each client address, at most 5 callback requests in an hour, 100 searches for towns or, by a customer, for addresses in 10 minutes, and 20 sign-ins of customers in an hour, at most 10 with a password for the same account; a hidden field in the callback form, which refuses the request when filled in | No visitor's data sent to a third party; a robot writes nothing to the database; for the passwords, 10 attempts in an hour is the example given by the CNIL (deliberation 2022-100, point 43) |
| Invoices | Read from a third-party tool through its API, never stored | The tool keeps them for the legal period; it stays replaceable |
| Android app (ramonage-android) | Native Kotlin with Jetpack Compose | Same language as the back end |
| Formatting | ktlint through Spotless (Kotlin), Prettier (front end) | Automatic, never discussed in review |
| Static analysis | detekt (Kotlin), ESLint (TypeScript), warnings as errors | Catches code smells early |
| Tests | JUnit 5, MockK, Testcontainers; Vitest, Testing Library; Playwright | Replace most manual review |
| Test coverage | Kover (Kotlin), Vitest with its v8 provider (front end); the checks fail below 80 % of the lines | Understands Kotlin; built into Vitest; untested code is visible |
| User-facing strings | react-i18next; `messages.properties` (Spring); `strings.xml` (Android) | Typed keys |
| Dependency updates | Renovate (Gradle, npm, GitHub Actions, Docker Compose, Dockerfile), listed in its Dependency Dashboard issue, minor updates grouped | A pull request only for the updates chosen; commit messages in Conventional Commits |
| Secret detection | Gitleaks, run from its Docker image over the whole Git history and the staged changes | Widely used; same check locally and in CI |

Details:

- **Back end:** Spring Boot is the most widely used and documented JVM framework, with security, scheduled tasks
  (appointment reminders) and e-mail built in. Kotlin adds null safety checked at compile time.
- **Database:** customers, homes, flues, appointments and interventions are relational data; constraints are enforced
  by the database and every schema change is a versioned migration.
- **API:** contract-first. The OpenAPI contract is written first and reviewed in pull requests; the Spring interfaces,
  the TypeScript client and the Android client of ramonage-android are generated from it, so a gap between the code and
  the contract fails the build instead of failing in production.
- **Front end:** JavaScript is unavoidable on the web; strict TypeScript and the generated API client give checks close
  to Kotlin's. TypeScript stays on 5.9 until openapi-typescript and typescript-eslint support newer versions.
- **Formatting:** ktlint follows the official Kotlin style and reads [`.editorconfig`](../.editorconfig) (4 spaces
  for Kotlin, 2 elsewhere); Spotless runs it from Gradle and can format other files too.
- **Tests:** JUnit 5 and MockK for Kotlin unit tests; Testcontainers runs integration tests against a real PostgreSQL,
  so Docker is needed locally and in CI; Vitest and Testing Library for React; Playwright for end-to-end tests of the
  key journeys (booking an appointment, creating a customer).
- **Test coverage:** measured on every test run, without the code generated from the OpenAPI contract. Kover for the
  back end: `./gradlew :backend:build` fails below 80 % of the lines, and the HTML report is in
  `backend/build/reports/kover/html/`. Vitest's v8 provider for the front end: `npm test` fails below 80 % of the
  lines, and the HTML report is in `frontend/coverage/`; to run a single test file, add `--coverage.enabled=false`,
  since one file alone does not reach the minimum. CI publishes both reports and shows both rates in the summary of
  each run; on `main`, it also updates the badges of README.md (shields.io files on the `badges` branch, written by
  [`scripts/coverage-badge.sh`](../scripts/coverage-badge.sh), with the usual colors of shields.io). Raise the
  minimum when the coverage allows it; never lower it to let a change in.
- **Styles:** each component has a `<Component>.module.css` file; `npm run generate` writes its `.d.ts` (ignored by
  Git), so TypeScript rejects a class that does not exist. Colors, fonts and sizes come from the CSS variables of
  `global.css` (style "Suie et braise"). The fonts (Space Grotesk, Inter) come from the Fontsource npm packages and are
  served by the app: no request to Google Fonts, which would send every visitor's IP address to Google.
- **Sign-in:** the browser goes to `/oauth2/authorization/google` and comes back to `/clients` with a session cookie,
  or to `/connexion?erreur=...` on failure. The API answers 401 instead of redirecting, and the front end shows its
  own sign-in screen. Every request that changes data sends back the `XSRF-TOKEN` cookie in the `X-XSRF-TOKEN`
  header (done by the API client); the back end checks it against the token kept in the session, as Firebase Hosting
  forwards no cookie but `__session`. Only a session already open keeps a token, and only `GET /api/instance` opens
  one before signing in, for the Android app: a request from a robot, even a refused one, writes nothing to the
  database. The expired sessions are deleted by the daily work, not by the timer of Spring Session, which does not run
  while the back end is stopped and would keep the database awake. The back end trusts the
  `X-Forwarded-*` headers of Firebase Hosting and Cloud Run (`server.forward-headers-strategy: framework`): its cookies
  are then `Secure`, and the return from Google goes to the `web.app` address. Each instance has its own Google OAuth
  client.
- **Sign-in of the customers with Google:** the same, through `/oauth2/authorization/google-customer`, to
  `/espace-client`, or `/espace-client/connexion?erreur=...` on failure. A filter chain of its own
  ([`SecurityConfig`](../backend/src/main/kotlin/com/gbetton/ramonage/feature/auth/SecurityConfig.kt)) keeps the Google
  account out of the session: see [ARCHITECTURE.md](ARCHITECTURE.md#customer-accounts).
- **Sign-in from the Android app:** the app asks Credential Manager ("Sign in with Google") for an ID token, with the
  instance's Google OAuth client ID, the web one, as `serverClientId`, and sends it to `POST /api/sign-in/google`.
  The back end checks it with `GoogleIdTokenVerifier`: signature against Google's keys (fetched from Google and cached
  until they expire), issuer (`accounts.google.com`, with or without `https://`), expiry, and audience (that client
  ID). It then applies the rules of the web sign-in ([`AdminOidcUserService`](../backend/src/main/kotlin/com/gbetton/ramonage/feature/auth/AdminOidcUserService.kt)),
  and opens the same session, under a new id, kept by the session cookie: the other endpoints, the check of removed
  administrators and `POST /api/logout` work unchanged. It answers 401 for a token that is not valid, 403 with the
  code `not_admin` for an account that is not an administrator, and 503 when Google's keys cannot be fetched. Like
  every change, the request sends back the `XSRF-TOKEN` cookie of an earlier answer (such as `GET /api/instance`) in
  the `X-XSRF-TOKEN` header: no exception to the CSRF protection. The token is never logged nor sent back. The tests
  sign made-up tokens with a made-up key, kept in `backend/src/test/resources/auth/`.
- **Signing the Android app in again:** once the session has ended, the app asks Google, without showing anything, for a
  one-time server code of its last account (`AuthorizationClient`, `setAccount`, `requestOfflineAccess` with the same
  client ID, scopes `openid`, `email` and `profile`), and sends it to `POST /api/sign-in/google/code`. The back end
  exchanges it at Google's token endpoint with the instance's client ID and secret, then treats the ID token it gets
  exactly as above. The access token, and the refresh token if Google gives one, are dropped at once; the code is never
  logged nor sent back. It answers 401 for a code that is not valid, expired or already used, and 503 when Google cannot
  be reached or refuses the back end itself. The app must not ask for a new refresh token each time
  (`forceCodeForRefreshToken`): Google keeps a limited number per account and client, and drops the oldest, which could
  be the one of the contacts.
- **Limits by client:** beyond a limit,
  [`ClientLimitFilter`](../backend/src/main/kotlin/com/gbetton/ramonage/feature/auth/ClientLimitFilter.kt) refuses the
  return of the web sign-in (`/connexion?erreur=trop-de-tentatives`, or `/espace-client/connexion` for a customer) and
  `POST /api/sign-in/google/code` (429) without calling Google, `POST /api/callback` and `POST
  /api/customer-sign-in/link` (429) without storing anything, `POST /api/customer-sign-in` (429) without checking the
  password, and `GET /api/towns` and `GET /api/customer-space/addresses` (429) without asking the address service: the
  form then shows no suggestion. Every
  attempt counts, whatever its outcome, and a count starts again once the period of its first attempt is over (ten
  minutes, or an hour for the callback requests, the links and the customers' sign-ins). The links and the customers'
  sign-ins are counted by e-mail address too, a customer's or not, by their controller; choosing a new password starts
  the count of the customer's sign-ins again. `PUT /api/customer-space/contact-details` (429) counts the changes of
  phone number by customer and by client address, an hour too, in
  [`PhoneChangeLimit`](../backend/src/main/kotlin/com/gbetton/ramonage/feature/customerspace/PhoneChangeLimit.kt), as
  the refusal of a number tells that it is another customer's. Each of the two Cloud Run instances at most counts on its
  own, and forgets when it stops. The client's address is read from the end of `X-Forwarded-For`, as measured on the
  test project in December 2026: Firebase Hosting drops the header a client sends and gives `client, Google proxy`;
  Cloud Run, which anyone can also call directly, adds the address of its caller at the end. So the last address is the
  client, or the one before when the last is a proxy of Firebase Hosting. An attack from very many addresses stays
  possible.
- **Alert on repeated attempts:** when a client address reaches twice one of these limits, each administrator gets an
  e-mail from the app, as a person stops once told to wait and a robot goes on. The `alert` feature sends it in the
  background, once a day for each address and kind of attempt, and 20 times a day at most in all, so that an attack from
  many addresses does not use up what Gmail lets the app send. It tells the kind of attempt, the time, the address and
  the signed-in customer, never what was typed; the log tells only the kind. Cloud Monitoring, which tells of a failed
  backup, was left out: Google plans to charge for each alert from September 2027.
- **Hidden field:** the callback form has a `subject` field that visitors do not see; a robot that fills it in gets 400,
  and the form shows its usual message of a failed sending, so that a visitor whose browser filled it knows it.
- **Administrators:** an account can sign in if it is the primary administrator of the instance's configuration or
  is in the `admin` table, managed in the app. Addresses are stored and compared in lower case. Each request checks
  that the signed-in account is still an administrator, so a removed one is signed out at once.
- **Who can call a route:** the session holds an administrator (their Google account) or a customer
  ([`SignedInCustomer`](../backend/src/main/kotlin/com/gbetton/ramonage/feature/auth/SignedInCustomer.kt)), never both.
  Each route is declared in [`RouteAccess`](../backend/src/main/kotlin/com/gbetton/ramonage/feature/auth/RouteAccess.kt)
  as public or for administrators; one that is not is refused to everyone, and fails `RouteAccessTest`. The customer
  routes start with `/api/customer-space/` and take the customer from the session (`signedInCustomer()`), never from the
  request.
- **Address suggestions:** the back end asks `ramonage.address.search-url` (the IGN service, which replaced
  `api-adresse.data.gouv.fr` in January 2026) for at most five addresses, and gives up after three seconds: the
  address can always be typed in full. The front end waits for a pause in the typing before asking.
- **Background work:** what there is to do waits in the database, and each run does all of it: the addresses not located
  yet, and the `contact_sync_queue`, `calendar_sync_queue`, `email_queue`, `phone_message_queue` and
  `attempt_alert_email` tables for Google Contacts, Google Calendar, the emails, the messages to the phones and the
  alerts to the administrators, written in the same transaction as the customer, the appointment or the request, and
  `customer_link_request` for the addresses that asked for a link. Locally, the work runs in the back end itself, on one
  thread per kind of work. On Cloud Run, which barely runs the back end once a response is sent, a queue set by
  `ramonage.background.cloud-tasks.*` has it done: each change creates a Cloud Tasks task (through its REST API, with
  the token of the service account that Cloud Run runs the back end as), which calls `POST /tasks/<work>` with an ID
  token of the tasks' service account; the back end checks that token with Google's library, and answers once the work
  is done, so that Cloud Run keeps it running meanwhile. A failed call is tried again by Cloud Tasks, which waits up to
  30 minutes for an answer (`dispatchDeadline`), the longest it allows; the Cloud Run service must let a request last as
  long (`gcloud run deploy --timeout=1800`, set by the deployment), else a long catch-up is cut after 5 minutes. A run
  holds a PostgreSQL advisory lock on a connection of its own, so that a kind of work never runs twice at once, even
  when Cloud Tasks calls again during a long run: such a call is answered 409, and tried again later. A task that cannot
  be created leaves the work waiting for the next change, start or night. Each start asks for all that waits
  (`BackgroundCatchUp`) before the web server opens its port: Cloud Run then takes the back end for started, and leaves
  it too little CPU to reach Cloud Tasks. These tasks call the back end 30 seconds later, once it answers; the first one
  that cannot be created ends the catch-up, so as not to hold back the start. The nightly job asks again for all that
  waits, with the daily work, which fails when Cloud Tasks still cannot be reached: the job then tries again.
- **Daily work:** each feature that has something to do every day has a `BackgroundWorker` of its own for
  `BackgroundWork.DAILY`; one that fails does not stop the others. On Cloud Run, the nightly job
  ([`backup.sh`](../backup/backup.sh)) calls `POST /tasks/daily` before the backup, with an ID token of its own service
  account (`ramonage.background.cloud-tasks.nightly-service-account`), the only one allowed to ask for this work, and
  for no other work. It tries again 3 times. When the work still fails, the backup is made, then the job fails, which sends
  the e-mail of the backups; Cloud Run runs a failed job once more, so the work gets a second chance and the backup is
  made twice. Locally, each start of the back end does the daily work.
- **Access of the backups:** the nightly job then calls `POST /tasks/backup-access`, with the same ID token, for an access
  token to Google Drive. The back end asks Google for one limited to `drive.file`, from the refresh token of the connected
  account: the job never receives that token, nor the key that encrypts it, and reaches neither the contacts, nor the
  calendar, nor the emails. Without the permission, or when Google does not answer, it answers 503 and logs the reason;
  the job fails without a backup. Neither side logs a token.
- **Road distances:** each customer change, and each start, has the addresses not located yet, or changed since,
  located in the background, one address at a time; an address the service is not sure of (score under 0.5) is kept as
  not found. The roads are asked at the same time, on virtual threads, with a five-second timeout each, and kept in
  memory; a road the service does not give is left out. Neither the addresses nor the locations are logged. The tests
  turn the background location off (`ramonage.location.locate-addresses`).
- **Google Contacts:** an administrator connects the account of `DEFAULT_ADMIN_EMAIL` from the history page
  (`/oauth2/google-contacts`, with PKCE and offline access); another account is refused. The refresh token is
  encrypted with the JDK's AES/GCM and `GOOGLE_CONTACTS_TOKEN_KEY` (Spring Security's `Encryptors` are deprecated).
  Each customer change is published as an event, waits in `contact_sync_queue` and is sent in the background, in
  order. At each connection, the same work then deletes the contacts of the customers deleted while Google could not
  be reached (also at each start of the back end), and sends the customers without a contact yet, one every 3 seconds
  to stay within Google's per-minute quotas; it stops if the account cannot be reached. A customer is linked to the
  contact it created, or to an existing contact with the same e-mail or phone that no other customer is linked to, so
  nothing is duplicated and deleting a customer never deletes another's contact. The deletion of a customer waits as
  their identifier alone, and drops their changes that still wait, which hold the whole record. Each operation and its
  failure are kept in the history for 6 months, without the name of a customer deleted since; a failure is not retried at
  once: the customer is sent again at its next change. A revoked access disconnects the account, unless it
  was connected again meanwhile.
- **Renewal of the consent:** while the OAuth app is in "Testing", Google ends the access 7 days after the consent, so the
  account is asked again at its first sign-in on the web from 5 days after the last one. Not at every sign-in: Google
  keeps a limited number of refresh tokens per account, and drops the oldest. `GOOGLE_CONSENT_RENEWAL=false` turns it off
  for an instance whose OAuth app is published. The same consent asks for the contacts, the calendar, the emails and the
  backups (`drive.file`).
- **Google Calendar:** the consent of the contacts also asks for `calendar.app.created`; an account connected before is
  asked again at its next sign-in, and its contacts go on meanwhile. Each appointment change is published as an event
  and waits in `calendar_sync_queue`, which only holds which appointment to send: it is sent as it is by then, or its
  event is deleted once it is gone, so the order and the repeats do not matter. The event has the id of its appointment
  (the digits of its UUID), so Google itself refuses a second one, even when an answer was lost. The upcoming
  appointments of a customer are sent again when it changes. `google_calendar_event` keeps which appointments may have
  an event: at each connection and each start, the upcoming ones without one, the deleted ones that still have one and
  those that failed are sent. A calendar deleted by its owner is created again, with the upcoming appointments. The
  times are sent in UTC with the time zone of France. The sample appointments of a local test instance are sent too,
  unlike its sample customers, so that the calendar shows the same as the app. Only the failures and the changes are
  kept in the history (`calendar_sync`), for 6 months. If Google creates the calendar but its answer is lost, an empty
  calendar stays in the account, to delete by hand: the scope does not let the app list the calendars.
- **Emails:** a feature asks for one with `EmailQueue.add`, in the transaction of what causes it, and has an
  `EmailWriter` that writes it when it is sent. The deployment sets `RAMONAGE_EMAIL_SEND=true` and
  `RAMONAGE_EMAIL_SITE_URL`, the address of the site for the links in the emails, without which the back end does not
  start; the production instance refuses one that is not in HTTPS. Locally, the emails are only logged, unless the
  developer sets the same in `config/application-local.yaml` (see the example beside it); the production instance
  refuses to only log them. The other instances, local or test, only write to their administrators. The failures are
  tried again by Cloud Tasks, up to 10 times in all, and logged without the address or the text. Gmail keeps a copy of
  each email in the "Sent" folder of the account, and replaces a sender address that the account does not declare by its
  own.
- **Messages to the phones:** the Android app gives the FID of the phone to `POST /api/phones` each time Firebase
  registers it, and to `POST /api/phones/removal` before it signs out: in the body, as the addresses are logged. A new
  request publishes an event, which queues one message per phone, in the same transaction. The message holds
  `data.kind`, `callback-request` or `appointment-request`, has the high priority, which wakes the phone up, and is
  dropped if the phone stays off for a day. `RAMONAGE_PHONES_FIREBASE_PROJECT`, set by the deployment, names the Firebase
  project; without it, the messages are only logged. If the answer of Firebase is lost, a phone may be told twice, rather
  than never.
- **Appointments:** the agenda shows a week, Monday to Saturday from 8 h to 19 h, widened to Sunday and to the hours
  of any appointment outside them. An appointment fills slots of 30 minutes, on the hour or the half hour, ends on the
  day it starts (in the time of France, as the agenda shows it), and never overlaps another: the back end checks it after locking the `appointment` table for writing (`LOCK TABLE ... IN SHARE
  ROW EXCLUSIVE MODE`), so two administrators cannot take the same slot at once, and answers 409 otherwise. The text of
  each block gets smaller until it fits its slot, measured in the browser. The front end asks for the
  appointments that start in the week (`GET /api/appointments?from=...&to=...`, at most 31 days), with the offset of
  France; the front-end tests run with `TZ=Europe/Paris`, so they give the same results on every machine. An appointment is deleted with its customer.
- **Absences:** an absence belongs to the instance, like the working hours: a whole day, or a slot of a day on the
  half hours of the working hours (06:00 to 22:00), stored as a date and times without a zone, in the time of France,
  with an optional text of 200 characters at most. Appointments are never checked against the absences: a slot during
  an absence stays bookable, only grayed in the appointment form, which gets it with the free slots of the month
  (`GET /api/free-slots?from=...&to=...`). Its `worked` field tells the days that are not worked, a Sunday, a public
  holiday or an absence of a whole day, gray in the calendar of the form. The administrators page lists the absences
  from today on.
- **Instances:** the `test` profile is the default; production must be chosen explicitly with
  `SPRING_PROFILES_ACTIVE=production`. Each profile sets the instance id in `application-<profile>.yaml`; the account of
  the instance (`DEFAULT_ADMIN_EMAIL`: its primary administrator, whose contacts receive the customers and calendar the
  appointments) is set outside the code, like its secrets, so that the public repository does not tell which account
  controls the app. The database remembers the instance that first used it, and the back end refuses to start on the
  database of the other instance.
- **Sample data:** a local test instance can be filled with 100 fictitious customers and their appointments, by the back
  end at start, once `SAMPLE_DATA_DEPARTURE_ADDRESS` is set in `config/application-local.yaml`; it is never set in a
  deployment, and the back end refuses to start with it on the production instance. The addresses are real ones, found
  around the departure with the reverse search of the IGN Géoplateforme geocoding service, so that the maps and roads
  work, rather than written in the code: the public repository never tells where the departure is. The customers have
  fixed identifiers and are marked in `sample_customer`: they are added once, again only if some are missing, never sent
  to Google Contacts (their appointments do go to Google Calendar), and located at once. The names are made up, the
  phones in the 06 39 98 range kept for fiction, the e-mails at example.com.
- **Values refused by the API:** Spring logs the value that breaks a rule of the contract. A field that must not be
  logged, such as a password, has no such rule in `api/openapi.yaml`: its controller checks it.
- **User-facing strings:** react-i18next keeps one JSON file per language, with typed keys so a missing key fails the
  TypeScript build.
- **Secret detection:** [`scripts/check-secrets.sh`](../scripts/check-secrets.sh) runs Gitleaks from its Docker
  image, so nothing else needs to be installed. A false positive is ignored with a `gitleaks:allow` comment on its
  line, with another comment explaining why.
- **Dependency updates:** the Renovate GitHub App, configured in [`renovate.json5`](../renovate.json5), lists the
  available updates in its "Dependency Dashboard" issue, the minor and patch updates grouped per ecosystem. It opens a
  pull request only for an update ticked there, with a `build(deps): update ...` commit, reviewed like any other.
  Ticking an update stands for the upgrade issue that CLAUDE.md asks for. Renovate replaces Dependabot, whose pull
  requests could not be held back and whose `Bump ...` commits failed the commit message check.
  A dependency of a dependency with a known vulnerability, that no newer version of its parent fixes yet, is forced
  to a fixed version with an npm `overrides` entry, scoped to that parent; package.json takes no comments, so each one
  is listed here, to remove once the parent asks for a fixed version itself. They are updated by hand: Renovate skips
  them, as it would add the package to the lockfile as a direct dependency (#127). The current entries:
  - `typed-css-modules` → `glob` 15 (#64): typed-css-modules 0.9.1 still asks for glob 10, which brings a
    vulnerable minimatch.
- **Back end start:** the `training` stage of [`backend/Dockerfile`](../backend/Dockerfile) runs
  [`backend/train-aot-cache.sh`](../backend/train-aot-cache.sh): the application starts on an empty, temporary
  PostgreSQL with made-up values, answers a few requests and stops, and the JVM writes its cache (`app.aot`, about
  110 MB, 27 MB once compressed). No secret of an instance is needed, nor ends up in the image. The cache only works
  with the same JVM, the same jars at the same path and the same garbage collector, so the final image takes the jars
  and the cache together from that stage, and the build fails if the final image cannot use it. At run time, the JVM
  ignores a cache it cannot use: the back end then starts more slowly, with a warning in its logs. To see that it is
  used, set `JAVA_TOOL_OPTIONS=-Xlog:aot` on the service.
- **Android app:** in its own repository, ramonage-android, with its own conventions. It shares only the API contract
  with this repository: it generates its client from `api/openapi.yaml`, at the commit it pins
  (`ramonage.api.commit`), so a change to the contract reaches it once it moves that commit. No Kotlin Multiplatform
  module is shared.

## Repository layout

```
api/openapi.yaml     the API contract, source of truth for the back end and the front end
backend/             Spring Boot application (Gradle module :backend), package com.gbetton.ramonage
  src/main/kotlin/   code organized by feature: feature/<name>/
  src/main/resources/db/migration/   Flyway migrations, V<n>__<description>.sql
backup/              container image of the nightly database backup, and its test
frontend/            React application (npm), code organized by feature: src/feature/<name>/
  src/ui/            components shared by several features, such as the confirmation dialog
  src/common/        logic shared by several features, such as the e-mail and French phone rules
compose.yaml         local PostgreSQL, started by `./gradlew :backend:bootRun`
config/detekt/       detekt rules on top of the defaults
```

## Local checks

Run before each commit `scripts/check.sh --format`: it runs the formatters, then the checks of the parts changed
since the last commit (untracked files included), and skips the others. To check every commit of a branch, for
example after a rebase, run `git rebase --exec 'scripts/check.sh HEAD~1' origin/main`. Before pushing, also run
`scripts/check-commit-messages.sh origin/main HEAD`.

The script picks among these checks:

| Check | Command | Runs when these change |
| --- | --- | --- |
| Secrets (needs Docker) | `scripts/check-secrets.sh` | any file |
| Duplicated code (jscpd) | `scripts/check-duplicates.sh` | any file |
| Script tests (need jq) | `scripts/*-test.sh` | `scripts/` |
| Hosting headers (needs Node.js and jq) | `scripts/check-hosting.sh` | `firebase.json`, `scripts/check-hosting.sh`, `.github/workflows/deploy.yml` |
| Database backup (needs Docker) | `backup/backup-test.sh` | `backup/` |
| Formatting of the other files | `./gradlew spotlessApply`, then `./gradlew spotlessCheck` | any other file |
| Back end: format, then check | `./gradlew spotlessApply`, then `./gradlew spotlessCheck detekt :backend:build` | `backend/`, `api/`, Gradle files, `config/`, `.editorconfig` |
| Front end: format, then check | `npm run format`, then `npm run check` (in `frontend/`) | `frontend/`, `api/`, `.editorconfig` |

`npm run check` generates the code once, then runs Prettier, the type check, ESLint, the tests and the build. Gradle
reuses the results of a commit already checked (build cache), so checking commits again after a rebase is fast.

The duplicate check runs [jscpd](https://github.com/kucherenko/jscpd) over the whole repository, with the options of
the review in CI (5 lines and 50 tokens at least), and lists the duplicated blocks that touch a line changed since the
last commit: the duplicates already there and left untouched are not listed. It is a report only and never fails: jscpd
compares text, so it also lists lines that are alike by nature, such as imports and the set-up of tests. Share the code
of the blocks really copied. It needs Node.js, like the front end.

The hosting check serves `firebase.json` with the Firebase Hosting emulator, at the Firebase CLI version of the
deploy workflow, and checks the headers sent for the entry page, app routes and built files.

The backup check builds the image of `backup/`, backs up a temporary PostgreSQL to a local folder instead of Google
Drive, and restores the backup.

The back end tests that need PostgreSQL use Testcontainers: they are skipped without Docker, and always run in CI.

Every check run locally also runs in CI ([`.github/workflows/ci.yml`](../.github/workflows/ci.yml)) and is
required by the "Protect main" ruleset.

## Code style

- Formatting is defined by [`.editorconfig`](../.editorconfig) and enforced by the formatter of each part.
  Run the formatter before committing instead of formatting by hand.
- Maximum line length: 120 characters.
- Use trailing commas in multi-line parameter and argument lists, where the language allows them.
- Prefer immutable data.
- No hard-coded user-facing strings: keep them in one place per front end, so they can be reviewed and translated.
- Keep functions small; static analysis flags overly long or complex code.
- Comment *why*, not *what*. Public APIs that are not self-explanatory get a documentation comment.
- Suppressing a lint or static analysis rule requires a comment that explains why.

## Project organization

Code is organized **by feature** within each part, with shared code in dedicated folders:

- UI code does not call the network or storage directly; it goes through a dedicated layer (state, services).
- Business logic lives outside UI components and HTTP handlers, so it can be unit tested on its own.
- Tests mirror the structure of the code they test.

## Tests

- Test logic with unit tests first; use integration or end-to-end tests for the API and the UI.
- Add or update tests with every change.
- Every bug fix comes with a test that fails without the fix, when practical.

## User guide

Screenshots of the [user guide](../README.md#user-guide) live in `docs/images/` and are taken with headless Chrome at
1280×800, so they stay comparable, with the app running locally on made-up data. Headless Chrome cannot sign in
with Google: for the pages behind the sign-in, replace the back end on port 8080 with a stub that answers the API
with made-up data (`GET /api/me`, `GET /api/instance`...).

```sh
"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless --hide-scrollbars \
  --window-size=1280,800 --virtual-time-budget=5000 --screenshot=docs/images/<name>.png http://localhost:5173/<page>
```

## Security

- Never commit credentials, tokens, `.env` files or private keys. Provide a `.env.example` without real values.
- Validate every input received by the API; never trust the front end.
- Personal data of customers is never used in tests, fixtures, screenshots or the user guide: use made-up data.
- A change that adds a personal data, a recipient (an outside service that receives some) or a place where data is kept
  updates [PERSONAL_DATA.md](PERSONAL_DATA.md) in the same pull request: purpose, legal basis, retention, recipients.
- A change that adds a secret or a way to sign in updates [DATA_BREACH.md](DATA_BREACH.md), what to do after a data
  breach, in the same pull request.
- No real e-mail address of an account in the code, the tests or the documentation: the account of an instance is a
  setting, and the tests use `example.com` addresses.
