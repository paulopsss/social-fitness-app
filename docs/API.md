# Fitly API reference (v1.0.0)

Base URL: `http://localhost:8080`. The examples below are real responses from
the v1.0.0 build.

## Conventions

- **Authentication.** Log in with the form post `POST /login`. The server sets
  a session cookie (`JSESSIONID`, HttpOnly, SameSite=Lax) that the browser
  sends with every request. All `/api` endpoints need that session.
- **Format.** Request and response bodies are JSON
  (`Content-Type: application/json`). Dates are `YYYY-MM-DD`; timestamps are
  ISO 8601 local date-times from the server.
- **Ownership.** Every endpoint works only on the logged-in user's data. An
  id that belongs to someone else returns 404, the same as an id that does not exist.
- **Errors** always look like `{"error": "message"}`:

| Status | When | Example message |
|---|---|---|
| 400 | invalid input or body | `durationMinutes must be greater than 0` |
| 401 | no session | `Log in first` |
| 404 | not found, or not yours | `Workout not found` |
| 409 | a concurrent change clashed | `That change clashed with another one, please try again` |

## Pages and forms

| Method and path | Form fields | Result |
|---|---|---|
| POST /register | `email`, `password`, `displayName` (optional, max 50) | 302 to `/Main_page.html` and logged in; on error 302 to `/Register_page.html?error=1` (email taken), `error=email`, `error=password` or `error=name` |
| POST /login | `email`, `password` | 302 to `/Main_page.html`; wrong password 302 to `/Login_page.html?error=1`; locked 302 to `?error=locked&minutes=N` |
| POST /logout | none | ends the session, 302 to `/` |
| GET /Main_page.html | | the dashboard; 302 to the login page without a session |
| GET /Login_page.html, /Register_page.html | | 302 to the dashboard when already logged in |

## Workouts

### GET /api/workout-types
List of type names, alphabetical. `["Basketball", "Bodyweight", "Boxing", ...]` (22 types).

### GET /api/workouts
Your workouts, newest first.
```json
[{"id": 5, "type": "Walking", "durationMinutes": 15, "calories": 60, "date": "2026-12-06", "notes": "cool down"}]
```

### POST /api/workouts  (201)
```json
{"type": "Rowing", "durationMinutes": 25, "calories": 210, "date": "2026-12-05", "notes": "API doc example"}
```
Response: the saved workout with its `id`. Rules checked by the server:
`type` must be one of the workout types; `durationMinutes` greater than 0;
`calories` 0 or more (optional, default 0); `date` required; `notes` up to 500
characters. The web form also caps minutes at 1440 and calories at 20000 (the
server does not yet, see the release notes). Logging a workout also creates a
feed post and updates goals and notifications.

Errors: `{"error": "Unknown workout type: Underwater basket weaving"}` (400).

### PUT /api/workouts/{id}
Same body as POST. Updates the workout and its feed post. Returns the workout.

### DELETE /api/workouts/{id}  (204)
Deletes the workout and its feed post. `{"error": "Workout not found"}` (404).

## Friends

| Method and path | Body | Response |
|---|---|---|
| GET /api/friends | | `[{"userId": 2, "email": "bob@...", "displayName": "Bobby Lifter"}]` |
| DELETE /api/friends/{userId} | | 204 |
| GET /api/users/search?q=bo | | `[{"userId": 2, "email": "...", "displayName": "...", "relation": "FRIEND", "requestId": 1}]`; `relation` is `NONE`, `SENT`, `RECEIVED` or `FRIEND` |
| GET /api/friends/requests | | requests waiting for you: `[{"id", "fromEmail", "fromName"}]` |
| GET /api/friends/requests/sent | | requests you sent: `[{"id", "toEmail", "toName"}]` |
| POST /api/friends/requests | `{"email": "carol@..."}` | 201 `{"status": "SENT"}`, or `{"status": "ACCEPTED"}` if they had already asked you |
| POST /api/friends/requests/{id}/accept | | 200, no body; you are now friends |
| POST /api/friends/requests/{id}/decline | | 200, no body |
| DELETE /api/friends/requests/{id} | | 204, cancels a request you sent |
| GET /api/friends/leaderboard | | you and your friends by minutes this week: `[{"name": "Alice Runner", "email": "...", "me": true, "minutes": 160, "workouts": 4}]` |

## Feed, posts, kudos, comments

