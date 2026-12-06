// Fitly app. Talks to the JSON API under /api and draws every tab.
// All user supplied text goes in with textContent, never innerHTML, so it cannot inject markup.
"use strict";

const $ = (id) => document.getElementById(id);
const SVG = "http://www.w3.org/2000/svg";
const state = { types: [], workouts: [], feedScope: "all", days: 30, profile: null, pendingDelete: null, editing: null };

// ---------------------------------------------------------------- helpers

function el(tag, options, children) {
  const node = document.createElement(tag);
  const o = typeof options === "string" ? { text: options } : options || {};
  if (o.text !== undefined && o.text !== null) node.textContent = o.text;
  if (o.cls) node.className = o.cls;
  if (o.attrs) Object.entries(o.attrs).forEach(([k, v]) => node.setAttribute(k, v));
  if (o.on) Object.entries(o.on).forEach(([k, v]) => node.addEventListener(k, v));
  (children || []).forEach((c) => c && node.appendChild(c));
  return node;
}

function button(label, onClick, cls) {
  return el("button", { text: label, cls: cls || "small", attrs: { type: "button" }, on: { click: onClick } });
}

function svg(tag, attrs, text) {
  const node = document.createElementNS(SVG, tag);
  Object.entries(attrs || {}).forEach(([k, v]) => node.setAttribute(k, v));
  if (text !== undefined) node.textContent = text;
  return node;
}

let toastTimer = null;
function toast(text, bad) {
  const box = $("toast");
  box.textContent = text;
  box.className = bad ? "toast bad" : "toast";
  box.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { box.hidden = true; }, 3500);
}

async function api(method, url, body) {
  const options = { method, headers: {} };
  if (body !== undefined) {
    options.headers["Content-Type"] = "application/json";
    options.body = JSON.stringify(body);
  }
  const response = await fetch(url, options);
  if (response.status === 401) {
    window.location.href = "/Login_page.html";
    throw new Error("Your session ended. Please log in again.");
  }
  if (response.status === 204) return null;
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data.error || "Something went wrong");
  return data;
}

async function run(action, success) {
  try {
    await action();
    if (success) toast(success);
  } catch (e) {
    toast(e.message, true);
  }
}

function fill(target, items, draw, emptyText) {
  const list = typeof target === "string" ? $(target) : target;
  list.replaceChildren();
  if (!items || items.length === 0) {
    if (emptyText) list.appendChild(el(list.tagName === "UL" || list.tagName === "OL" ? "li" : "p", { text: emptyText, cls: "empty" }));
    return;
  }
  items.forEach((item) => list.appendChild(draw(item)));
}

const today = () => {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
};
const parseDate = (iso) => new Date(iso.length === 10 ? iso + "T00:00:00" : iso);
const fmtDate = (iso) => parseDate(iso).toLocaleDateString(undefined, { weekday: "short", month: "short", day: "numeric" });
const shortDate = (iso) => parseDate(iso).toLocaleDateString(undefined, { month: "short", day: "numeric" });
const num = (n) => Number(n || 0).toLocaleString();

function ago(iso) {
  const seconds = (Date.now() - parseDate(iso).getTime()) / 1000;
  if (seconds < 60) return "just now";
  if (seconds < 3600) return Math.floor(seconds / 60) + " min ago";
  if (seconds < 86400) return Math.floor(seconds / 3600) + " h ago";
  if (seconds < 7 * 86400) return Math.floor(seconds / 86400) + " d ago";
  return shortDate(iso);
}

const nameOf = (name, email) => name || email;
function avatar(name) {
  const letters = (name || "?").split(/[\s@.]+/).filter(Boolean).slice(0, 2).map((p) => p[0].toUpperCase()).join("");
  return el("span", { text: letters || "?", cls: "avatar", attrs: { "aria-hidden": "true" } });
}

function greeting(name) {
  const hour = new Date().getHours();
  const part = hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening";
  return name ? part + ", " + name : part;
}

function tile(label, value, unit, delta) {
  const v = el("div", { cls: "value", text: value });
  if (unit) v.appendChild(el("span", { cls: "unit", text: unit }));
  return el("div", { cls: "tile" }, [el("div", { cls: "label", text: label }), v, delta ? el("div", { cls: "delta", text: delta }) : null]);
}

