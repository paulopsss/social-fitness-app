package com.fitly.app.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End to end tests for the features added on top of the MVP: secure login, friend
 * management, kudos, comments, multi-type weekly goals and the analytics dashboard.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FeatureIntegrationTest {

    private static final String TODAY = LocalDate.now().toString();
    private static final String PASSWORD = "secret123";
    private static final String ID_PATTERN = ".*?\"id\":(\\d+).*";

    @Autowired
    private MockMvc mvc;

    private MockHttpSession register(String email, String name) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/register").param("email", email).param("password", PASSWORD)
                .param("displayName", name).session(session)).andExpect(redirectedUrl("/Main_page.html"));
        return session;
    }

    private ResultActions json(MockHttpServletRequestBuilder request, MockHttpSession session, String body)
            throws Exception {
        return mvc.perform(request.session(session).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private String firstId(String json) {
        return json.replaceFirst("(?s)" + ID_PATTERN, "$1");
    }

    private void logWorkout(MockHttpSession s, String type, int minutes, int calories) throws Exception {
        json(post("/api/workouts"), s, "{\"type\":\"" + type + "\",\"durationMinutes\":" + minutes
                + ",\"calories\":" + calories + ",\"date\":\"" + TODAY + "\"}").andExpect(status().isCreated());
    }

    private void befriend(MockHttpSession a, String bEmail, MockHttpSession b) throws Exception {
        json(post("/api/friends/requests"), a, "{\"email\":\"" + bEmail + "\"}").andExpect(status().isCreated());
        String id = firstId(body(mvc.perform(get("/api/friends/requests").session(b))));
        mvc.perform(post("/api/friends/requests/" + id + "/accept").session(b)).andExpect(status().isOk());
    }

    // ---- create account and secure login -------------------------------

    @Test
    void registrationRejectsWeakPasswordsAndBadEmailsAndKeepsTheName() throws Exception {
        mvc.perform(post("/register").param("email", "weak@example.com").param("password", "short"))
                .andExpect(redirectedUrl("/Register_page.html?error=password"));
        mvc.perform(post("/register").param("email", "nope").param("password", PASSWORD))
                .andExpect(redirectedUrl("/Register_page.html?error=email"));
        MockHttpSession s = register("Named@Example.com", "Nina");
        mvc.perform(get("/api/profile").session(s)).andExpect(jsonPath("$.displayName").value("Nina"))
                .andExpect(jsonPath("$.email").value("named@example.com"));
    }

    @Test
    void loginChangesTheSessionIdToStopSessionFixation() throws Exception {
        register("fixation@example.com", "Fix");
        MockHttpSession planted = new MockHttpSession();
        String before = planted.getId();
        mvc.perform(post("/login").param("email", "fixation@example.com").param("password", PASSWORD)
                .session(planted)).andExpect(redirectedUrl("/Main_page.html"));
        assertNotEquals(before, planted.getId());
    }

    @Test
    void fiveWrongPasswordsLockTheAccountEvenForTheRightPassword() throws Exception {
        register("locked@example.com", "Lock");
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/login").param("email", "locked@example.com").param("password", "wrong-" + i))
                    .andExpect(redirectedUrl("/Login_page.html?error=1"));
        }
        mvc.perform(post("/login").param("email", "locked@example.com").param("password", PASSWORD))
                .andExpect(redirectedUrl("/Login_page.html?error=locked&minutes=15"));
    }

    @Test
    void loggedInUsersSkipTheLoginPageAndResponsesCarrySecurityHeaders() throws Exception {
        MockHttpSession s = register("skip@example.com", "Skip");
        mvc.perform(get("/Login_page.html").session(s)).andExpect(redirectedUrl("/Main_page.html"));
        mvc.perform(get("/api/profile").session(s))
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")))
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }

    @Test
    void pagesAreRevalidatedSoCachedCopiesCannotSkipTheLoginRedirects() throws Exception {
        mvc.perform(get("/Login_page.html")).andExpect(header().string("Cache-Control", "no-cache"));
        mvc.perform(get("/Register_page.html")).andExpect(header().string("Cache-Control", "no-cache"));
        mvc.perform(get("/")).andExpect(header().string("Cache-Control", "no-cache"));
        mvc.perform(get("/app.js")).andExpect(header().doesNotExist("Cache-Control"));
    }

    @Test
    void passwordCanBeChanged() throws Exception {
        MockHttpSession s = register("pw@example.com", "Pw");
        json(put("/api/account/password"), s, "{\"currentPassword\":\"bad\",\"newPassword\":\"another99\"}")
                .andExpect(status().isBadRequest());
        json(put("/api/account/password"), s, "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"another99\"}")
                .andExpect(status().isNoContent());
        mvc.perform(post("/login").param("email", "pw@example.com").param("password", "another99"))
                .andExpect(redirectedUrl("/Main_page.html"));
    }

    // ---- add friends ----------------------------------------------------

    @Test
    void friendsCanBeFoundSentCancelledAndRemoved() throws Exception {
        MockHttpSession amy = register("amy@example.com", "Amy Search");
        MockHttpSession bob = register("bob@example.com", "Bob Search");

        mvc.perform(get("/api/users/search").param("q", "bob search").session(amy))
                .andExpect(jsonPath("$[0].email").value("bob@example.com"))
                .andExpect(jsonPath("$[0].relation").value("NONE"));
        json(post("/api/friends/requests"), amy, "{\"email\":\"bob@example.com\"}");
        String sentId = firstId(body(mvc.perform(get("/api/friends/requests/sent").session(amy))
                .andExpect(jsonPath("$[0].toEmail").value("bob@example.com"))));
        mvc.perform(get("/api/users/search").param("q", "bob@ex").session(amy))
                .andExpect(jsonPath("$[0].relation").value("SENT"));
        mvc.perform(get("/api/notifications").session(bob))
                .andExpect(jsonPath("$[*].message", hasItem("Amy Search sent you a friend request")));

        mvc.perform(delete("/api/friends/requests/" + sentId).session(amy)).andExpect(status().isNoContent());
        mvc.perform(get("/api/friends/requests").session(bob)).andExpect(jsonPath("$", hasSize(0)));

        befriend(amy, "bob@example.com", bob);
        String bobId = body(mvc.perform(get("/api/friends").session(amy))).replaceFirst("(?s).*?\"userId\":(\\d+).*", "$1");
        mvc.perform(delete("/api/friends/" + bobId).session(amy)).andExpect(status().isNoContent());
        mvc.perform(get("/api/friends").session(bob)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void aDeclinedRequestCanBeSentAgainAndAskingBackAccepts() throws Exception {
        MockHttpSession cat = register("cat@example.com", "Cat");
        MockHttpSession dan = register("dan@example.com", "Dan");
        json(post("/api/friends/requests"), cat, "{\"email\":\"dan@example.com\"}");
        String id = firstId(body(mvc.perform(get("/api/friends/requests").session(dan))));
        mvc.perform(post("/api/friends/requests/" + id + "/decline").session(dan)).andExpect(status().isOk());

        json(post("/api/friends/requests"), cat, "{\"email\":\"dan@example.com\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("SENT"));
        json(post("/api/friends/requests"), dan, "{\"email\":\"cat@example.com\"}")
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        mvc.perform(get("/api/friends").session(cat)).andExpect(jsonPath("$[*].email", hasItem("dan@example.com")));
    }

    // ---- feed, kudos, comments -------------------------------------------

    @Test
    void kudosNotifyTheAuthorAndCannotBeGivenToYourself() throws Exception {
        MockHttpSession eve = register("eve@example.com", "Eve");
        MockHttpSession fay = register("fay@example.com", "Fay");
        befriend(eve, "fay@example.com", fay);
        logWorkout(fay, "Running", 30, 250);
        String postId = firstId(body(mvc.perform(get("/api/feed").session(eve))
                .andExpect(jsonPath("$[0].workout.type").value("Running"))));

        mvc.perform(post("/api/posts/" + postId + "/kudos").session(fay)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/posts/" + postId + "/kudos").session(eve)).andExpect(jsonPath("$.changed").value(true));
        mvc.perform(get("/api/feed").session(fay)).andExpect(jsonPath("$[0].kudosBy[0]").value("Eve"))
                .andExpect(jsonPath("$[0].likeCount").value(1));
        mvc.perform(get("/api/notifications").session(fay))
                .andExpect(jsonPath("$[0].message", containsString("Eve gave you kudos")));
        mvc.perform(get("/api/notifications/unread-count").session(fay)).andExpect(jsonPath("$.count").value(3));
        mvc.perform(post("/api/notifications/read").session(fay)).andExpect(status().isNoContent());
        mvc.perform(get("/api/notifications/unread-count").session(fay)).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void postsAndCommentsCanBeWrittenAndDeleted() throws Exception {
        MockHttpSession gus = register("gus@example.com", "Gus");
        MockHttpSession hal = register("hal@example.com", "Hal");
        befriend(gus, "hal@example.com", hal);

        String postId = firstId(body(json(post("/api/posts"), gus, "{\"content\":\"Rest day!\"}")
                .andExpect(status().isCreated())));
        json(post("/api/posts"), gus, "{\"content\":\"   \"}").andExpect(status().isBadRequest());
        String commentId = firstId(body(json(post("/api/posts/" + postId + "/comments"), hal,
                "{\"content\":\"Enjoy it\"}").andExpect(status().isCreated())));
        mvc.perform(get("/api/feed").param("scope", "friends").session(hal))
                .andExpect(jsonPath("$[0].comments[0].content").value("Enjoy it"))
                .andExpect(jsonPath("$[0].comments[0].mine").value(true));
        mvc.perform(get("/api/feed").param("scope", "me").session(hal)).andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(delete("/api/comments/" + commentId).session(gus)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/posts/" + postId).session(hal)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/posts/" + postId).session(gus)).andExpect(status().isNoContent());
        mvc.perform(get("/api/feed").session(gus)).andExpect(jsonPath("$", hasSize(0)));
    }

    // ---- weekly goals ----------------------------------------------------

    @Test
    void goalsOfEveryTypeTrackProgressAndNotifyWhenReached() throws Exception {
        MockHttpSession ivy = register("ivy@example.com", "Ivy");
        json(put("/api/goals/workouts"), ivy, "{\"target\":2}").andExpect(jsonPath("$.done").value(0));
        json(put("/api/goals/calories"), ivy, "{\"target\":500}").andExpect(status().isOk());
        json(put("/api/goals/workouts"), ivy, "{\"target\":0}").andExpect(status().isBadRequest());
        json(put("/api/goals/nonsense"), ivy, "{\"target\":3}").andExpect(status().isBadRequest());

        logWorkout(ivy, "Yoga", 20, 100);
        logWorkout(ivy, "Running", 30, 300);
        mvc.perform(get("/api/goals").session(ivy)).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].type").value("WEEKLY_WORKOUTS"))
                .andExpect(jsonPath("$[0].completed").value(true))
                .andExpect(jsonPath("$[0].streakWeeks").value(1))
                .andExpect(jsonPath("$[1].done").value(400))
                .andExpect(jsonPath("$[1].percent").value(80));
        mvc.perform(get("/api/notifications").session(ivy))
                .andExpect(jsonPath("$[*].message", hasItem(containsString("Goal reached! 2 / 2 workouts"))));
        mvc.perform(get("/api/goals/history").param("weeks", "4").session(ivy))
                .andExpect(jsonPath("$[0].weeks", hasSize(4)))
                .andExpect(jsonPath("$[0].weeks[3].hit").value(true));

        mvc.perform(delete("/api/goals/calories").session(ivy)).andExpect(status().isNoContent());
        mvc.perform(get("/api/goals").session(ivy)).andExpect(jsonPath("$[*].type", not(hasItem("WEEKLY_CALORIES"))));
    }

    // ---- analytics dashboard --------------------------------------------

    @Test
    void dashboardHasSeriesBreakdownsStreaksAndSocialNumbers() throws Exception {
        MockHttpSession jo = register("jo@example.com", "Jo");
        logWorkout(jo, "Running", 30, 300);
        logWorkout(jo, "Yoga", 45, 150);

        mvc.perform(get("/api/analytics").param("days", "7").session(jo)).andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(7))
                .andExpect(jsonPath("$.daily", hasSize(7)))
                .andExpect(jsonPath("$.daily[6].minutes").value(75))
                .andExpect(jsonPath("$.types[0].type").value("Yoga"))
                .andExpect(jsonPath("$.minutesByCategory.CARDIO").value(30))
                .andExpect(jsonPath("$.avgMinutesPerWorkout").value(38))
                .andExpect(jsonPath("$.longest.minutes").value(45))
                .andExpect(jsonPath("$.streaks.current").value(1))
                .andExpect(jsonPath("$.social.posts").value(2))
                .andExpect(jsonPath("$.minutesByWeekday", hasSize(7)));
        mvc.perform(get("/api/analytics").param("days", "3").session(jo)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/friends/leaderboard").session(jo))
                .andExpect(jsonPath("$[0].me").value(true)).andExpect(jsonPath("$[0].minutes").value(75));
    }
}
