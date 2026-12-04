# Ramonage web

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

### Instances

The app runs as two separate instances, test and production, each deployed on its own with its own database.
The back end serves the test instance by default; set `SPRING_PROFILES_ACTIVE=production` for the production
instance. It refuses to start if its database already belongs to the other instance.

### Google sign-in

Administrators sign in with their Google account only. Each instance needs its own OAuth client, created in the
[Google Cloud console](https://console.cloud.google.com/apis/credentials) ("Create credentials", "OAuth client
ID", "Web application"), with the authorized redirect URI `<address of the app>/login/oauth2/code/google`:
`http://localhost:5173/login/oauth2/code/google` locally.

The back end does not start without the client ID and secret. Locally, copy
[`config/application-local.example.yaml`](config/application-local.example.yaml) to
`config/application-local.yaml` (ignored by Git) and fill it in; elsewhere, set `GOOGLE_CLIENT_ID` and
`GOOGLE_CLIENT_SECRET`. The first to sign in is the primary administrator of the instance
(`ramonage.instance.default-admin-email` in `application-<instance>.yaml`), who can then add the others in the app.

## User guide

The main features are described here, with screenshots and made-up data, as they are added.

### Signing in

Open the app and choose **Gmail**, then the Google account of an administrator. No other way to sign in is offered.
An account that is not an administrator of the instance is refused.

| Sign-in screen | Account that is not an administrator |
| --- | --- |
| ![Sign-in screen with the Gmail button](docs/images/sign-in.png) | ![Sign-in screen with the "Accès refusé" alert](docs/images/sign-in-access-denied.png) |

Once signed in, the sidebar shows the instance, the pages and your account. **Se déconnecter** ends the session.

![The app after signing in: the sidebar and the welcome page](docs/images/app-shell.png)

### Administrators

**Administrateurs**, in the sidebar, lists the Google accounts allowed to sign in. To add one, enter its Gmail
address and, if you like, the name to show, then choose **Ajouter**: the account can sign in at once. The pencil
next to a name changes it in place: **Entrée** saves it, **Échap** cancels. **Retirer**,
after a confirmation, removes an account; if it is signed in, its session ends at its next action. The primary
administrator of the instance ("Principal") and your own account ("Vous") cannot be removed.

![The administrators page: the table of accounts and the form to add one](docs/images/admins.png)

### Instance

A badge shows the instance in use, on the sign-in screen and in the sidebar: "Instance test" or "Instance
production". Data entered in the test instance never appears in production.

![Sign-in screen of the production instance](docs/images/sign-in-production.png)
