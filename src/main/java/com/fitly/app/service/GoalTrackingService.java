package com.fitly.app.service;

import com.fitly.app.model.Workout;
import com.fitly.app.persistence.entity.GoalEntity;
import com.fitly.app.persistence.entity.GoalStatus;
import com.fitly.app.persistence.entity.GoalType;
import com.fitly.app.persistence.entity.UserEntity;
import com.fitly.app.persistence.entity.WorkoutEntity;
import com.fitly.app.persistence.repository.GoalJpaRepository;
import com.fitly.app.persistence.repository.UserJpaRepository;
import com.fitly.app.persistence.repository.WorkoutJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Weekly goal tracking for all three goal types: active minutes, number of workouts and
 * calories. A user has at most one active goal per type. Progress, history and streaks are
 * worked out from the logged workouts every time, never stored, so they cannot drift.
 */
@Service
public class GoalTrackingService {

    private static final int PERCENT = 100;
    private static final int DAYS_PER_WEEK = 7;
    private static final int STREAK_WEEKS = 52;
    private static final int MAX_HISTORY_WEEKS = 26;

    /** Display details and the allowed range for one goal type. */
    private record Kind(String label, String unit, int max) {
    }

    private static final Map<GoalType, Kind> KINDS = new EnumMap<>(Map.of(
            GoalType.WEEKLY_MINUTES, new Kind("Active minutes", "min", 7 * 24 * 60),
            GoalType.WEEKLY_WORKOUTS, new Kind("Workouts", "workouts", 50),
            GoalType.WEEKLY_CALORIES, new Kind("Calories burned", "kcal", 50_000)));

    /** Progress toward one active goal this week. */
    public record GoalView(String type, String label, String unit, int target, int done, int percent,
                           boolean completed, LocalDate weekStart, LocalDate weekEnd, int streakWeeks) {
    }

    /** How one week went for one goal type. target is null when no goal applied that week. */
    public record WeekResult(LocalDate weekStart, Integer target, int done, boolean hit) {
    }

    /** Week by week results for one goal type, oldest week first. */
    public record GoalHistory(String type, String label, String unit, List<WeekResult> weeks) {
    }

    private final UserJpaRepository users;
    private final GoalJpaRepository goals;
    private final WorkoutJpaRepository workouts;
    private final NotificationService notifications;

    public GoalTrackingService(UserJpaRepository users, GoalJpaRepository goals, WorkoutJpaRepository workouts,
                               NotificationService notifications) {
        this.users = users;
        this.goals = goals;
        this.workouts = workouts;
        this.notifications = notifications;
    }

