# Fitly architecture (v1.0.0)

Fitly is a single Spring Boot 3.3 application (Java 17+) that serves both the
web pages and a JSON API, and stores its data in an H2 file database whose
schema is owned by Flyway migrations.

## 1. System context

```
  Browser                         Fitly (one JVM process)                      Disk
 ---------                       -------------------------                    ------
 HTML + CSS + app.js  --HTTP-->  port 8080: pages, /login, /register, /api/*   H2 file
                                 port 8081: /actuator/health, /metrics          (/data/fitly
                                            (internal, not published)           in Docker)
```

- One deployable: `fitly-backend-1.0.0.jar`, or the Docker image built by the
  `Dockerfile` (multi-stage: Maven build stage, JRE-only runtime as a non-root user).
- `docker-compose.yml` runs one service with a named volume for the database,
  a 512 MB memory limit, log rotation and `restart: unless-stopped`.

## 2. Layers

```
web          controllers, servlet filters, error handler        com.fitly.app.web
  |
service      business rules, transactions, observers            com.fitly.app.service
  |
repository   Spring Data JPA repositories + entities            com.fitly.app.persistence
             UserRepository abstraction                          com.fitly.app.repository
security     password hashing strategy, login throttling        com.fitly.app.security
  |
database     H2, schema from Flyway (db/migration)
```

Dependencies point one way only (web, then service, then repository and
security). Controllers never touch repositories directly.

| Package | Main classes | Responsibility |
|---|---|---|
| web | `AuthController` | form login, registration, logout |
| web | `WorkoutController`, `SocialController`, `GoalController`, `InsightsController`, `AccountController` | the `/api` endpoints (see `docs/API.md`) |
| web | `SessionAuthFilter`, `GuestOnlyFilter`, `SecurityHeadersFilter` | page protection, redirect logged-in users away from login and register, security and cache headers |
| web | `LoginSession`, `CurrentUser` | the only code that knows how "logged in" is stored in the HTTP session |
| web | `ApiExceptionHandler` | turns exceptions into `{"error": "..."}` with 400, 401, 404 or 409 |
| service | `WorkoutTrackingService` | log, list, edit, delete workouts; writes the matching feed post |
| service | `WorkoutService` + `WorkoutObserver` implementations | Observer pattern: goal progress, goal achievement and notification observers react to each logged workout |
| service | `FriendService` | search, requests, accept, decline, cancel, remove, leaderboard |
| service | `FeedService`, `PostLikeService` | feed (latest 50 posts), status posts, comments, kudos and the cached like counter |
| service | `GoalTrackingService`, `WeeklyGoalService` | weekly goals for minutes, workouts and calories; history and streaks |
| service | `AnalyticsDashboardService` | totals vs previous period, daily series, by type, category and weekday, records, social stats |
| service | `ProfileService`, `NotificationService`, `AuthService` | profile, stored notifications, registration and login rules |
| security | `PasswordHasher` (interface), `Pbkdf2PasswordHasher` | Strategy pattern: PBKDF2-HMAC-SHA256 with a random salt |
| security | `LoginAttemptService` | 5 wrong passwords lock an account for 15 minutes |

## 3. Request flow examples

**Log a workout** (`POST /api/workouts`)

1. `CurrentUser` reads the email from the session (401 if there is none).
2. `WorkoutController` passes the JSON body to `WorkoutTrackingService.log`.
3. The service validates type, minutes, calories and date, saves the
   `workouts` row and a `posts` row describing it (so friends see it in the feed).
4. `WorkoutService` notifies its observers: goal progress is updated, a
   "Goal reached!" notification is stored if a weekly target is crossed, and a
   "Workout logged" notification is stored.
5. The controller returns the saved workout with status 201.

**Give kudos** (`POST /api/posts/{id}/kudos`)

`PostLikeService` inserts the `post_likes` row and adds 1 to
`posts.like_count` in one transaction, so the counter and the rows can never
disagree. The post author gets a notification.

## 4. Data model

Eleven tables, created by Flyway (`src/main/resources/db/migration`):

| Migration | What it does |
|---|---|
| V1 | users, workout_types, workouts, exercises, workout_exercises, goals, friendships, posts, comments, post_likes (3NF, foreign keys, CHECK constraints, indexes) |
| V2 | adds the denormalized `posts.like_count` with a backfill from `post_likes` |
| V3 | the 22 workout types as reference data (so production works without the dev seed) |
| V4 | `notifications` table, so notifications survive restarts |

The ER diagram is in `docs/database/er-diagram.png` (source:
`er-diagram.mmd`). Development seed data (`db/seed/R__seed_data.sql`) is only
loaded by the default profile, never in `prod`.

## 5. Front end

Plain HTML, CSS and one script (`app.js`), no framework or build step.

- `index.html` landing page, `Login_page.html`, `Register_page.html` (with
  `auth.js` for messages and password checks), `Main_page.html` dashboard.
- The dashboard has seven tabs (Home, Workouts, Feed, Friends, Goals,
  Analytics, Profile). Each tab loads its data from the JSON API when opened.
- All user text is inserted with `textContent`, never `innerHTML`, and the
  Content Security Policy only allows scripts from the site itself.
- Charts are drawn as inline SVG by `app.js`.

## 6. Security design

| Concern | How it is handled |
|---|---|
| Passwords | PBKDF2-HMAC-SHA256, random salt per user; 8 to 128 characters with a letter and a number |
| Guessing | 5 failures lock the account for 15 minutes (`LoginAttemptService`) |
| Sessions | server side session; id replaced at login; cookie HttpOnly, SameSite=Lax, never in URLs; 30 minute timeout |
| CSRF | SameSite=Lax cookie plus JSON-only API |
| XSS | `textContent` rendering and a strict Content Security Policy |
| Other users' data | every query is scoped to the logged-in user; another user's id returns 404 |
| Caching | `/api` responses are `no-store`; pages are `no-cache` so login redirects always run (fixed in 1.0.0) |
| Production profile | H2 console off, no seed data, actuator on an unpublished internal port |

## 7. Design patterns

| Pattern | Where |
|---|---|
| Repository | `UserRepository` with JPA and in-memory implementations; Spring Data repositories |
| Strategy | `PasswordHasher` / `Pbkdf2PasswordHasher` |
| Observer | `WorkoutService` with `GoalProgressObserver`, `GoalAchievementObserver`, `NotificationObserver` |
| Chain of Responsibility | servlet filter chain (`SecurityHeadersFilter`, `GuestOnlyFilter`, `SessionAuthFilter`) |

More detail: `docs/Fitly_Design_Patterns_SOLID.pdf`.

## 8. Build, test and delivery

- `mvn verify`: 127 unit and integration tests and the JaCoCo coverage report.
- `mvn checkstyle:check`: style gate (errors fail the build).
- GitHub Actions (`.github/workflows/ci.yml`, job `build-and-quality`) runs
  both on every pull request into `main` and on every push to `main`.
- End-to-end system tests: `scripts/e2e_system_test.py` (see
  `docs/SYSTEM_TEST_RESULTS.md`).
- Deployment, monitoring and maintenance: `docs/DEPLOYMENT.md`,
  `docs/MONITORING.md`, `docs/MAINTENANCE.md`, `docs/CONTAINERIZATION.md`.
