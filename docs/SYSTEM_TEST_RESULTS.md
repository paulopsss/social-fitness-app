# Fitly v1.0.0 system test results

Final round of end-to-end system testing before the v1.0.0 release.

## Summary

**15 of 15 scenarios passed** on the release build (`fitly-backend-1.0.0.jar`). The full set was run twice from an empty database with the same result, and the browser console reported no JavaScript errors.

| Item | Detail |
|---|---|
| Date | 6 December 2026 |
| Build | `fitly-backend-1.0.0.jar` from `main` plus the 1.0.0 release changes |
| Profile | `prod` (no seed data, H2 console off, actuator on port 8081), empty H2 file database |
| Runtime | OpenJDK 21.0.13, Linux |
| Browser | Chromium 158 (headless), driven by Playwright for Python |
| Test users | alice.e2e, bob.e2e and carol.e2e @fitly.test, each in its own browser session |
| Script | `scripts/e2e_system_test.py` (repeatable: `python3 scripts/e2e_system_test.py target/e2e`) |
| Automated suite on the same build | 127 JUnit tests pass (unit + MockMvc integration), Checkstyle clean, JaCoCo 94% line coverage |

## Results by scenario

| ID | Workflow | Scenario | Result |
|---|---|---|---|
| E2E-01 | Access control | Landing page and protected routes | Pass |
| E2E-02 | Registration | Registration input validation | Pass |
| E2E-03 | Registration | Register three new accounts | Pass |
| E2E-04 | Authentication | Log out, failed login, log back in | Pass |
| E2E-05 | Workout tracking | Log workouts and see them on the dashboard | Pass |
| E2E-06 | Workout tracking | Edit and delete a workout | Pass |
| E2E-07 | Friends | Find a friend, send, accept and decline requests | Pass |
| E2E-08 | Social feed | Feed: workout posts, status update, kudos, comments, notifications | Pass |
| E2E-09 | Goals | Weekly goals: set, track progress, reach, history | Pass |
| E2E-10 | Analytics | Analytics dashboard totals and ranges | Pass |
| E2E-11 | Friends | Friends leaderboard on the home page | Pass |
| E2E-12 | Security | Privacy and security: other users' data, XSS, non-friend feed | Pass |
| E2E-13 | Account | Profile edit and password change | Pass |
| E2E-14 | Authentication | Account lockout after repeated wrong passwords | Pass |
| E2E-15 | Persistence | Data persists across an application restart | Pass |

## Workflow coverage

| Major workflow | Scenarios |
|---|---|
| Access control | E2E-01 |
| Registration | E2E-02, E2E-03 |
| Authentication | E2E-04, E2E-14 |
| Workout tracking | E2E-05, E2E-06 |
| Friends | E2E-07, E2E-11 |
| Social feed | E2E-08 |
| Goals | E2E-09 |
| Analytics | E2E-10 |
| Security | E2E-12 |
| Account | E2E-13 |
| Persistence | E2E-15 |

## Scenario details

Each step was checked automatically against what the page showed. Screenshots of the final state of each scenario were saved with the run.

### E2E-01: Landing page and protected routes  (Pass)

1. Opened / : landing page shows 'Welcome to Fitly' with Create account and Login links
2. Opened /Main_page.html without a session: redirected to the login page
3. GET /api/workouts without a session: HTTP 401

### E2E-02: Registration input validation  (Pass)

1. Weak password 'short': form blocked in the browser, no account created
2. Mismatched confirmation: form blocked ('Passwords do not match')
3. Still logged out after both attempts: POST /api/workouts returns 401

### E2E-03: Register three new accounts  (Pass)

1. Registered alice.e2e@fitly.test: landed on dashboard, greeting shows 'Alice Runner'
2. Registered bob.e2e@fitly.test: landed on dashboard, greeting shows 'Bob Lifter'
3. Registered carol.e2e@fitly.test: landed on dashboard, greeting shows 'Carol Yogi'
4. Opening the register page while logged in sends Alice back to her dashboard
5. New visitor registering alice.e2e@fitly.test again: 'That email already has an account' shown

### E2E-04: Log out, failed login, log back in  (Pass)

1. Clicked Log out: returned to the landing page
2. Dashboard no longer reachable after logout (redirect to login)
3. Wrong password: 'Wrong email or password.' shown
4. Correct password: dashboard opens for Alice

### E2E-05: Log workouts and see them on the dashboard  (Pass)

1. Logged Running 40 min/420 kcal, Cycling 60 min/550 kcal, Yoga 30 min/120 kcal: 3 rows in 'Your workouts'
2. Type filter 'Cycling' shows only the cycling workout
3. Home tiles: 3 workouts, 130 active minutes, 1,090 kcal (7 days)
4. Recent workouts card lists all 3

### E2E-06: Edit and delete a workout  (Pass)

1. Edited Yoga from 30 to 45 min with a note: list shows '45 min' and 'Longer flow'
2. Logged a Swimming workout; first Delete click asks 'Really delete?'
3. Second click deletes it: back to 3 workouts