    /** Reads "minutes", "workouts", "calories" or the full enum name. */
    public static GoalType parseType(String text) {
        String upper = text == null ? "" : text.strip().toUpperCase(Locale.ROOT);
        String name = upper.startsWith("WEEKLY_") ? upper : "WEEKLY_" + upper;
        for (GoalType type : GoalType.values()) {
            if (type.name().equals(name)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown goal type: " + text);
    }

    /** Sets the weekly target for one type. A new target replaces the one before it. */
    @Transactional
    public GoalView setGoal(String email, GoalType type, int target, LocalDate today) {
        Kind kind = KINDS.get(type);
        if (target <= 0 || target > kind.max()) {
            throw new IllegalArgumentException(kind.label() + " target must be between 1 and " + kind.max());
        }
        UserEntity user = user(email);
        active(user, type).forEach(old -> old.finish(GoalStatus.ABANDONED, today));
        GoalEntity goal = goals.save(new GoalEntity(user, type, target, weekStart(today)));
        return view(user, goal, today);
    }

    /** Stops tracking one goal type. */
    @Transactional
    public void removeGoal(String email, GoalType type, LocalDate today) {
        List<GoalEntity> current = active(user(email), type);
        if (current.isEmpty()) {
            throw new NotFoundException("No active goal of that type");
        }
        current.forEach(goal -> goal.finish(GoalStatus.ABANDONED, today));
    }

    /** Progress toward every active goal, in the order minutes, workouts, calories. */
    @Transactional(readOnly = true)
    public List<GoalView> currentGoals(String email, LocalDate today) {
        UserEntity user = user(email);
        List<GoalView> result = new ArrayList<>();
        for (GoalType type : GoalType.values()) {
            active(user, type).stream().findFirst().ifPresent(goal -> result.add(view(user, goal, today)));
        }
        return result;
    }

    /** The last few weeks for every goal type the user has ever set, oldest week first. */
    @Transactional(readOnly = true)
    public List<GoalHistory> history(String email, int weeks, LocalDate today) {
        if (weeks < 1 || weeks > MAX_HISTORY_WEEKS) {
            throw new IllegalArgumentException("weeks must be between 1 and " + MAX_HISTORY_WEEKS);
        }
        UserEntity user = user(email);
        List<GoalEntity> all = goals.findByUserIdOrderByIdAsc(user.getId());
        Map<LocalDate, int[]> totals = weeklyTotals(user, weekStart(today).minusWeeks(weeks - 1L), today);
        List<GoalHistory> result = new ArrayList<>();
        for (GoalType type : GoalType.values()) {
            if (all.stream().anyMatch(g -> g.getGoalType() == type)) {
                List<WeekResult> rows = new ArrayList<>();
                for (int i = weeks - 1; i >= 0; i--) {
                    rows.add(week(all, type, weekStart(today).minusWeeks(i), totals, today));
                }
                Kind kind = KINDS.get(type);
                result.add(new GoalHistory(type.name(), kind.label(), kind.unit(), rows));
            }
        }
        return result;
    }

    /**
     * Called after a workout is logged (see GoalAchievementObserver). If this workout is the
     * one that pushed a goal over its target this week, the user gets a notification.
     */
    @Transactional
    public void checkAchievement(Workout workout, LocalDate today) {
        Optional<UserEntity> found = users.findByEmail(workout.userEmail());
        if (found.isEmpty() || !weekStart(workout.date()).equals(weekStart(today))) {
            return;
        }
        UserEntity user = found.get();
        int[] totals = weeklyTotals(user, weekStart(today), weekStart(today).plusDays(DAYS_PER_WEEK - 1L))
                .getOrDefault(weekStart(today), new int[GoalType.values().length]);
        for (GoalType type : GoalType.values()) {
            for (GoalEntity goal : active(user, type)) {
                int done = totals[type.ordinal()];
                int before = done - valueOf(workout, type);
                if (done >= goal.getTargetValue() && before < goal.getTargetValue()) {
                    Kind kind = KINDS.get(type);
                    notifications.notify(user, "Goal reached! " + done + " / " + goal.getTargetValue() + " "
                            + kind.unit() + " (" + kind.label().toLowerCase(Locale.ROOT) + ") this week", "goals");
                }
            }
        }
    }

    /** The Monday of the week that contains the date. */
    static LocalDate weekStart(LocalDate date) {
        return date.with(DayOfWeek.MONDAY);
    }

    private GoalView view(UserEntity user, GoalEntity goal, LocalDate today) {
        LocalDate start = weekStart(today);
        LocalDate streakFrom = start.minusWeeks(STREAK_WEEKS - 1L);
        Map<LocalDate, int[]> totals = weeklyTotals(user, streakFrom, today);
        GoalType type = goal.getGoalType();
        int done = totals.getOrDefault(start, new int[GoalType.values().length])[type.ordinal()];
        int target = goal.getTargetValue();
        int percent = (int) Math.min(PERCENT, (long) done * PERCENT / target);
        int streak = streak(goals.findByUserIdOrderByIdAsc(user.getId()), type, totals, today);
        Kind kind = KINDS.get(type);
        return new GoalView(type.name(), kind.label(), kind.unit(), target, done, percent, done >= target,
                start, start.plusDays(DAYS_PER_WEEK - 1L), streak);
    }

    /** Weeks in a row the goal was hit, counting back from this week (or last week, if this one is not done). */
    private static int streak(List<GoalEntity> all, GoalType type, Map<LocalDate, int[]> totals, LocalDate today) {
        int count = 0;
        LocalDate week = weekStart(today);
        if (week(all, type, week, totals, today).hit()) {
            count++;
        }
        for (int i = 1; i < STREAK_WEEKS; i++) {
            if (!week(all, type, week.minusWeeks(i), totals, today).hit()) {
                break;
            }
            count++;
        }
        return count;
    }

    private static WeekResult week(List<GoalEntity> all, GoalType type, LocalDate start,
                                   Map<LocalDate, int[]> totals, LocalDate today) {
        boolean thisWeek = start.equals(weekStart(today));
        LocalDate end = start.plusDays(DAYS_PER_WEEK - 1L);
        Integer target = null;
        for (GoalEntity g : all) {
            boolean applies = g.getGoalType() == type && !g.getStartDate().isAfter(end)
                    && (g.getEndDate() == null || !g.getEndDate().isBefore(start));
            if (applies && (!thisWeek || g.getStatus() == GoalStatus.ACTIVE)) {
                target = g.getTargetValue();
            }
        }
        int done = totals.getOrDefault(start, new int[GoalType.values().length])[type.ordinal()];
        return new WeekResult(start, target, done, target != null && done >= target);
    }

    /** Minutes, workouts and calories per week, indexed by GoalType.ordinal(). */
    private Map<LocalDate, int[]> weeklyTotals(UserEntity user, LocalDate from, LocalDate to) {
        Map<LocalDate, int[]> totals = new HashMap<>();
        for (WorkoutEntity w : workouts.findByUserIdAndWorkoutDateBetweenOrderByWorkoutDate(user.getId(), from, to)) {
            int[] week = totals.computeIfAbsent(weekStart(w.getWorkoutDate()), d -> new int[GoalType.values().length]);
            week[GoalType.WEEKLY_MINUTES.ordinal()] += w.getDurationMinutes();
            week[GoalType.WEEKLY_WORKOUTS.ordinal()] += 1;
            week[GoalType.WEEKLY_CALORIES.ordinal()] += w.getCalories();
        }
        return totals;
    }

    private static int valueOf(Workout workout, GoalType type) {
        return switch (type) {
            case WEEKLY_MINUTES -> workout.durationMinutes();
            case WEEKLY_WORKOUTS -> 1;
            case WEEKLY_CALORIES -> workout.calories();
            default -> 0;
        };
    }

    private List<GoalEntity> active(UserEntity user, GoalType type) {
        return goals.findByUserIdAndStatus(user.getId(), GoalStatus.ACTIVE).stream()
                .filter(goal -> goal.getGoalType() == type)
                .toList();
    }

    private UserEntity user(String email) {
        return users.findByEmail(email).orElseThrow(() -> new NotFoundException("Unknown user"));
    }
}
