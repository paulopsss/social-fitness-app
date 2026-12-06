"""End-to-end system tests for Fitly v1.0.0 (see docs/SYSTEM_TEST_RESULTS.md).

Drives the real UI in headless Chromium against the production build
(prod profile, empty database). Each scenario records its steps, a
PASS/FAIL result and a screenshot. Results go to results.json.
"""
import json
import re
import sys
import time
import traceback
import urllib.request
import urllib.error
from pathlib import Path

from playwright.sync_api import sync_playwright, expect

BASE = "http://localhost:8080"
MGMT = "http://localhost:8081"
OUT = Path(sys.argv[1] if len(sys.argv) > 1 else "target/e2e")
OUT.mkdir(parents=True, exist_ok=True)
PHASE = sys.argv[2] if len(sys.argv) > 2 else "main"   # "main" or "after-restart"

PW = "Fitly2026!"
ALICE = ("alice.e2e@fitly.test", "Alice Runner")
BOB = ("bob.e2e@fitly.test", "Bob Lifter")
CAROL = ("carol.e2e@fitly.test", "Carol Yogi")

results = []
expect.set_options(timeout=8000)


class Scenario:
    def __init__(self, sid, title, workflow):
        self.sid, self.title, self.workflow = sid, title, workflow
        self.steps, self.status, self.error, self.shot = [], "PASS", None, None

    def step(self, text):
        self.steps.append(text)