### E2E-07: Find a friend, send, accept and decline requests  (Pass)

1. Alice searched 'Bob' and clicked Add friend: request listed under 'Requests you sent'
2. Alice sent Carol a request by exact email
3. Bob saw the notification badge, opened Friends and accepted: Bob has 1 friend
4. Carol declined Alice's request: Carol has 0 friends
5. Alice's friend list: Bob only (count 1)

### E2E-08: Feed: workout posts, status update, kudos, comments, notifications  (Pass)

1. Bob's Friends feed shows Alice's auto-shared workout posts (3 posts, each with a workout chip)
2. Bob gave kudos on the Cycling post: button reads 'Kudos given · 1'
3. Bob commented 'Great climb!': comment appears under the post
4. Alice posted a text status update
5. Alice sees '1 kudos' and Bob's comment on her Cycling post
6. Alice's bell lists: friend request accepted, kudos, comment

### E2E-09: Weekly goals: set, track progress, reach, history  (Pass)

1. Set 150 min weekly goal: card shows 145 / 150 min, '5 min to go' (Running 40 + Cycling 60 + Yoga 45)
2. Set 5 workouts goal: 3 / 5 workouts
3. Logged a 15 min walk: minutes goal shows 'Goal reached this week!'
4. Last 8 weeks chart is drawn for each tracked goal
5. A 'Goal reached!' notification was created

### E2E-10: Analytics dashboard totals and ranges  (Pass)

1. 30 days: 4 workouts, 160 min, 1,150 kcal (matches the 4 logged workouts)
2. Minutes by type lists Cycling 60 min; daily and weekday charts render
3. Records: longest workout Cycling 60 min, 1 friend, kudos received/given 1 / 0
4. 1 year range groups the chart by week

### E2E-11: Friends leaderboard on the home page  (Pass)

1. Bob logged 50 min: leaderboard ranks Alice (160 min) above Bob (you, 50 min)
2. 'Latest from friends' card shows Alice's posts

### E2E-12: Privacy and security: other users' data, XSS, non-friend feed  (Pass)

1. Bob tried to delete and edit Alice's workout through the API: both HTTP 404, data unchanged
2. Carol posted HTML/script text: shown as plain text, no element or script created
3. Carol (not Alice's friend) sees nothing on her Friends feed
4. Health is UP on internal port 8081; H2 console and /actuator/metrics are not reachable on 8080

### E2E-13: Profile edit and password change  (Pass)

1. Changed display name to 'Bobby Lifter' with a bio: greeting updates
2. Changed password with the current password
3. Old password no longer works
4. New password logs in and the greeting shows the new name 'Bobby Lifter'

### E2E-14: Account lockout after repeated wrong passwords  (Pass)

1. Entered 5 wrong passwords for Carol
2. Correct password is now refused: 'Too many wrong passwords ... locked for 15 minutes'
3. Lock applies only to Carol's account: Alice can still log in from the same browser

### E2E-15: Data persists across an application restart  (Pass)

1. Stopped the application process and started it again on the same database file
2. Alice logs in after restart: her 4 workouts are still there
3. Friendship with Bob (now 'Bobby Lifter') and the 160 / 150 min goal progress survived
4. Bob's changed password still works after restart
## Defects found during this round

| ID | Severity | Found in | Description | Status |
|---|---|---|---|---|
| DEF-01 | Medium | E2E-03 | Login and register pages were sent without a `Cache-Control` header, so the browser could show a cached copy to a user who is already logged in and skip the redirect to the dashboard. No data was exposed. | **Fixed in 1.0.0**: pages are now sent with `Cache-Control: no-cache` (`SecurityHeadersFilter`), with a new integration test. E2E-03 passes. |
| DEF-02 | Low | API checks | A POST to an `/api` endpoint with no session and no body answers 400 ("The request body is not valid") instead of 401, because the body is read before the login check. With a body it correctly answers 401. Nothing is leaked. | Open, listed in the release notes |
| DEF-03 | Low | API review | The 1440 minute and 20000 kcal limits are enforced by the web form only. A direct API call can store larger values, which would skew analytics and the leaderboard. | Open, listed in the release notes |

Three early failures were mistakes in the test script itself (a request
without a body, a duplicate sign-up attempted from a logged-in browser, and a
form filled before the tab finished loading). They were corrected in the
script, and none of them was a fault in the application.

## How to repeat this test

```
mvn -DskipTests package
SPRING_PROFILES_ACTIVE=prod FITLY_DB_URL=jdbc:h2:file:./target/e2e-db/fitly \
    java -jar target/fitly-backend-1.0.0.jar &
pip install playwright && python3 -m playwright install chromium
python3 scripts/e2e_system_test.py target/e2e            # scenarios E2E-01 to E2E-14
# stop the app, start it again with the same command, then:
python3 scripts/e2e_system_test.py target/e2e after-restart   # E2E-15
```

Results are written to `target/e2e/results.json` with one screenshot per scenario.
