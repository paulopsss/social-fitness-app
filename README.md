# Fitly

Fitly is a social fitness app. Users register, log workouts, set a weekly
goal, see 30 day analytics, add friends, and share an activity feed that
friends can like. It was built by a three person team (Paxton, Paulo,
Raymond) as an MVP: Spring Boot on the back end and plain HTML, CSS and
JavaScript on the front end.

## Architecture overview

```
Browser (HTML + CSS + app.js)
   |  HTTP, JSON under /api, forms for login and register
   v
web          controllers, SessionAuthFilter, error handler
   v
service      business rules (workouts, friends, feed, goals, analytics, profile)
   v
repository   Spring Data JPA repositories      security  PBKDF2 password hashing
   v
H2 database (file), schema owned by Flyway migrations
```

- Dependencies point one way: web, then service, then repository and security.
- Patterns used: Repository, Strategy (password hashing), Observer (workout
  notifications and goal progress).
- Login uses a server side session (cookie). Pages and the `/api` endpoints
  return 401 or redirect to the login page when there is no session.
- Schema changes live in `src/main/resources/db/migration` (Flyway). Fake data
  for development lives in `db/seed` and is not loaded in production.
- More detail: `docs/` (design patterns report) and `docs/DEPLOYMENT.md`,
  `docs/MONITORING.md`, `docs/MAINTENANCE.md`.

## Prerequisites

| To do this | You need |
|---|---|
| Run with Docker (recommended) | Docker Engine 24+ with the Compose plugin |
| Build and run without Docker | JDK 17 or newer (21 recommended), Maven 3.9+ |
| Develop | IntelliJ IDEA (or any IDE with Maven support) |

## Installation and setup

```
git clone https://github.com/paulopsss/social-fitness-app.git
cd social-fitness-app
```

## Running the application

**With Docker (production-like):**

```
docker compose up --build -d
```

Open http://localhost:8080. The database is stored in the `fitly-data`
Docker volume and survives restarts. Stop with `docker compose down` (add
`-v` only if you want to delete the data). Logs: `docker compose logs -f fitly`.

The container runs the `prod` profile: no fake data, H2 console off, health
and metrics on an internal port (8081, not published).

**Without Docker (development):**

```
mvn spring-boot:run
```

Or open the project in IntelliJ and run `FitlyApplication`. The dev profile
loads fake users, for example `paulo@fitly.test` with password `Fitly2026!`.
The H2 console is at http://localhost:8080/h2-console
(JDBC URL `jdbc:h2:file:./data/fitly;AUTO_SERVER=TRUE`, user `sa`, blank password).

## Configuration

| Variable | Default | Meaning |
|---|---|---|
| SPRING_PROFILES_ACTIVE | (none), `prod` in Docker | `prod` turns on production settings |
| FITLY_DB_URL | jdbc:h2:file:/data/fitly | JDBC URL |
| FITLY_DB_USER / FITLY_DB_PASSWORD | sa / blank | database login |
| FITLY_COOKIE_SECURE | false | set true when served over HTTPS |
| FITLY_FORWARD_HEADERS | none | set `framework` behind a reverse proxy |
| FITLY_LOG_LEVEL | INFO | log level for `com.fitly` |
| PORT / MANAGEMENT_PORT | 8080 / 8081 | app port and health or metrics port |

## Running the tests

```
mvn test          # unit and integration tests (104 tests)
mvn verify        # tests plus JaCoCo coverage report
mvn checkstyle:check
```

The coverage report is written to `target/site/jacoco/index.html`
(about 90% instruction coverage). GitHub Actions runs the same checks on
every pull request (`.github/workflows/ci.yml`).

## API documentation

All `/api` endpoints need a logged in session and return JSON. Errors look
like `{"error": "message"}` with status 400 (bad input), 401 (not logged in)
or 404 (not found, or not yours).

| Method and path | Purpose |
|---|---|
| POST /register, /login, /logout | form posts, start or end a session |
| GET /api/workout-types | list workout type names |
| GET /api/workouts | your workouts, newest first |
| POST /api/workouts | log a workout `{type, durationMinutes, calories, date, notes}` (201) |
| PUT /api/workouts/{id} | edit your workout |
| DELETE /api/workouts/{id} | delete your workout (204) |
| GET /api/friends | your friends |
| GET /api/friends/requests | requests waiting for you |
| POST /api/friends/requests | send a request `{email}` |
| POST /api/friends/requests/{id}/accept, /decline | answer a request |
| GET /api/feed | your posts and your friends' posts (latest 50) |
| POST /api/posts/{id}/like, DELETE /api/posts/{id}/like | like or unlike |
| GET /api/goal, PUT /api/goal | weekly minutes goal `{targetMinutes}` with progress |
| GET /api/analytics | last 30 days totals and minutes by type |
| GET /api/profile, PUT /api/profile | display name and bio |
| GET /api/notifications | recent notifications (kept in memory) |

Health (internal, port 8081): `GET /actuator/health`, `/actuator/metrics`.

## Project layout

```
src/main/java/com/fitly/app   web, service, repository, security, model, persistence
src/main/resources/static     HTML, CSS and app.js
src/main/resources/db         Flyway migrations (migration) and dev seed data (seed)
src/test/java                 unit and integration tests
Dockerfile, docker-compose.yml
docs/                         deployment guide, monitoring, maintenance, design reports
```

## Contributing

1. Create a branch from `main`: `feature/short-name`, `fix/short-name`, or `docs/short-name`.
2. Make small commits with a clear message in the imperative ("Add friend request limit").
3. Add or update tests. Run `mvn verify checkstyle:check` before pushing.
4. Open a pull request into `main` and describe what changed and how you tested it.
5. CI must pass and at least one teammate must review. The reviewer is not the author.
6. Merge with squash after approval, then delete the branch.
7. Database changes: add a new Flyway file (`V4__what_it_does.sql`). Never edit a migration that has been merged.