function change(now, before) {
  if (!before) return now ? "new this period" : "no activity before";
  const pct = Math.round(((now - before) / before) * 100);
  return (pct >= 0 ? "▲ " : "▼ ") + Math.abs(pct) + "% vs previous period";
}

// ---------------------------------------------------------------- tabs

const loaders = {
  home: loadHome, workouts: loadWorkouts, feed: loadFeed, friends: loadFriends,
  goals: loadGoals, analytics: loadAnalytics, profile: loadProfileForm,
};

function show(tab) {
  if (!loaders[tab]) tab = "home";
  document.querySelectorAll("[role=tab]").forEach((b) => b.setAttribute("aria-selected", String(b.dataset.tab === tab)));
  document.querySelectorAll("[role=tabpanel]").forEach((p) => { p.hidden = p.id !== "tab-" + tab; });
  if (location.hash !== "#" + tab) history.replaceState(null, "", "#" + tab);
  run(loaders[tab]);
}

document.querySelectorAll("[role=tab]").forEach((b) => b.addEventListener("click", () => show(b.dataset.tab)));
document.addEventListener("click", (event) => {
  const target = event.target.closest("[data-goto]");
  if (target) show(target.dataset.goto);
  if (event.target.closest("[data-open-log]")) { show("workouts"); $("minutes").focus(); }
});
window.addEventListener("hashchange", () => show(location.hash.slice(1)));

// ---------------------------------------------------------------- profile

async function loadProfile() {
  state.profile = await api("GET", "/api/profile");
  $("greeting").textContent = greeting(state.profile.displayName);
  $("who").textContent = state.profile.email;
}

async function loadProfileForm() {
  await loadProfile();
  $("display-name").value = state.profile.displayName || "";
  $("bio").value = state.profile.bio || "";
}

$("profile-form").addEventListener("submit", (event) => {
  event.preventDefault();
  run(async () => {
    await api("PUT", "/api/profile", { displayName: $("display-name").value, bio: $("bio").value });
    await loadProfile();
  }, "Profile saved");
});

$("password-form").addEventListener("submit", (event) => {
  event.preventDefault();
  if ($("new-password").value !== $("new-password-2").value) { toast("The new passwords do not match", true); return; }
  run(async () => {
    await api("PUT", "/api/account/password", { currentPassword: $("current-password").value, newPassword: $("new-password").value });
    $("password-form").reset();
  }, "Password changed");
});

// ---------------------------------------------------------------- home

async function loadHome() {
  const [a, goals, board, workouts, feed] = await Promise.all([
    api("GET", "/api/analytics?days=7"), api("GET", "/api/goals"), api("GET", "/api/friends/leaderboard"),
    api("GET", "/api/workouts"), api("GET", "/api/feed?scope=friends"), loadProfile(),
  ]);
  $("home-tiles").replaceChildren(
    tile("Workouts (7 days)", num(a.totalWorkouts)),
    tile("Active minutes", num(a.totalMinutes), "min"),
    tile("Calories", num(a.totalCalories), "kcal"),
    tile("Day streak", num(a.streaks.current), a.streaks.current === 1 ? "day" : "days", "Best: " + a.streaks.longest),
  );
  fill("home-goals", goals, (g) => goalSummary(g), "No goals yet. Set one on the Goals tab.");
  fill("leaderboard", board, (r) => {
    const li = el("li", { cls: "row" }, [avatar(r.name), el("div", { cls: "grow" }, [
      el("div", { text: r.name + (r.me ? " (you)" : "") }), el("div", { cls: "meta", text: r.workouts + " workouts" }),
    ]), el("b", { text: num(r.minutes) + " min" })]);
    return li;
  }, "");
  if (board.length === 1) $("leaderboard").appendChild(el("li", { cls: "empty", text: "Add friends to compete with them." }));
  fill("home-workouts", workouts.slice(0, 5), (w) => el("li", {}, [
    el("div", { text: w.type + " · " + w.durationMinutes + " min · " + num(w.calories) + " kcal" }),
    el("div", { cls: "meta", text: fmtDate(w.date) }),
  ]), "No workouts yet.");
  fill("home-feed", feed.slice(0, 5), (p) => el("li", {}, [
    el("div", { text: nameOf(p.authorName, p.authorEmail) + ": " + p.content }),
    el("div", { cls: "meta", text: ago(p.createdAt) + " · " + p.likeCount + " kudos" }),
  ]), "Nothing from friends yet.");
}