### GET /api/feed?scope=all|friends|me
Latest 50 posts. Other values give `{"error": "scope must be all, friends or me"}` (400).
```json
[{"id": 7, "authorEmail": "bob@...", "authorName": "Bobby Lifter",
  "content": "Logged Weightlifting for 50 min (300 kcal)",
  "createdAt": "2026-12-06T07:22:56.802461", "likeCount": 0, "likedByMe": false, "mine": false,
  "workout": {"type": "Weightlifting", "durationMinutes": 50, "calories": 300, "date": "2026-12-06", "notes": "Leg day"},
  "kudosBy": [], "comments": []}]
```
`workout` is `null` for a plain status update.

| Method and path | Body | Response |
|---|---|---|
| POST /api/posts | `{"content": "..."}` (max 1000) | 201, the new post |
| DELETE /api/posts/{id} | | 204, your own posts only |
| POST /api/posts/{id}/kudos | | `{"changed": true}` (false if you already gave kudos); `/like` also works |
| DELETE /api/posts/{id}/kudos | | `{"changed": true}` |
| POST /api/posts/{id}/comments | `{"content": "Nice!"}` (max 500) | 201 `{"id": 2, "authorEmail": "...", "authorName": "...", "content": "Nice!", "createdAt": "...", "mine": true, "canDelete": true}` |
| DELETE /api/comments/{id} | | 204; your comment, or any comment on your post |

## Goals

### GET /api/goals
Every goal type you track, with this week's progress (weeks run Monday to Sunday).
```json
[{"type": "WEEKLY_MINUTES", "label": "Active minutes", "unit": "min", "target": 150, "done": 160,
  "percent": 100, "completed": true, "weekStart": "2026-11-30", "weekEnd": "2026-12-06", "streakWeeks": 1}]
```

| Method and path | Body | Response |
|---|---|---|
| PUT /api/goals/minutes, /workouts, /calories | `{"target": 3000}` | the goal as above |
| DELETE /api/goals/{type} | | 204, stop tracking |
| GET /api/goals/history?weeks=8 | | per type: `{"type", "label", "unit", "weeks": [{"weekStart", "target", "done", "hit"}]}`; `target` is null for weeks without a goal |
| GET /api/goal, PUT /api/goal | `{"targetMinutes": 150}` | older minutes-only endpoint, kept for compatibility |

## Analytics

### GET /api/analytics?days=30
`days` must be between 7 and 365.
```json
{"from": "2026-11-30", "to": "2026-12-06", "days": 7,
 "totalWorkouts": 4, "totalMinutes": 160, "totalCalories": 1150, "activeDays": 1, "avgMinutesPerWorkout": 40,
 "minutesByType": {"Cycling": 60, "Yoga": 45, "Running": 40, "Walking": 15},
 "types": [{"type": "Cycling", "category": "CARDIO", "minutes": 60, "workouts": 1}],
 "minutesByCategory": {"CARDIO": 115, "FLEXIBILITY": 45},
 "minutesByWeekday": [0, 0, 0, 0, 0, 0, 160],
 "daily": [{"date": "2026-11-30", "minutes": 0, "calories": 0, "workouts": 0}],
 "previous": {"workouts": 0, "minutes": 0, "calories": 0, "activeDays": 0},
 "longest": {"type": "Cycling", "minutes": 60, "date": "2026-12-06"},
 "streaks": {"current": 1, "longest": 1},
 "allTime": {"workouts": 4, "minutes": 160, "calories": 1150, "activeDays": 1},
 "social": {"friends": 1, "posts": 5, "kudosReceived": 1, "kudosGiven": 0}}
```
`minutesByWeekday` starts on Monday. `previous` is the period of the same
length just before `from`.

## Profile, account, notifications

| Method and path | Body | Response |
|---|---|---|
| GET /api/profile | | `{"email": "...", "displayName": "Alice Runner", "bio": null}` |
| PUT /api/profile | `{"displayName": "...", "bio": "..."}` (50 and 500 max) | the profile |
| PUT /api/account/password | `{"currentPassword": "...", "newPassword": "..."}` | 204; wrong current password gives `{"error": "Your current password is not correct"}` (400) |
| GET /api/notifications | | `[{"id": 11, "message": "Goal reached! 160 / 150 min (active minutes) this week", "link": "goals", "createdAt": "...", "read": true}]` |
| GET /api/notifications/unread-count | | `{"count": 0}` |
| POST /api/notifications/read | | 204, marks all as read |

`link` names the dashboard tab the notification opens (`friends`, `feed`,
`goals`, `workouts`).

## Operations (internal port 8081, prod profile)

| Path | Purpose |
|---|---|
| GET /actuator/health | `{"status": "UP"}`, used by the Docker health check |
| GET /actuator/info, /actuator/metrics | build info and metrics |
