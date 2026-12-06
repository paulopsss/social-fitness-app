# Fitly user guide (v1.0.0)

Fitly helps you log workouts, set weekly goals, see your progress and stay
motivated with friends. This guide walks through every screen.

## 1. Getting started

**Create an account**

1. Open Fitly (for a local install: http://localhost:8080) and click
   **Create a free account**.
2. Enter a display name (optional, what friends will see), your email and a
   password. The password needs at least 8 characters with at least one
   letter and one number. The hint under the field turns green when it is good.
3. Type the password again and click **Create account**. You land on your
   dashboard, already logged in.

**Log in and out**

- Click **Login**, enter your email and password. After 5 wrong passwords the
  account is locked for 15 minutes to protect it.
- **Log out** is at the top right of every screen. Sessions also end after 30
  minutes without activity.

## 2. The dashboard

The top bar has seven tabs, a bell for notifications and **Log out**.

### Home
Your week at a glance:
- Tiles: workouts, active minutes and calories in the last 7 days, and your
  current day streak.
- This week's goals with progress bars.
- Friends leaderboard: you and your friends ranked by minutes this week.
- Your 5 most recent workouts and the latest posts from friends.

Click **+ Log a workout** to jump straight to the workout form.

### Workouts
- **Log a workout:** choose the type (22 types, from Running to Tai Chi), the
  date (today by default), minutes, and optionally calories and a note. Click
  **Log workout**. The workout is also shared automatically in the feed.
- **Your workouts:** newest first. Use the type filter at the top to show one type.
- **Edit** opens a dialog where you can change any field.
- **Delete** asks once more ("Really delete?") before removing the workout
  and its feed post.

### Feed
- Switch between **Everyone**, **Friends** and **Me**.
- **Share an update:** write a status (up to 1000 characters) and click **Post**.
- Workout posts show a summary chip (type, minutes, calories, date, note).
- **Give kudos** on a friend's post (click again to take it back). You see
  who gave kudos on your own posts.
- Write a comment under any post and click **Send**. You can delete your own
  comments, and any comment on your own posts.
- Delete your own posts with **Delete**.

### Friends
- **Find people:** search by name or email (2+ characters). Each result shows
  **Add friend**, **Request sent**, **Accept** or **✓ Friends**.
- **Or add by exact email:** send a request to an exact address.
- **Requests for you:** **Accept** or **Decline**. If you send a request to
  someone who already asked you, you become friends straight away.
- **Requests you sent:** **Cancel** a request.
- **Your friends:** **Remove** asks once more before removing.

### Goals
Weeks run Monday to Sunday. You can track three kinds of goal at once:
active minutes (150 min is a common target), number of workouts, and
calories burned.
- Enter a target and click **Set goal** (or **Update**). The card shows
  progress, what is left, and your streak of weeks in a row.
- When you reach a goal the card says **Goal reached this week!** and you
  get a notification.
- **Stop tracking** removes a goal.
- **Last 8 weeks** charts each goal: teal bars are weeks you hit, gray bars
  are misses, the dashed line is the target.

### Analytics
Choose **7 days**, **30 days**, **90 days** or **1 year**.
- Tiles compare workouts, minutes and calories with the period before.
- Active minutes per day (per week for 1 year). Hover a bar for details or
  open **Show as table**.
- Minutes by workout type, by weekday and by category (cardio, strength,
  flexibility, sport, mind and body).
- Records and social: longest workout, streaks, all-time totals, friends,
  posts, kudos received and given.

### Profile
- **Public profile:** change your display name and bio, then **Save profile**.
- **Change password:** enter your current password and the new one twice.

### Notifications
The bell shows a red count of unread notifications. Click it to see friend
requests, accepted requests, kudos, comments, logged workouts and goals
reached. Opening the list marks them as read; click one to jump to its tab.

## 3. Tips and answers

| Question | Answer |
|---|---|
| I forgot my password | There is no self-service reset yet. Ask the administrator. |
| "Too many wrong passwords" | Wait 15 minutes, then log in with the right password. |
| My friend does not see my workouts | They need to accept your friend request, and they should pick **Friends** or **Everyone** in the feed. |
| Can friends edit my data? | No. Only you can change or delete your workouts, posts and profile. |
| Does my data survive a restart? | Yes, everything is stored in the database. |