function goalSummary(g, hideLabel) {
  const fillBar = el("div", { cls: "bar-fill" + (g.completed ? " done" : "") });
  fillBar.style.width = g.percent + "%";
  return el("div", { cls: "goal" }, [
    el("div", { cls: "row" }, [el("b", { text: hideLabel ? num(g.done) + " / " + num(g.target) + " " + g.unit : g.label }), g.completed ? el("span", { cls: "pill good", text: "✓ Done" }) : el("span", { cls: "meta", text: g.percent + "%" })]),
    el("div", { cls: "bar", attrs: { role: "progressbar", "aria-valuenow": g.percent, "aria-valuemin": 0, "aria-valuemax": 100, "aria-label": g.label } }, [fillBar]),
    el("div", { cls: "meta", text: num(g.done) + " of " + num(g.target) + " " + g.unit + (g.streakWeeks > 1 ? " · " + g.streakWeeks + " week streak" : "") }),
  ]);
}

// ---------------------------------------------------------------- workouts

async function loadTypes() {
  if (state.types.length) return;
  state.types = await api("GET", "/api/workout-types");
  ["type", "edit-type"].forEach((id) => state.types.forEach((name) => $(id).appendChild(el("option", name))));
  state.types.forEach((name) => $("workout-filter").appendChild(el("option", name)));
}

async function loadWorkouts() {
  await loadTypes();
  if (!$("date").value) $("date").value = today();
  state.workouts = await api("GET", "/api/workouts");
  drawWorkouts();
}

function drawWorkouts() {
  const filter = $("workout-filter").value;
  const list = state.workouts.filter((w) => !filter || w.type === filter);
  fill("workouts", list, (w) => {
    const confirming = state.pendingDelete === w.id;
    const del = button(confirming ? "Really delete?" : "Delete", () => run(async () => {
      if (!confirming) { state.pendingDelete = w.id; drawWorkouts(); return; }
      state.pendingDelete = null;
      await api("DELETE", "/api/workouts/" + w.id);
      await loadWorkouts();
    }, confirming ? "Workout deleted" : null), "small" + (confirming ? " danger" : ""));
    return el("li", { cls: "row" }, [
      el("div", { cls: "grow" }, [
        el("div", {}, [el("b", { text: w.type }), document.createTextNode(" · " + w.durationMinutes + " min · " + num(w.calories) + " kcal")]),
        el("div", { cls: "meta", text: fmtDate(w.date) + (w.notes ? " · " + w.notes : "") }),
      ]),
      el("div", { cls: "actions" }, [button("Edit", () => openEdit(w)), del]),
    ]);
  }, filter ? "No " + filter + " workouts." : "No workouts yet. Log your first one!");
}

$("workout-filter").addEventListener("change", drawWorkouts);

function formBody(prefix) {
  const calories = $(prefix + "calories").value;
  return {
    type: $(prefix + "type").value,
    durationMinutes: Number($(prefix + "minutes").value),
    calories: calories === "" ? 0 : Number(calories),
    date: $(prefix + "date").value,
    notes: $(prefix + "notes").value,
  };
}

$("workout-form").addEventListener("submit", (event) => {
  event.preventDefault();
  run(async () => {
    await api("POST", "/api/workouts", formBody(""));
    const type = $("type").value;
    $("workout-form").reset();
    $("type").value = type;
    $("date").value = today();
    await loadWorkouts();
    refreshBadge();
  }, "Workout logged and shared with friends");
});

function openEdit(w) {
  state.editing = w.id;
  $("edit-type").value = w.type;
  $("edit-date").value = w.date;
  $("edit-minutes").value = w.durationMinutes;
  $("edit-calories").value = w.calories;
  $("edit-notes").value = w.notes || "";
  $("edit-modal").hidden = false;
  $("edit-minutes").focus();
}

function closeEdit() { $("edit-modal").hidden = true; state.editing = null; }
$("edit-cancel").addEventListener("click", closeEdit);
$("edit-modal").addEventListener("click", (event) => { if (event.target === $("edit-modal")) closeEdit(); });
document.addEventListener("keydown", (event) => {
  if (event.key === "Escape") { closeEdit(); $("notifications").hidden = true; }
});
$("edit-form").addEventListener("submit", (event) => {
  event.preventDefault();
  run(async () => {
    await api("PUT", "/api/workouts/" + state.editing, formBody("edit-"));
    closeEdit();
    await loadWorkouts();
  }, "Workout updated");
});

