package com.fitly.app.web;

import com.fitly.app.service.AnalyticsDashboardService;
import com.fitly.app.service.AnalyticsDashboardService.LeaderRow;
import com.fitly.app.service.FeedService;
import com.fitly.app.service.FeedService.CommentView;
import com.fitly.app.service.FeedService.FeedItem;
import com.fitly.app.service.FeedService.Scope;
import com.fitly.app.service.FriendService;
import com.fitly.app.service.FriendService.FriendView;
import com.fitly.app.service.FriendService.PersonView;
import com.fitly.app.service.FriendService.RequestView;
import com.fitly.app.service.FriendService.SentView;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** HTTP for friends, the activity feed, kudos and comments. */
@RestController
@RequestMapping("/api")
public class SocialController {

    /** The JSON for a friend request: the email of the person to add. */
    public record FriendRequest(String email) {
    }

    /** The JSON for a new post or comment. */
    public record TextBody(String content) {
    }

    private final FriendService friends;
    private final FeedService feed;
    private final AnalyticsDashboardService dashboard;

    public SocialController(FriendService friends, FeedService feed, AnalyticsDashboardService dashboard) {
        this.friends = friends;
        this.feed = feed;
        this.dashboard = dashboard;
    }

    /** The user's friends. */
    @GetMapping("/friends")
    public List<FriendView> friends(HttpSession session) {
        return friends.friends(CurrentUser.email(session));
    }

    /** Ends a friendship. */
    @DeleteMapping("/friends/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFriend(@PathVariable Long userId, HttpSession session) {
        friends.removeFriend(CurrentUser.email(session), userId);
    }

    /** Me and my friends ranked by minutes this week. */
    @GetMapping("/friends/leaderboard")
    public List<LeaderRow> leaderboard(HttpSession session) {
        return dashboard.leaderboard(CurrentUser.email(session), LocalDate.now());
    }

    /** Finds people to add by name or email. */
    @GetMapping("/users/search")
    public List<PersonView> search(@RequestParam("q") String query, HttpSession session) {
        return friends.search(CurrentUser.email(session), query);
    }

    /** Requests other people sent to the user that are waiting for an answer. */
    @GetMapping("/friends/requests")
    public List<RequestView> requests(HttpSession session) {
        return friends.pendingRequests(CurrentUser.email(session));
    }

    /** Requests the user sent that are still waiting. */
    @GetMapping("/friends/requests/sent")
    public List<SentView> sent(HttpSession session) {
        return friends.sentRequests(CurrentUser.email(session));
    }

    /** Sends a friend request to the person with this email. Says SENT, or ACCEPTED if they had asked first. */
    @PostMapping("/friends/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> sendRequest(@RequestBody FriendRequest body, HttpSession session) {
        return Map.of("status", friends.sendRequest(CurrentUser.email(session), body.email()).name());
    }

    /** Accepts a request that was sent to the user. */
    @PostMapping("/friends/requests/{id}/accept")
    public void accept(@PathVariable Long id, HttpSession session) {
        friends.respond(CurrentUser.email(session), id, true);
    }

    /** Declines a request that was sent to the user. */
    @PostMapping("/friends/requests/{id}/decline")
    public void decline(@PathVariable Long id, HttpSession session) {
        friends.respond(CurrentUser.email(session), id, false);
    }

    /** Takes back a request the user sent. */
    @DeleteMapping("/friends/requests/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable Long id, HttpSession session) {
        friends.cancelRequest(CurrentUser.email(session), id);
    }

    /** Posts newest first. scope: all (me and friends, the default), friends, or me. */
    @GetMapping("/feed")
    public List<FeedItem> feed(@RequestParam(defaultValue = "all") String scope, HttpSession session) {
        Scope chosen;
        try {
            chosen = Scope.valueOf(scope.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("scope must be all, friends or me", e);
        }
        return feed.feed(CurrentUser.email(session), chosen);
    }

    /** Shares a status update. */
    @PostMapping("/posts")
    @ResponseStatus(HttpStatus.CREATED)
    public FeedItem createPost(@RequestBody TextBody body, HttpSession session) {
        return feed.createPost(CurrentUser.email(session), body.content());
    }

    /** Deletes one of the user's posts. */
    @DeleteMapping("/posts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePost(@PathVariable Long id, HttpSession session) {
        feed.deletePost(CurrentUser.email(session), id);
    }

    /** Gives kudos to a post. The answer says whether the kudos was new. */
    @PostMapping({"/posts/{id}/kudos", "/posts/{id}/like"})
    public Map<String, Boolean> like(@PathVariable Long id, HttpSession session) {
        return Map.of("changed", feed.like(CurrentUser.email(session), id));
    }

    /** Takes back the user's kudos. */
    @DeleteMapping({"/posts/{id}/kudos", "/posts/{id}/like"})
    public Map<String, Boolean> unlike(@PathVariable Long id, HttpSession session) {
        return Map.of("changed", feed.unlike(CurrentUser.email(session), id));
    }

    /** Comments on a post. */
    @PostMapping("/posts/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentView comment(@PathVariable Long id, @RequestBody TextBody body, HttpSession session) {
        return feed.addComment(CurrentUser.email(session), id, body.content());
    }

    /** Deletes a comment. */
    @DeleteMapping("/comments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@PathVariable Long id, HttpSession session) {
        feed.deleteComment(CurrentUser.email(session), id);
    }
}
