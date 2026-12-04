# Ramonage web

Web app (back end, front end and API) for chimney sweeping.

Contributions follow [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/CONVENTIONS.md](docs/CONVENTIONS.md).

## Development

Requirements: a JDK 17 or later to run Gradle (it downloads JDK 25 for the build), Node.js 26 (see
`frontend/.nvmrc`) and Docker, for the local PostgreSQL and the integration tests.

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

## User guide

The main features are described here, with screenshots and made-up data, as they are added.

### Instance

A badge at the top of the app shows the instance in use: "Instance test" or "Instance production". Data entered in
the test instance never appears in production.

| Test instance | Production instance |
| --- | --- |
| ![Home page with the "Instance test" badge](docs/images/instance-test.png) | ![Home page with the "Instance production" badge](docs/images/instance-production.png) |