// ---------------------------------------------------------------- feed

async function loadFeed() {
  const posts = await api("GET", "/api/feed?scope=" + state.feedScope);
  const empty = state.feedScope === "me" ? "You have not posted yet." : "Nothing here yet. Log a workout or add some friends.";
  fill("feed", posts, drawPost, empty);
}

$("feed-scope").addEventListener("click", (event) => {
  const b = event.target.closest("[data-scope]");
  if (!b) return;
  state.feedScope = b.dataset.scope;
  $("feed-scope").querySelectorAll("button").forEach((x) => x.setAttribute("aria-pressed", String(x === b)));
  run(loadFeed);
});

$("post-form").addEventListener("submit", (event) => {
  event.preventDefault();
  run(async () => {
    await api("POST", "/api/posts", { content: $("post-text").value });
    $("post-form").reset();
    await loadFeed();
  }, "Posted");
});

function drawPost(p) {
  const author = p.mine ? "You" : nameOf(p.authorName, p.authorEmail);
  const head = el("div", { cls: "post-head" }, [
    avatar(nameOf(p.authorName, p.authorEmail)),
    el("div", { cls: "grow" }, [el("b", { text: author }), el("div", { cls: "meta", text: ago(p.createdAt) })]),
    p.mine ? button("Delete", () => run(async () => { await api("DELETE", "/api/posts/" + p.id); await loadFeed(); }, "Post deleted"), "small danger") : null,
  ]);
  const parts = [head, el("div", { cls: "post-body", text: p.content })];
  if (p.workout) {
    const w = p.workout;
    const chip = el("div", { cls: "workout-chip" }, [
      el("span", {}, [el("b", { text: w.type })]),
      el("span", { text: "⏱ " + w.durationMinutes + " min" }),
      el("span", { text: "🔥 " + num(w.calories) + " kcal" }),
      el("span", { text: "📅 " + fmtDate(w.date) }),
    ]);
    if (w.notes) chip.appendChild(el("span", { text: "“" + w.notes + "”" }));
    parts.push(chip);
  }
  const actions = el("div", { cls: "actions" });
  if (!p.mine) {
    const kudos = button("👏 " + (p.likedByMe ? "Kudos given" : "Give kudos") + " · " + p.likeCount, () => run(async () => {
      await api(p.likedByMe ? "DELETE" : "POST", "/api/posts/" + p.id + "/kudos");
      await loadFeed();
    }), "small kudos-btn");
    kudos.setAttribute("aria-pressed", String(p.likedByMe));
    actions.appendChild(kudos);
  } else {
    actions.appendChild(el("span", { cls: "pill", text: "👏 " + p.likeCount + " kudos" }));
  }
  parts.push(actions);
  if (p.kudosBy.length) {
    const names = p.kudosBy.slice(0, 3).join(", ") + (p.kudosBy.length > 3 ? " and " + (p.kudosBy.length - 3) + " more" : "");
    parts.push(el("div", { cls: "kudos-by", text: "Kudos from " + names }));
  }
  const comments = el("div", { cls: "comments" });
  p.comments.forEach((c) => comments.appendChild(el("div", { cls: "comment row" }, [
    el("div", { cls: "grow" }, [
      el("span", { cls: "who", text: (c.mine ? "You" : nameOf(c.authorName, c.authorEmail)) + " " }),
      el("span", { text: c.content }),
      el("div", { cls: "meta", text: ago(c.createdAt) }),
    ]),
    c.canDelete ? button("✕", () => run(async () => { await api("DELETE", "/api/comments/" + c.id); await loadFeed(); }), "link") : null,
  ])));
  const input = el("input", { attrs: { type: "text", maxlength: "500", placeholder: "Write a comment…", "aria-label": "Comment", required: "" } });
  const form = el("form", { cls: "comment-form" }, [input, el("button", { text: "Send", attrs: { type: "submit" } })]);
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    run(async () => { await api("POST", "/api/posts/" + p.id + "/comments", { content: input.value }); await loadFeed(); });
  });
  comments.appendChild(form);
  parts.push(comments);
  return el("article", { cls: "post" }, parts);
}