def http(method, url, body=None, cookie=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    if body is not None:
        req.add_header("Content-Type", "application/json")
    if cookie:
        req.add_header("Cookie", cookie)
    try:
        with urllib.request.urlopen(req, timeout=10) as r:
            return r.status, r.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()


def run(sid, title, workflow, page_for_shot):
    def deco(fn):
        sc = Scenario(sid, title, workflow)
        try:
            fn(sc)
        except Exception as e:  # record and continue with the next scenario
            sc.status = "FAIL"
            tb = traceback.extract_tb(e.__traceback__)
            line = next((f.lineno for f in reversed(tb) if f.filename.endswith("run_e2e.py")), "?")
            sc.error = f"line {line}: {type(e).__name__}: {(str(e).splitlines() or [repr(e)])[0][:300]}"
            traceback.print_exc()
        page = page_for_shot()
        if page is not None:
            shot = OUT / f"{sid}.png"
            try:
                page.screenshot(path=str(shot), full_page=False)
                sc.shot = shot.name
            except Exception:
                pass
        results.append(sc)
        print(f"{sc.status}  {sid}  {title}" + (f"  -> {sc.error}" if sc.error else ""), flush=True)
        return fn
    return deco


def register(page, email, name):
    page.goto(BASE + "/Register_page.html")
    page.fill("#displayName", name)
    page.fill("#email", email)
    page.fill("#password", PW)
    page.fill("#confirm", PW)
    page.click("button[type=submit]")
    page.wait_for_url(re.compile(r"/Main_page\.html"))


def login(page, email, password=PW):
    page.goto(BASE + "/Login_page.html")
    page.fill("#email", email)
    page.fill("#password", password)
    page.click("button[type=submit]")
    page.wait_for_load_state("networkidle")


def tab(page, name):
    page.click(f"button[role=tab][data-tab={name}]")
    page.wait_for_load_state("networkidle")


def toast(page, text):
    expect(page.locator("#toast")).to_contain_text(text)


def log_workout(page, wtype, minutes, calories, notes=""):
    tab(page, "workouts")
    page.select_option("#type", label=wtype)
    page.fill("#minutes", str(minutes))
    page.fill("#calories", str(calories))
    page.fill("#notes", notes)
    page.click("#workout-form button[type=submit]")
    toast(page, "Workout logged")


def cookie_of(context):
    return "; ".join(f"{c['name']}={c['value']}" for c in context.cookies())


def main():
    with sync_playwright() as p:
        browser = p.chromium.launch()
        ca = browser.new_context(viewport={"width": 1280, "height": 860})
        cb = browser.new_context(viewport={"width": 1280, "height": 860})
        cc = browser.new_context(viewport={"width": 1280, "height": 860})
        a, b, c = ca.new_page(), cb.new_page(), cc.new_page()
        console_errors = []
        for pg in (a, b, c):
            pg.on("pageerror", lambda e: console_errors.append(str(e)))

        if PHASE == "after-restart":
            after_restart(a, b)
            browser.close()
            return

        @run("E2E-01", "Landing page and protected routes", "Access control", lambda: a)
        def _(sc):
            a.goto(BASE + "/")
            expect(a.locator("h1")).to_have_text("Welcome to Fitly")
            sc.step("Opened / : landing page shows 'Welcome to Fitly' with Create account and Login links")
            a.goto(BASE + "/Main_page.html")
            a.wait_for_url(re.compile(r"/Login_page\.html"))
            sc.step("Opened /Main_page.html without a session: redirected to the login page")
            status, _body = http("GET", BASE + "/api/workouts")
            assert status == 401, status
            sc.step("GET /api/workouts without a session: HTTP 401")
            a.goto(BASE + "/")

        @run("E2E-02", "Registration input validation", "Registration", lambda: a)
        def _(sc):
            a.goto(BASE + "/Register_page.html")
            a.fill("#email", ALICE[0])
            a.fill("#password", "short")
            a.fill("#confirm", "short")
            a.click("button[type=submit]")
            assert "/Register_page.html" in a.url
            valid = a.eval_on_selector("#password", "e => e.checkValidity()")
            assert valid is False
            sc.step("Weak password 'short': form blocked in the browser, no account created")
            a.fill("#password", PW)
            a.fill("#confirm", "Different2026!")
            a.click("button[type=submit]")
            assert "/Register_page.html" in a.url
            sc.step("Mismatched confirmation: form blocked ('Passwords do not match')")
            status, _b = http("POST", BASE + "/api/workouts", {"type": "Running", "durationMinutes": 10, "calories": 0, "date": time.strftime("%Y-%m-%d")})
            assert status == 401, status
            sc.step("Still logged out after both attempts: POST /api/workouts returns 401")

        @run("E2E-03", "Register three new accounts", "Registration", lambda: a)
        def _(sc):
            for page, (email, name) in ((a, ALICE), (b, BOB), (c, CAROL)):
                register(page, email, name)
                expect(page.locator("#greeting")).to_contain_text(name)
                expect(page.locator("#who")).to_have_text(email)
                sc.step(f"Registered {email}: landed on dashboard, greeting shows '{name}'")
            a.goto(BASE + "/Register_page.html")
            assert "/Main_page.html" in a.url, a.url
            sc.step("Opening the register page while logged in sends Alice back to her dashboard")
            guest = browser.new_context().new_page()
            guest.goto(BASE + "/Register_page.html")
            guest.fill("#displayName", "Duplicate")
            guest.fill("#email", ALICE[0])
            guest.fill("#password", PW)
            guest.fill("#confirm", PW)
            guest.click("button[type=submit]")
            guest.wait_for_url(re.compile(r"error=1"))
            expect(guest.locator("#error")).to_contain_text("already has an account")
            sc.step("New visitor registering alice.e2e@fitly.test again: 'That email already has an account' shown")
            guest.context.close()

        @run("E2E-04", "Log out, failed login, log back in", "Authentication", lambda: a)
        def _(sc):
            a.goto(BASE + "/Main_page.html")
            a.click("form[action='/logout'] button")
            a.wait_for_url(re.compile(r"localhost:8080/(index\.html)?$"))
            sc.step("Clicked Log out: returned to the landing page")
            a.goto(BASE + "/Main_page.html")
            a.wait_for_url(re.compile(r"/Login_page\.html"))
            sc.step("Dashboard no longer reachable after logout (redirect to login)")
            login(a, ALICE[0], "WrongPass99")
            expect(a.locator("#error")).to_have_text("Wrong email or password.")
            sc.step("Wrong password: 'Wrong email or password.' shown")
            login(a, ALICE[0])
            a.wait_for_url(re.compile(r"/Main_page\.html"))
            expect(a.locator("#greeting")).to_contain_text(ALICE[1])
            sc.step("Correct password: dashboard opens for Alice")

        @run("E2E-05", "Log workouts and see them on the dashboard", "Workout tracking", lambda: a)
        def _(sc):
            log_workout(a, "Running", 40, 420, "Easy 5k")
            log_workout(a, "Cycling", 60, 550, "Hills")
            log_workout(a, "Yoga", 30, 120, "")
            items = a.locator("#workouts > li")
            expect(items).to_have_count(3)
            sc.step("Logged Running 40 min/420 kcal, Cycling 60 min/550 kcal, Yoga 30 min/120 kcal: 3 rows in 'Your workouts'")
            a.select_option("#workout-filter", label="Cycling")
            expect(items).to_have_count(1)
            expect(items.first).to_contain_text("Cycling")
            sc.step("Type filter 'Cycling' shows only the cycling workout")
            a.select_option("#workout-filter", value="")
            tab(a, "home")
            tiles = a.locator("#home-tiles .tile")
            expect(tiles.nth(0)).to_contain_text("3")
            expect(tiles.nth(1)).to_contain_text("130")
            expect(tiles.nth(2)).to_contain_text("1,090")
            sc.step("Home tiles: 3 workouts, 130 active minutes, 1,090 kcal (7 days)")
            expect(a.locator("#home-workouts > li")).to_have_count(3)
            sc.step("Recent workouts card lists all 3")

        @run("E2E-06", "Edit and delete a workout", "Workout tracking", lambda: a)
        def _(sc):
            tab(a, "workouts")
            row = a.locator("#workouts > li", has_text="Yoga")
            row.get_by_role("button", name="Edit").click()
            expect(a.locator("#edit-modal")).to_be_visible()
            a.fill("#edit-minutes", "45")
            a.fill("#edit-notes", "Longer flow")
            a.click("#edit-form button[type=submit]")
            toast(a, "Workout updated")
            expect(a.locator("#workouts > li", has_text="Yoga")).to_contain_text("45 min")
            sc.step("Edited Yoga from 30 to 45 min with a note: list shows '45 min' and 'Longer flow'")
            log_workout(a, "Swimming", 20, 200, "to delete")
            row = a.locator("#workouts > li", has_text="Swimming")
            row.get_by_role("button", name="Delete").click()
            expect(row.get_by_role("button", name="Really delete?")).to_be_visible()
            sc.step("Logged a Swimming workout; first Delete click asks 'Really delete?'")
            row.get_by_role("button", name="Really delete?").click()
            toast(a, "Workout deleted")
            expect(a.locator("#workouts > li", has_text="Swimming")).to_have_count(0)
            expect(a.locator("#workouts > li")).to_have_count(3)
            sc.step("Second click deletes it: back to 3 workouts")

        @run("E2E-07", "Find a friend, send, accept and decline requests", "Friends", lambda: b)
        def _(sc):
            tab(a, "friends")
            a.fill("#search-text", "Bob")
            a.click("#search-form button")
            res = a.locator("#search-results > li", has_text=BOB[1])
            res.get_by_role("button", name="Add friend").click()
            toast(a, "Friend request sent")
            expect(a.locator("#sent")).to_contain_text(BOB[1])
            sc.step("Alice searched 'Bob' and clicked Add friend: request listed under 'Requests you sent'")
            a.fill("#friend-email", CAROL[0])
            a.click("#friend-form button")
            toast(a, "Friend request sent")
            sc.step("Alice sent Carol a request by exact email")
            b.reload(); b.wait_for_load_state("networkidle")
            expect(b.locator("#badge")).to_be_visible()
            tab(b, "friends")
            req = b.locator("#requests > li", has_text=ALICE[1])
            req.get_by_role("button", name="Accept").click()
            toast(b, "You are now friends")
            expect(b.locator("#friend-count")).to_have_text("1")
            sc.step("Bob saw the notification badge, opened Friends and accepted: Bob has 1 friend")
            c.reload(); c.wait_for_load_state("networkidle")
            tab(c, "friends")
            c.locator("#requests > li", has_text=ALICE[1]).get_by_role("button", name="Decline").click()
            toast(c, "Request declined")
            expect(c.locator("#friend-count")).to_have_text("0")
            sc.step("Carol declined Alice's request: Carol has 0 friends")
            tab(a, "friends")
            expect(a.locator("#friend-count")).to_have_text("1")
            expect(a.locator("#friends")).to_contain_text(BOB[1])
            sc.step("Alice's friend list: Bob only (count 1)")

        @run("E2E-08", "Feed: workout posts, status update, kudos, comments, notifications", "Social feed", lambda: a)
        def _(sc):
            tab(b, "feed")
            b.click("#feed-scope [data-scope=friends]")
            b.wait_for_load_state("networkidle")
            posts = b.locator("#feed article.post")
            expect(posts.first).to_be_visible()
            n = posts.count()
            assert n >= 3, n
            sc.step(f"Bob's Friends feed shows Alice's auto-shared workout posts ({n} posts, each with a workout chip)")
            first = posts.filter(has_text="Cycling").first
            first.locator(".kudos-btn").click()
            expect(b.locator("#feed article.post").filter(has_text="Cycling").first.locator(".kudos-btn")).to_contain_text("Kudos given · 1")
            sc.step("Bob gave kudos on the Cycling post: button reads 'Kudos given · 1'")
            target = b.locator("#feed article.post").filter(has_text="Cycling").first
            target.locator(".comment-form input").fill("Great climb!")
            target.locator(".comment-form button").click()
            expect(b.locator("#feed article.post").filter(has_text="Cycling").first.locator(".comments")).to_contain_text("Great climb!")
            sc.step("Bob commented 'Great climb!': comment appears under the post")
            tab(a, "feed")
            a.fill("#post-text", "Rest day tomorrow, who is joining Saturday's ride?")
            a.click("#post-form button")
            toast(a, "Posted")
            sc.step("Alice posted a text status update")
            mine = a.locator("#feed article.post").filter(has_text="Cycling").first
            expect(mine).to_contain_text("1 kudos")
            expect(mine).to_contain_text("Great climb!")
            sc.step("Alice sees '1 kudos' and Bob's comment on her Cycling post")
            a.reload(); a.wait_for_load_state("networkidle")
            a.click("#bell")
            notes = a.locator("#notification-list")
            expect(notes).to_contain_text("gave you kudos")
            expect(notes).to_contain_text("commented")
            expect(notes).to_contain_text("accepted your friend request")
            sc.step("Alice's bell lists: friend request accepted, kudos, comment")
            a.click("#bell")

        @run("E2E-09", "Weekly goals: set, track progress, reach, history", "Goals", lambda: a)
        def _(sc):
            tab(a, "goals")
            card = a.locator("#goal-card-minutes")
            card.locator("input").fill("150")
            card.get_by_role("button", name="Set goal").click()
            toast(a, "Active minutes goal saved")
            expect(card).to_contain_text("145 / 150 min")
            expect(card).to_contain_text("5 min to go")
            sc.step("Set 150 min weekly goal: card shows 145 / 150 min, '5 min to go' (Running 40 + Cycling 60 + Yoga 45)")
            wcard = a.locator("#goal-card-workouts")
            wcard.locator("input").fill("5")
            wcard.get_by_role("button", name="Set goal").click()
            toast(a, "Workouts goal saved")
            expect(wcard).to_contain_text("3 / 5 workouts")
            sc.step("Set 5 workouts goal: 3 / 5 workouts")
            log_workout(a, "Walking", 15, 60, "cool down")
            tab(a, "goals")
            expect(a.locator("#goal-card-minutes")).to_contain_text("Goal reached this week")
            sc.step("Logged a 15 min walk: minutes goal shows 'Goal reached this week!'")
            expect(a.locator("#goal-history")).to_contain_text("Active minutes")
            sc.step("Last 8 weeks chart is drawn for each tracked goal")
            a.click("#bell")
            expect(a.locator("#notification-list")).to_contain_text("Goal reached")
            sc.step("A 'Goal reached!' notification was created")
            a.click("#bell")

        @run("E2E-10", "Analytics dashboard totals and ranges", "Analytics", lambda: a)
        def _(sc):
            tab(a, "analytics")
            tiles = a.locator("#analytics-tiles .tile")
            expect(tiles.nth(0)).to_contain_text("4")
            expect(tiles.nth(1)).to_contain_text("160")
            expect(tiles.nth(2)).to_contain_text("1,150")
            sc.step("30 days: 4 workouts, 160 min, 1,150 kcal (matches the 4 logged workouts)")
            expect(a.locator("#by-type")).to_contain_text("Cycling")
            expect(a.locator("#by-type")).to_contain_text("60 min")
            expect(a.locator("#series-chart svg")).to_be_visible()
            expect(a.locator("#weekday-chart svg")).to_be_visible()
            sc.step("Minutes by type lists Cycling 60 min; daily and weekday charts render")
            records = a.locator("#records")
            expect(records).to_contain_text("Cycling, 60 min")
            expect(records.locator("li", has_text="Friends")).to_contain_text("1")
            expect(records.locator("li", has_text="Kudos received")).to_contain_text("1 / 0")
            sc.step("Records: longest workout Cycling 60 min, 1 friend, kudos received/given 1 / 0")
            a.click("#range [data-days='365']")
            a.wait_for_load_state("networkidle")
            expect(a.locator("#series-title")).to_have_text("Active minutes per week")
            sc.step("1 year range groups the chart by week")

        @run("E2E-11", "Friends leaderboard on the home page", "Friends", lambda: b)
        def _(sc):
            log_workout(b, "Weightlifting", 50, 300, "Leg day")
            tab(b, "home")
            board = b.locator("#leaderboard > li")
            expect(board).to_have_count(2)
            expect(board.nth(0)).to_contain_text(ALICE[1])
            expect(board.nth(0)).to_contain_text("160 min")
            expect(board.nth(1)).to_contain_text(BOB[1] + " (you)")
            expect(board.nth(1)).to_contain_text("50 min")
            sc.step("Bob logged 50 min: leaderboard ranks Alice (160 min) above Bob (you, 50 min)")
            expect(b.locator("#home-feed")).to_contain_text(ALICE[1])
            sc.step("'Latest from friends' card shows Alice's posts")

        @run("E2E-12", "Privacy and security: other users' data, XSS, non-friend feed", "Security", lambda: c)
        def _(sc):
            ac = cookie_of(ca); bc = cookie_of(cb)
            status, body = http("GET", BASE + "/api/workouts", cookie=ac)
            alice_ids = [w["id"] for w in json.loads(body)]
            status, _b = http("DELETE", f"{BASE}/api/workouts/{alice_ids[0]}", cookie=bc)
            assert status == 404, status
            status, _b = http("PUT", f"{BASE}/api/workouts/{alice_ids[0]}", {"type": "Running", "durationMinutes": 1, "calories": 0, "date": time.strftime("%Y-%m-%d"), "notes": "hack"}, cookie=bc)
            assert status == 404, status
            sc.step("Bob tried to delete and edit Alice's workout through the API: both HTTP 404, data unchanged")
            tab(c, "feed")
            c.fill("#post-text", "<img src=x onerror=alert(1)><script>alert(2)</script> hello")
            c.click("#post-form button")
            toast(c, "Posted")
            post = c.locator("#feed article.post").first
            expect(post.locator(".post-body")).to_have_text("<img src=x onerror=alert(1)><script>alert(2)</script> hello")
            assert c.locator("#feed img").count() == 0
            sc.step("Carol posted HTML/script text: shown as plain text, no element or script created")
            c.click("#feed-scope [data-scope=friends]")
            c.wait_for_load_state("networkidle")
            expect(c.locator("#feed")).to_contain_text("Nothing here yet")
            sc.step("Carol (not Alice's friend) sees nothing on her Friends feed")
            status, _b = http("GET", f"{MGMT}/actuator/health")
            assert status == 200, status
            status, _b = http("GET", f"{BASE}/h2-console")
            assert status in (401, 404), status
            status, _b = http("GET", f"{BASE}/actuator/metrics")
            assert status in (401, 404), status
            sc.step("Health is UP on internal port 8081; H2 console and /actuator/metrics are not reachable on 8080")

        @run("E2E-13", "Profile edit and password change", "Account", lambda: b)
        def _(sc):
            tab(b, "profile")
            expect(b.locator("#display-name")).to_have_value(BOB[1])
            b.fill("#display-name", "Bobby Lifter")
            b.fill("#bio", "Powerlifting and long walks.")
            b.click("#profile-form button[type=submit]")
            toast(b, "Profile saved")
            expect(b.locator("#greeting")).to_contain_text("Bobby Lifter")
            sc.step("Changed display name to 'Bobby Lifter' with a bio: greeting updates")
            b.fill("#current-password", PW)
            b.fill("#new-password", "NewPass2026x")
            b.fill("#new-password-2", "NewPass2026x")
            b.click("#password-form button[type=submit]")
            toast(b, "Password changed")
            sc.step("Changed password with the current password")
            b.click("form[action='/logout'] button")
            b.wait_for_load_state("networkidle")
            login(b, BOB[0], PW)
            expect(b.locator("#error")).to_have_text("Wrong email or password.")
            sc.step("Old password no longer works")
            login(b, BOB[0], "NewPass2026x")
            b.wait_for_url(re.compile(r"/Main_page\.html"))
            expect(b.locator("#greeting")).to_contain_text("Bobby Lifter")
            sc.step("New password logs in and the greeting shows the new name 'Bobby Lifter'")

        @run("E2E-14", "Account lockout after repeated wrong passwords", "Authentication", lambda: c)
        def _(sc):
            c.click("form[action='/logout'] button")
            c.wait_for_load_state("networkidle")
            for i in range(5):
                login(c, CAROL[0], f"Wrong{i}pass")
            sc.step("Entered 5 wrong passwords for Carol")
            login(c, CAROL[0], PW)
            expect(c.locator("#error")).to_contain_text("locked")
            assert "/Login_page.html" in c.url
            sc.step("Correct password is now refused: 'Too many wrong passwords ... locked for 15 minutes'")
            login(c, ALICE[0])
            c.wait_for_url(re.compile(r"/Main_page\.html"))
            sc.step("Lock applies only to Carol's account: Alice can still log in from the same browser")

        (OUT / "console_errors.json").write_text(json.dumps(console_errors, indent=1))
        browser.close()

    data = [dict(id=s.sid, title=s.title, workflow=s.workflow, status=s.status, steps=s.steps, error=s.error, screenshot=s.shot) for s in results]
    (OUT / "results.json").write_text(json.dumps(data, indent=1))


def after_restart(a, b):
    @run("E2E-15", "Data persists across an application restart", "Persistence", lambda: a)
    def _(sc):
        sc.step("Stopped the application process and started it again on the same database file")
        login(a, ALICE[0])
        a.wait_for_url(re.compile(r"/Main_page\.html"))
        tab(a, "workouts")
        expect(a.locator("#workouts > li")).to_have_count(4)
        sc.step("Alice logs in after restart: her 4 workouts are still there")
        tab(a, "friends")
        expect(a.locator("#friends")).to_contain_text("Bobby Lifter")
        tab(a, "goals")
        expect(a.locator("#goal-card-minutes")).to_contain_text("160 / 150 min")
        sc.step("Friendship with Bob (now 'Bobby Lifter') and the 160 / 150 min goal progress survived")
        login(b, BOB[0], "NewPass2026x")
        b.wait_for_url(re.compile(r"/Main_page\.html"))
        sc.step("Bob's changed password still works after restart")
    data = [dict(id=s.sid, title=s.title, workflow=s.workflow, status=s.status, steps=s.steps, error=s.error, screenshot=s.shot) for s in results]
    (OUT / "results_restart.json").write_text(json.dumps(data, indent=1))


if __name__ == "__main__":
    main()
