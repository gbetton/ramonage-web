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

## User guide

The main features are described here, with screenshots and made-up data, as they are added.