// ---------------------------------------------------------------- friends

async function loadFriends() {
  const [requests, sent, friends] = await Promise.all([
    api("GET", "/api/friends/requests"), api("GET", "/api/friends/requests/sent"), api("GET", "/api/friends"),
  ]);
  fill("requests", requests, (r) => personRow(r.fromName, r.fromEmail, [
    button("Accept", () => answer(r.id, "accept"), "small primary"),
    button("Decline", () => answer(r.id, "decline")),
  ]), "No requests right now.");
  fill("sent", sent, (s) => personRow(s.toName, s.toEmail, [
    button("Cancel", () => run(async () => { await api("DELETE", "/api/friends/requests/" + s.id); await loadFriends(); }, "Request cancelled")),
  ]), "None waiting.");
  $("friend-count").textContent = friends.length;
  fill("friends", friends, (f) => {
    let confirming = false;
    const remove = button("Remove", () => {
      if (!confirming) { confirming = true; remove.textContent = "Really remove?"; remove.classList.add("danger"); return; }
      run(async () => { await api("DELETE", "/api/friends/" + f.userId); await loadFriends(); }, "Friend removed");
    });
    return personRow(f.displayName, f.email, [remove]);
  }, "No friends yet. Search for people on the left.");
}

function personRow(name, email, actions) {
  return el("li", { cls: "row" }, [
    avatar(nameOf(name, email)),
    el("div", { cls: "grow" }, [el("div", { text: nameOf(name, email) }), name ? el("div", { cls: "meta", text: email }) : null]),
    el("div", { cls: "actions" }, actions),
  ]);
}

function answer(id, path) {
  run(async () => {
    await api("POST", "/api/friends/requests/" + id + "/" + path);
    await loadFriends();
  }, path === "accept" ? "You are now friends" : "Request declined");
}

async function sendRequest(email) {
  const result = await api("POST", "/api/friends/requests", { email });
  toast(result.status === "ACCEPTED" ? "They had already asked you, so you are now friends!" : "Friend request sent");
  await loadFriends();
}

$("friend-form").addEventListener("submit", (event) => {
  event.preventDefault();
  run(async () => { await sendRequest($("friend-email").value); $("friend-form").reset(); });
});

async function search() {
  const people = await api("GET", "/api/users/search?q=" + encodeURIComponent($("search-text").value));
  fill("search-results", people, (p) => {
    const actions = [];
    if (p.relation === "NONE") actions.push(button("Add friend", () => run(async () => { await sendRequest(p.email); await search(); }), "small primary"));
    if (p.relation === "SENT") actions.push(el("span", { cls: "pill", text: "Request sent" }));
    if (p.relation === "RECEIVED") actions.push(button("Accept", () => run(async () => { await api("POST", "/api/friends/requests/" + p.requestId + "/accept"); await loadFriends(); await search(); }, "You are now friends"), "small primary"));
    if (p.relation === "FRIEND") actions.push(el("span", { cls: "pill good", text: "✓ Friends" }));
    return personRow(p.displayName, p.email, actions);
  }, "Nobody found.");
}

$("search-form").addEventListener("submit", (event) => { event.preventDefault(); run(search); });

// ---------------------------------------------------------------- goals

const GOAL_TYPES = [
  { key: "minutes", type: "WEEKLY_MINUTES", label: "Active minutes", unit: "min", hint: "150 min is a common weekly target", max: 10080 },
  { key: "workouts", type: "WEEKLY_WORKOUTS", label: "Workouts", unit: "workouts", hint: "How many sessions per week?", max: 50 },
  { key: "calories", type: "WEEKLY_CALORIES", label: "Calories burned", unit: "kcal", hint: "Total calories from workouts", max: 50000 },
];

