# Fitly final presentation: rehearsal notes

**Status: plan prepared, rehearsal not yet held.** Fill in sections 5 and 6
after each run-through.

## 1. Goal and format

A 12 minute presentation with a live demo, then about 5 minutes of
questions. Every team member speaks. The suggested split is below; change it
to match who built what.

## 2. Running order and timing

| # | Section | Suggested speaker | Target time | Content |
|---|---|---|---|---|
| 1 | Problem and product | Paxton | 1:00 | Why Fitly: staying motivated is easier with friends. Who it is for. |
| 2 | Architecture | Paulo | 2:00 | Layer diagram (`docs/ARCHITECTURE.md`), Spring Boot + H2 + Flyway, the Observer pattern for workouts, security design. |
| 3 | Live demo | Raymond (drives), Paxton (narrates) | 5:00 | Script in section 3. |
| 4 | Quality and process | Paxton | 2:00 | 127 tests, 94% coverage, CI `build-and-quality`, 15/15 system tests, the cache bug found and fixed in final testing, trunk-based workflow with squash merges. |
| 5 | Release and next steps | Paulo | 1:30 | v1.0.0 tag, known issues, future enhancements (`docs/RELEASE_NOTES.md`). |
| 6 | Wrap-up | Raymond | 0:30 | Thanks, repository link, open for questions. |
| | **Total** | | **12:00** | |

## 3. Demo script (5 minutes)

Prepare before the session: start Fitly with `docker compose up --build -d`
(or `mvn spring-boot:run`), and in two browser windows (one normal, one
private) register **Alice** and **Bob**. Make them friends, and give Alice
two workouts logged earlier in the week, so the charts are not empty.

| Time | Window | Action | Say |
|---|---|---|---|
| 0:00 | Alice | Home tab | "This is Alice's week at a glance: tiles, goals, leaderboard, friends' posts." |
| 0:40 | Alice | Workouts: log Cycling, 60 min, 550 kcal, note "Hills" | "Logging takes seconds, and it is shared with friends automatically." |
| 1:20 | Alice | Edit the workout to 65 min | "Workouts can be edited or deleted, with a confirmation step." |
| 1:50 | Bob | Feed, Friends: give kudos, comment "Great climb!" | "Bob sees Alice's workout and cheers her on." |
| 2:40 | Alice | Click the bell | "Alice is notified straight away." |
| 3:10 | Alice | Goals: set 150 active minutes | "Weekly goals for minutes, workouts or calories, with streaks and history." |
| 3:50 | Alice | Analytics: 30 days, then 1 year | "Totals compared with the previous period, by type, weekday and category." |
| 4:30 | Bob | Home: leaderboard | "Friendly competition keeps people going." |

## 4. Backup plan

- If the live app fails, switch to the screenshots in the submission PDF
  (system test section) and keep narrating the same script.
- Keep the repository open in a tab: https://github.com/paulopsss/social-fitness-app
- Have the v1.0.0 tag and the green CI run ready to show.

## 5. Rehearsal log

| Run | Date | Present | Total time | What went well | What to fix |
|---|---|---|---|---|---|
| 1 | | | | | |
| 2 | | | | | |

## 6. Action items after rehearsal

| Action | Owner | Done |
|---|---|---|
| | | |
| | | |

## 7. Likely questions and short answers

| Question | Answer |
|---|---|
| Why H2 and not PostgreSQL? | Simple single-file database for an MVP (ADR 5). The SQL is standard, and moving to PostgreSQL is the first scaling step (`docs/MAINTENANCE.md`). |
| How do you stop one user editing another's data? | Every query is scoped to the logged-in user; another user's id returns 404. Tested in E2E-12. |
| Why store a like count when you could count rows? | The feed is read far more than it is written. The counter is updated in the same transaction as the like, so it cannot drift (migration V2). |
| What did testing find? | A caching bug where a logged-in user could see a cached login page. Fixed in 1.0.0 with a regression test. |
| What would you build next? | Server-side input limits, time-zone-aware timestamps, then exercise-level logging and password reset. |
| How do you know the CI works? | Every PR into `main` runs `build-and-quality`, for example PR #22. |
