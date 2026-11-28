# Containerization

## What was added

| File | Purpose |
|---|---|
| Dockerfile | builds the app image in two stages |
| docker-compose.yml | runs the app with a persistent volume, health check, log rotation |
| .dockerignore | keeps build output, local database files and docs out of the build |
| src/main/resources/application-prod.properties | production settings read from environment variables |
| db/migration/V3__reference_workout_types.sql | workout types as real migration data (see below) |
| spring-boot-starter-actuator (pom.xml) | health and metrics endpoints |

## How the image is built

1. **Build stage** (`maven:3.9-eclipse-temurin-21`): copies `pom.xml` first and
   runs `dependency:go-offline`, so dependency downloads are cached until the pom
   changes. Then it copies `src` and runs `mvn package -DskipTests` to make the jar.
   Tests run in CI, not in the image build.
2. **Runtime stage** (`eclipse-temurin:21-jre`): only the JRE and the jar, so the
   image is small. The app runs as a non-root user (`fitly`, uid 10001). It starts
   with the `prod` profile and `-XX:MaxRAMPercentage=75` so the JVM respects the
   container memory limit.
3. **Health check**: Docker calls `/actuator/health` on port 8081 every 30 seconds.
   Compose restarts the container if the process exits (`restart: unless-stopped`).

## Why one service and one volume

The project chose H2 (ADR 5), a file database inside the app process, so there
is no separate database container. The file lives in the named volume
`fitly-data` mounted at `/data`, so `docker compose down` and rebuilds keep the
data. Moving to PostgreSQL would add a second service to the compose file (see
`docs/MAINTENANCE.md`).

## Changes the app needed

- **Production profile.** Development turns on the H2 console and loads fake
  users. `application-prod.properties` switches both off, reads the database
  settings from environment variables, hardens the session cookie, and moves
  health and metrics to an internal port that compose does not publish.
- **Workout types migration (V3).** The type list used to come only from the dev
  seed file. Without the seed in production the type dropdown would be empty, so
  the 22 types now come from a normal Flyway migration. The dev seed still
  replaces them with its own rows.
- **Event logging.** `AuthController` writes `event=login_success`,
  `event=login_failed ip=...` and similar lines (no passwords or emails).

## Commands

```
docker compose up --build -d     build and start
docker compose ps                shows health status
docker compose logs -f fitly     follow logs
docker compose down              stop (data kept)
docker compose down -v           stop and DELETE data
```

## How it was verified

The jar built by the Dockerfile's command was run with the same settings the
container uses (prod profile, empty data folder). Checked: health returns UP on
the management port, the H2 console and public `/actuator/metrics` return 404,
workout types exist without the seed, a registered account and its workout
survive a restart, and the full test suite (104 tests) passes. The image itself
could not be built where this was prepared because that machine has no running
Docker daemon, so run `docker compose up --build` once and confirm the
container reaches `healthy`.