async function loadGoals() {
  const [goals, history] = await Promise.all([api("GET", "/api/goals"), api("GET", "/api/goals/history?weeks=8")]);
  if (goals.length) $("week-range").textContent = "Week of " + fmtDate(goals[0].weekStart) + " – " + fmtDate(goals[0].weekEnd);
  else $("week-range").textContent = "Weeks run Monday to Sunday.";
  GOAL_TYPES.forEach((kind) => drawGoalCard(kind, goals.find((g) => g.type === kind.type)));
  const box = $("goal-history");
  box.replaceChildren();
  if (!history.length) { box.appendChild(el("p", { cls: "empty", text: "Set a goal to start building a history." })); return; }
  history.forEach((h) => {
    const hits = h.weeks.filter((w) => w.hit).length;
    const withTarget = h.weeks.filter((w) => w.target !== null).length;
    box.appendChild(el("h3", { text: h.label + " · goal hit in " + hits + " of " + withTarget + " weeks" }));
    const chart = el("div", { cls: "chart-wrap" });
    box.appendChild(chart);
    barChart(chart, h.weeks.map((w) => ({
      label: shortDate(w.weekStart), value: w.done, target: w.target,
      cls: w.target === null ? "dim" : w.hit ? "hit" : "miss",
      tip: "Week of " + shortDate(w.weekStart) + ": " + num(w.done) + " " + h.unit + (w.target !== null ? " / goal " + num(w.target) + (w.hit ? " ✓" : "") : " (no goal)"),
    })), { height: 160, labelEvery: 1, valueLabels: true });
    box.appendChild(el("p", { cls: "meta", text: "Teal bar: goal hit · Gray bar: missed · Pale bar: no goal that week · Dashed line: target" }));
  });
}

function drawGoalCard(kind, goal) {
  const card = $("goal-card-" + kind.key);
  card.replaceChildren(el("h2", { text: kind.label }));
  const input = el("input", { attrs: { type: "number", min: "1", max: String(kind.max), required: "", "aria-label": kind.label + " target", placeholder: "Target (" + kind.unit + ")" } });
  if (goal) {
    card.appendChild(goalSummary(goal, true));
    if (goal.completed) card.appendChild(el("p", { cls: "success", text: "🎉 Goal reached this week!" }));
    else card.appendChild(el("p", { cls: "meta", text: num(goal.target - goal.done) + " " + kind.unit + " to go" }));
    if (goal.streakWeeks > 0) card.appendChild(el("p", { cls: "meta", text: "🔥 " + goal.streakWeeks + " week streak" }));
    input.value = goal.target;
  } else {
    card.appendChild(el("p", { cls: "empty", text: "Not tracking yet. " + kind.hint + "." }));
  }
  const form = el("form", { cls: "inline-form" }, [input, el("button", { text: goal ? "Update" : "Set goal", cls: "small primary", attrs: { type: "submit" } })]);
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    run(async () => { await api("PUT", "/api/goals/" + kind.key, { target: Number(input.value) }); await loadGoals(); }, kind.label + " goal saved");
  });
  card.appendChild(el("h3", { text: goal ? "Change target" : "Weekly target" }));
  card.appendChild(form);
  if (goal) card.appendChild(button("Stop tracking", () => run(async () => { await api("DELETE", "/api/goals/" + kind.key); await loadGoals(); }, "Goal removed"), "link"));
}

// ---------------------------------------------------------------- analytics

$("range").addEventListener("click", (event) => {
  const b = event.target.closest("[data-days]");
  if (!b) return;
  state.days = Number(b.dataset.days);
  $("range").querySelectorAll("button").forEach((x) => x.setAttribute("aria-pressed", String(x === b)));
  run(loadAnalytics);
});

const CATEGORY_NAMES = { CARDIO: "Cardio", STRENGTH: "Strength", FLEXIBILITY: "Flexibility", SPORT: "Sport", MIND_BODY: "Mind & body" };
const WEEKDAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

