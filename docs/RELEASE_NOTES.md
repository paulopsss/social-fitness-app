# Fitly v1.0.0 release notes

**Release date:** 6 December 2026
**Tag:** `v1.0.0` (semantic versioning: first stable release)
**Repository:** https://github.com/paulopsss/social-fitness-app
**Team:** Paxton, Paulo and Raymond

Fitly is a social fitness web app: log workouts, set weekly goals, follow
your progress on an analytics dashboard, and stay motivated with friends
through a shared activity feed.

## Features

**Accounts and security**
- Registration with display name, email and a strong password (8+ characters,
  a letter and a number), login, logout, profile (name and bio), password change.
- PBKDF2-HMAC-SHA256 password hashing with a random salt per user.
- Account lockout for 15 minutes after 5 wrong passwords.
- Hardened sessions (HttpOnly, SameSite=Lax, new id at login, 30 minute timeout),
  a strict Content Security Policy, and per-user data isolation.

**Workout tracking**
- Log, edit and delete workouts across 22 workout types, with minutes,
  calories, date and notes. Filter by type.
- Every logged workout is automatically shared to the feed.

**Social**
- Find people by name or email; send, accept, decline and cancel friend
  requests; remove friends.
- Activity feed (Everyone, Friends, Me) with status updates, kudos and comments.
- Weekly friends leaderboard on the home page.
- Stored notifications with an unread badge: friend requests, accepted
  requests, kudos, comments, logged workouts and goals reached.

**Goals and analytics**
- Weekly goals for active minutes, number of workouts and calories, with
  progress bars, streaks and an 8-week history chart.
- Analytics for 7, 30, 90 or 365 days: totals vs the previous period, daily
  or weekly charts, minutes by type, weekday and category, records and social stats.

**Engineering**
- Spring Boot 3.3, Java 17+, H2 file database, Flyway migrations V1 to V4.
- 127 automated tests (94% line coverage), Checkstyle, PMD and SpotBugs
  configuration, GitHub Actions CI (`build-and-quality`).
- Docker multi-stage image and docker-compose with a persistent volume,
  health check and log rotation; production profile.
- 15 end-to-end system test scenarios, all passing (`docs/SYSTEM_TEST_RESULTS.md`).

## Changes in this release (since the last merged work)

- Fixed: login and register pages could be served from the browser cache to
  a user who was already logged in, skipping the redirect to the dashboard.
  Pages are now sent with `Cache-Control: no-cache` (new integration test).
- CI job renamed to `build-and-quality`, runs on pull requests into `main`,
  supports manual runs, and uses Java 17 to match the project (PR #22).
- Pull request template added (PR #22).
- Version set to 1.0.0 in `pom.xml`, the `Dockerfile` and the deployment guide.
- New documentation: architecture, API reference, user guide, system test
  results, these release notes and the presentation rehearsal plan.
- Deployment guide corrected: notifications are stored in the database (since
  migration V4), not in memory.
- Added the end-to-end test script `scripts/e2e_system_test.py`.

## Known issues

| # | Issue | Impact | Workaround |
|---|---|---|---|
| 1 | Workout limits (1440 min, 20000 kcal) are checked by the web form only, not by the API. | A direct API call can store unrealistic values that skew analytics and the leaderboard. | Use the web app; fix planned for 1.0.1. |
| 2 | A POST to `/api` with no session and no body answers 400 instead of 401. | Cosmetic; no data is exposed. | None needed. |
| 3 | Timestamps are stored in the server's local time without a time zone. If the server and the user are in different time zones, "x min ago" labels are off. | Display only. | Run the server in the users' time zone (`TZ` environment variable). |
| 4 | Login lockout counters are kept in memory. | They reset on restart and are not shared between instances. | Run a single instance (the supported setup). |
| 5 | No self-service password reset or email verification. | Users who forget their password cannot get back in on their own. | An administrator updates the account in the database. |
| 6 | The feed shows the latest 50 posts with no paging. | Older posts are not reachable in the feed. | They remain in the database and in analytics. |
| 7 | H2 file database and a single instance only; no built-in HTTPS. | Fine for an MVP, not for large scale. | Put a reverse proxy with HTTPS in front (`docs/DEPLOYMENT.md`). |
| 8 | The `exercises` and `workout_exercises` tables exist but have no screen or API yet. | Sets and reps cannot be logged. | Use workout notes. |

## Future enhancements

1. Server-side limits on workout values and a 401-first check on all `/api` calls (1.0.1).
2. Time-zone-aware timestamps (store UTC, show in the user's zone).
3. Exercise-level logging (sets, reps, weight) using the existing tables.
4. Password reset by email and email verification.
5. Move to PostgreSQL with a shared session and lockout store, so Fitly can run
   more than one instance.
6. Feed paging and friend challenges (for example, "most minutes this week").
7. Installable mobile experience (PWA) with push notifications.
8. Data export (CSV) of workouts and goals.

## Upgrade and install

New install: see `README.md` (Docker: `docker compose up --build -d`).
Existing 0.x databases: no schema changes in this release, so Flyway has
nothing to apply.
