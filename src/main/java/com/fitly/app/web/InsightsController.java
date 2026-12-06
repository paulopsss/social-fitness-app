package com.fitly.app.web;

import com.fitly.app.service.AnalyticsDashboardService;
import com.fitly.app.service.AnalyticsDashboardService.Dashboard;
import com.fitly.app.service.NotificationService;
import com.fitly.app.service.NotificationService.NotificationView;
import com.fitly.app.service.ProfileService;
import com.fitly.app.service.ProfileService.ProfileView;
import com.fitly.app.service.WeeklyGoalService;
import com.fitly.app.service.WeeklyGoalService.GoalProgress;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** HTTP for the profile, the weekly minutes goal, the analytics dashboard and notifications. */
@RestController
@RequestMapping("/api")
public class InsightsController {

    /** The JSON for a new weekly goal. */
    public record GoalRequest(Integer targetMinutes) {
    }

    /** The JSON for a profile change. */
    public record ProfileRequest(String displayName, String bio) {
    }

    private final WeeklyGoalService goals;
    private final AnalyticsDashboardService analytics;
    private final ProfileService profiles;
    private final NotificationService notifications;

    public InsightsController(WeeklyGoalService goals, AnalyticsDashboardService analytics, ProfileService profiles,
                              NotificationService notifications) {
        this.goals = goals;
        this.analytics = analytics;
        this.profiles = profiles;
        this.notifications = notifications;
    }

    /** Progress toward this week's minutes goal, or an empty object when no goal is set. */
    @GetMapping("/goal")
    public Object goal(HttpSession session) {
        return goals.current(CurrentUser.email(session), LocalDate.now())
                .<Object>map(progress -> progress).orElse(Map.of());
    }

    /** Sets the weekly goal in minutes. */
    @PutMapping("/goal")
    public GoalProgress setGoal(@RequestBody GoalRequest body, HttpSession session) {
        if (body.targetMinutes() == null) {
            throw new IllegalArgumentException("targetMinutes is required");
        }
        return goals.setWeeklyMinutes(CurrentUser.email(session), body.targetMinutes(), LocalDate.now());
    }

    /** The analytics dashboard for the last `days` days (default 30). */
    @GetMapping("/analytics")
    public Dashboard analytics(@RequestParam(defaultValue = "30") int days, HttpSession session) {
        return analytics.dashboard(CurrentUser.email(session), days, LocalDate.now());
    }

    /** The user's profile. */
    @GetMapping("/profile")
    public ProfileView profile(HttpSession session) {
        return profiles.get(CurrentUser.email(session));
    }

    /** Changes the display name and bio. */
    @PutMapping("/profile")
    public ProfileView updateProfile(@RequestBody ProfileRequest body, HttpSession session) {
        return profiles.update(CurrentUser.email(session), body.displayName(), body.bio());
    }

    /** The newest notifications, newest first. */
    @GetMapping("/notifications")
    public List<NotificationView> notifications(HttpSession session) {
        return notifications.list(CurrentUser.email(session));
    }

    /** How many notifications are unread, for the badge on the bell. */
    @GetMapping("/notifications/unread-count")
    public Map<String, Long> unreadCount(HttpSession session) {
        return Map.of("count", notifications.unreadCount(CurrentUser.email(session)));
    }

    /** Marks all notifications as read. */
    @PostMapping("/notifications/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(HttpSession session) {
        notifications.markAllRead(CurrentUser.email(session));
    }
}