async function loadAnalytics() {
  const a = await api("GET", "/api/analytics?days=" + state.days);
  $("analytics-tiles").replaceChildren(
    tile("Workouts", num(a.totalWorkouts), "", change(a.totalWorkouts, a.previous.workouts)),
    tile("Active minutes", num(a.totalMinutes), "min", change(a.totalMinutes, a.previous.minutes)),
    tile("Calories", num(a.totalCalories), "kcal", change(a.totalCalories, a.previous.calories)),
    tile("Active days", num(a.activeDays), "/ " + a.days),
    tile("Avg workout", num(a.avgMinutesPerWorkout), "min"),
  );

  // Daily series; a year is grouped into weeks so the bars stay readable.
  let points = a.daily.map((d) => ({ label: shortDate(d.date), value: d.minutes, tip: fmtDate(d.date) + ": " + d.minutes + " min, " + d.workouts + " workouts, " + num(d.calories) + " kcal", date: d.date, d }));
  let unit = "day";
  if (a.days > 90) {
    unit = "week";
    const weeks = [];
    for (let i = 0; i < a.daily.length; i += 7) {
      const chunk = a.daily.slice(i, i + 7);
      const sum = (k) => chunk.reduce((s, d) => s + d[k], 0);
      weeks.push({ label: shortDate(chunk[0].date), value: sum("minutes"), tip: "Week of " + shortDate(chunk[0].date) + ": " + sum("minutes") + " min, " + sum("workouts") + " workouts", d: { date: chunk[0].date, minutes: sum("minutes"), workouts: sum("workouts"), calories: sum("calories") } });
    }
    points = weeks;
  }
  $("series-title").textContent = "Active minutes per " + unit;
  barChart($("series-chart"), points, { height: 220, labelEvery: Math.ceil(points.length / 8) });
  const table = el("table", {}, [el("tr", {}, ["Date", "Minutes", "Workouts", "Calories"].map((h) => el("th", h)))]);
  points.filter((p) => p.d.workouts).forEach((p) => table.appendChild(el("tr", {}, [p.label, p.d.minutes, p.d.workouts, num(p.d.calories)].map((v) => el("td", String(v))))));
  $("series-table").replaceChildren(table);

  hbars($("by-type"), a.types.map((t) => ({ name: t.type, value: t.minutes, label: num(t.minutes) + " min", title: t.workouts + " workouts" })), "No workouts in this period.");
  hbars($("by-category"), Object.entries(a.minutesByCategory).map(([k, v]) => ({ name: CATEGORY_NAMES[k] || k, value: v, label: num(v) + " min" })), "No workouts in this period.");
  barChart($("weekday-chart"), a.minutesByWeekday.map((m, i) => ({ label: WEEKDAYS[i], value: m, tip: WEEKDAYS[i] + ": " + num(m) + " min" })), { height: 170, labelEvery: 1, valueLabels: true });

  const records = [
    ["Longest workout", a.longest ? a.longest.type + ", " + a.longest.minutes + " min on " + fmtDate(a.longest.date) : "–"],
    ["Current streak", a.streaks.current + " active days in a row"],
    ["Best streak ever", a.streaks.longest + " days"],
    ["All time", num(a.allTime.workouts) + " workouts, " + num(a.allTime.minutes) + " min"],
    ["Friends", num(a.social.friends)],
    ["Posts shared", num(a.social.posts)],
    ["Kudos received / given", num(a.social.kudosReceived) + " / " + num(a.social.kudosGiven)],
  ];
  fill("records", records, ([k, v]) => el("li", { cls: "row" }, [el("span", { cls: "meta", text: k }), el("b", { text: v })]));
}

function hbars(list, rows, emptyText) {
  const max = Math.max(1, ...rows.map((r) => r.value));
  fill(list, rows, (r) => {
    const fillBar = el("div", { cls: "fill" });
    fillBar.style.width = Math.max(1, (r.value / max) * 100) + "%";
    return el("li", { attrs: r.title ? { title: r.title } : {} }, [
      el("span", { cls: "name", text: r.name }), el("div", { cls: "track" }, [fillBar]), el("span", { cls: "num", text: r.label }),
    ]);
  }, emptyText);
}

/** A single-series bar chart in SVG with a hover tooltip. points: {label, value, tip, cls, target}. */
function barChart(container, points, opts) {
  container.replaceChildren();
  const width = Math.max(320, Math.round(container.clientWidth || 600));
  const height = opts.height || 200;
  const pad = { top: opts.valueLabels ? 18 : 10, right: 8, bottom: 22, left: 40 };
  const innerW = width - pad.left - pad.right;
  const innerH = height - pad.top - pad.bottom;
  const max = Math.max(1, ...points.map((p) => Math.max(p.value, p.target || 0)));
  const nice = niceMax(max);
  const chart = svg("svg", { viewBox: "0 0 " + width + " " + height, class: "chart", role: "img", "aria-label": "Bar chart" });
  for (let i = 0; i <= 4; i++) {
    const y = pad.top + innerH - (innerH * i) / 4;
    chart.appendChild(svg("line", { x1: pad.left, x2: width - pad.right, y1: y, y2: y, class: i === 0 ? "axis-line" : "grid-line" }));
    chart.appendChild(svg("text", { x: pad.left - 6, y: y + 4, "text-anchor": "end" }, num(Math.round((nice * i) / 4))));
  }
  const slot = innerW / Math.max(1, points.length);
  const barW = Math.max(2, Math.min(48, slot - 2));
  const tooltip = el("div", { cls: "tooltip", attrs: { hidden: "" } });
  points.forEach((p, i) => {
    const x = pad.left + i * slot + (slot - barW) / 2;
    const h = (p.value / nice) * innerH;
    const y = pad.top + innerH - h;
    let mark = null;
    if (p.value > 0) {
      const r = Math.min(4, barW / 2, h);
      const d = "M" + x + "," + (pad.top + innerH) + "V" + (y + r) + "Q" + x + "," + y + " " + (x + r) + "," + y
        + "H" + (x + barW - r) + "Q" + (x + barW) + "," + y + " " + (x + barW) + "," + (y + r) + "V" + (pad.top + innerH) + "Z";
      mark = chart.appendChild(svg("path", { d, class: "mark " + (p.cls || "") }));
      if (opts.valueLabels) chart.appendChild(svg("text", { x: x + barW / 2, y: y - 4, "text-anchor": "middle", class: "value-label" }, num(p.value)));
    }
    if (p.target) {
      const ty = pad.top + innerH - (p.target / nice) * innerH;
      chart.appendChild(svg("line", { x1: x - 2, x2: x + barW + 2, y1: ty, y2: ty, class: "target" }));
    }
    if (i % (opts.labelEvery || 1) === 0) {
      chart.appendChild(svg("text", { x: x + barW / 2, y: height - 6, "text-anchor": "middle" }, p.label));
    }
    const hit = svg("rect", { x: pad.left + i * slot, y: pad.top, width: slot, height: innerH, class: "hit-area" });
    hit.addEventListener("mouseenter", () => {
      tooltip.textContent = p.tip;
      tooltip.hidden = false;
      if (mark) mark.classList.add("hover");
      const box = container.getBoundingClientRect();
      tooltip.style.left = Math.min(box.width - 60, Math.max(60, ((x + barW / 2) / width) * box.width)) + "px";
      tooltip.style.top = (Math.max(pad.top, y) / height) * box.height + "px";
    });
    hit.addEventListener("mouseleave", () => { tooltip.hidden = true; if (mark) mark.classList.remove("hover"); });
    chart.appendChild(hit);
  });
  container.append(chart, tooltip);
}

function niceMax(value) {
  const exp = Math.pow(10, Math.floor(Math.log10(value)));
  const steps = [1, 2, 2.5, 5, 10];
  const step = steps.find((s) => s * exp >= value) || 10;
  return step * exp;
}

// ---------------------------------------------------------------- notifications

async function refreshBadge() {
  try {
    const { count } = await api("GET", "/api/notifications/unread-count");
    $("badge").textContent = count > 99 ? "99+" : String(count);
    $("badge").hidden = count === 0;
  } catch (e) {
    // The badge is a nicety; the next poll tries again.
  }
}

$("bell").addEventListener("click", () => run(async () => {
  const box = $("notifications");
  const opening = box.hidden;
  box.hidden = !opening;
  $("bell").setAttribute("aria-expanded", String(opening));
  if (!opening) return;
  const notes = await api("GET", "/api/notifications");
  fill("notification-list", notes, (n) => el("div", {
    cls: "note" + (n.read ? "" : " unread"),
    on: { click: () => { box.hidden = true; if (n.link) show(n.link); } },
  }, [el("div", { text: n.message }), el("div", { cls: "meta", text: ago(n.createdAt) })]), "No notifications yet.");
  if (notes.some((n) => !n.read)) {
    await api("POST", "/api/notifications/read");
    refreshBadge();
  }
}));

document.addEventListener("click", (event) => {
  if (!event.target.closest(".bar-actions")) $("notifications").hidden = true;
});

// ---------------------------------------------------------------- start

run(async () => {
  await Promise.all([loadProfile(), loadTypes()]);
  show(location.hash.slice(1) || "home");
  refreshBadge();
  setInterval(refreshBadge, 30000);
});
