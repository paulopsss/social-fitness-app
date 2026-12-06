package com.fitly.app.service;

import com.fitly.app.persistence.entity.UserEntity;
import com.fitly.app.persistence.entity.WorkoutEntity;
import com.fitly.app.persistence.repository.PostJpaRepository;
import com.fitly.app.persistence.repository.PostLikeJpaRepository;
import com.fitly.app.persistence.repository.UserJpaRepository;
import com.fitly.app.persistence.repository.WorkoutJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Everything the analytics dashboard shows: totals for a period and the period before it,
 * a day by day series, breakdowns by type, category and weekday, streaks, and how much the
 * user takes part socially (friends, posts, kudos). Also the weekly friends leaderboard.
 */
@Service
public class AnalyticsDashboardService {

    private static final int MIN_DAYS = 7;
    private static final int MAX_DAYS = 365;
    private static final int DAYS_PER_WEEK = 7;
    /** Minutes, calories and workouts: the three numbers kept per day. */
    private static final int DAY_FIELDS = 3;

    /** Numbers for one period. */
    public record Totals(int workouts, int minutes, int calories, int activeDays) {
    }

    /** One day of the series. */
    public record DayPoint(LocalDate date, int minutes, int calories, int workouts) {
    }

    /** Minutes and count for one workout type. */
    public record TypeStat(String type, String category, int minutes, int workouts) {
    }

    /** The longest single workout in the period, or null. */
    public record Longest(String type, int minutes, LocalDate date) {
    }

    /** Active days in a row: the run that is still going, and the best ever. */
    public record Streaks(int current, int longest) {
    }

    /** How much the user takes part in the social side. */
    public record Social(int friends, long posts, long kudosReceived, long kudosGiven) {
    }

    /** The whole dashboard. The first fields match the older 30 day summary. */
    public record Dashboard(LocalDate from, LocalDate to, int days, int totalWorkouts, int totalMinutes,
                            int totalCalories, int activeDays, int avgMinutesPerWorkout,
                            Map<String, Integer> minutesByType, List<TypeStat> types,
                            Map<String, Integer> minutesByCategory, List<Integer> minutesByWeekday,
                            List<DayPoint> daily, Totals previous, Longest longest, Streaks streaks,
                            Totals allTime, Social social) {
    }

    /** One row of the leaderboard: minutes and workouts this week. */
    public record LeaderRow(String name, String email, boolean me, int minutes, int workouts) {
    }

    private final UserJpaRepository users;
    private final WorkoutJpaRepository workouts;
    private final FriendService friends;
    private final PostJpaRepository posts;
    private final PostLikeJpaRepository likes;

    public AnalyticsDashboardService(UserJpaRepository users, WorkoutJpaRepository workouts,
                                     FriendService friends, PostJpaRepository posts, PostLikeJpaRepository likes) {
        this.users = users;
        this.workouts = workouts;
        this.friends = friends;
        this.posts = posts;
        this.likes = likes;
    }

    /** The dashboard for the last `days` days up to and including today. */
    @Transactional(readOnly = true)
    public Dashboard dashboard(String email, int days, LocalDate today) {
        if (days < MIN_DAYS || days > MAX_DAYS) {
            throw new IllegalArgumentException("days must be between " + MIN_DAYS + " and " + MAX_DAYS);
        }
        UserEntity user = user(email);
        List<WorkoutEntity> all = workouts.findByUserIdOrderByWorkoutDateDescIdDesc(user.getId());
        LocalDate from = today.minusDays(days - 1L);
        List<WorkoutEntity> current = between(all, from, today);
        List<WorkoutEntity> previous = between(all, from.minusDays(days), from.minusDays(1));
        Totals totals = totals(current);
        int avg = totals.workouts() == 0 ? 0 : Math.round((float) totals.minutes() / totals.workouts());
        List<TypeStat> types = types(current);
        Map<String, Integer> byType = new LinkedHashMap<>();
        types.forEach(t -> byType.put(t.type(), t.minutes()));
        Social social = new Social(friends.friends(email).size(), posts.countByUserId(user.getId()),
                posts.sumLikeCountByUserId(user.getId()), likes.countByUserId(user.getId()));
        return new Dashboard(from, today, days, totals.workouts(), totals.minutes(), totals.calories(),
                totals.activeDays(), avg, byType, types, byCategory(current), byWeekday(current),
                daily(current, from, today), totals(previous), longest(current), streaks(all, today),
                totals(all), social);
    }

    /** Me and my friends, most minutes this week first. */
    @Transactional(readOnly = true)
    public List<LeaderRow> leaderboard(String email, LocalDate today) {
        UserEntity me = user(email);
        LocalDate start = today.with(DayOfWeek.MONDAY);
        LocalDate end = start.plusDays(DAYS_PER_WEEK - 1L);
        List<LeaderRow> rows = new ArrayList<>();
        rows.add(row(me, true, start, end));
        friends.friends(email).forEach(f -> rows.add(row(user(f.email()), false, start, end)));
        rows.sort(Comparator.comparingInt(LeaderRow::minutes).reversed()
                .thenComparing(Comparator.comparingInt(LeaderRow::workouts).reversed()));
        return rows;
    }

    private LeaderRow row(UserEntity user, boolean me, LocalDate start, LocalDate end) {
        List<WorkoutEntity> week =
                workouts.findByUserIdAndWorkoutDateBetweenOrderByWorkoutDate(user.getId(), start, end);
        int minutes = week.stream().mapToInt(WorkoutEntity::getDurationMinutes).sum();
        return new LeaderRow(FriendService.name(user), user.getEmail(), me, minutes, week.size());
    }

    private static List<WorkoutEntity> between(List<WorkoutEntity> all, LocalDate from, LocalDate to) {
        return all.stream()
                .filter(w -> !w.getWorkoutDate().isBefore(from) && !w.getWorkoutDate().isAfter(to))
                .toList();
    }

    private static Totals totals(List<WorkoutEntity> list) {
        int minutes = list.stream().mapToInt(WorkoutEntity::getDurationMinutes).sum();
        int calories = list.stream().mapToInt(WorkoutEntity::getCalories).sum();
        long days = list.stream().map(WorkoutEntity::getWorkoutDate).distinct().count();
        return new Totals(list.size(), minutes, calories, (int) days);
    }

    private static List<TypeStat> types(List<WorkoutEntity> list) {
        Map<String, List<WorkoutEntity>> grouped = list.stream()
                .collect(Collectors.groupingBy(w -> w.getWorkoutType().getName()));
        return grouped.values().stream()
                .map(group -> new TypeStat(group.get(0).getWorkoutType().getName(),
                        group.get(0).getWorkoutType().getCategory().name(),
                        group.stream().mapToInt(WorkoutEntity::getDurationMinutes).sum(), group.size()))
                .sorted(Comparator.comparingInt(TypeStat::minutes).reversed().thenComparing(TypeStat::type))
                .toList();
    }

    private static Map<String, Integer> byCategory(List<WorkoutEntity> list) {
        Map<String, Integer> totals = new HashMap<>();
        list.forEach(w -> totals.merge(w.getWorkoutType().getCategory().name(), w.getDurationMinutes(), Integer::sum));
        Map<String, Integer> sorted = new LinkedHashMap<>();
        totals.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    /** Minutes per weekday, Monday first. */
    private static List<Integer> byWeekday(List<WorkoutEntity> list) {
        int[] minutes = new int[DAYS_PER_WEEK];
        list.forEach(w -> minutes[w.getWorkoutDate().getDayOfWeek().getValue() - 1] += w.getDurationMinutes());
        List<Integer> result = new ArrayList<>();
        for (int m : minutes) {
            result.add(m);
        }
        return result;
    }

    private static List<DayPoint> daily(List<WorkoutEntity> list, LocalDate from, LocalDate to) {
        Map<LocalDate, int[]> byDay = new HashMap<>();
        list.forEach(w -> {
            int[] day = byDay.computeIfAbsent(w.getWorkoutDate(), d -> new int[DAY_FIELDS]);
            day[0] += w.getDurationMinutes();
            day[1] += w.getCalories();
            day[2] += 1;
        });
        List<DayPoint> points = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            int[] day = byDay.getOrDefault(d, new int[DAY_FIELDS]);
            points.add(new DayPoint(d, day[0], day[1], day[2]));
        }
        return points;
    }

    private static Longest longest(List<WorkoutEntity> list) {
        return list.stream()
                .max(Comparator.comparingInt(WorkoutEntity::getDurationMinutes))
                .map(w -> new Longest(w.getWorkoutType().getName(), w.getDurationMinutes(), w.getWorkoutDate()))
                .orElse(null);
    }

    /** The current run counts if the user was active today or yesterday. */
    static Streaks streaks(List<WorkoutEntity> all, LocalDate today) {
        Set<LocalDate> days = new TreeSet<>();
        all.stream().map(WorkoutEntity::getWorkoutDate).filter(d -> !d.isAfter(today)).forEach(days::add);
        int current = 0;
        LocalDate day = days.contains(today) ? today : today.minusDays(1);
        while (days.contains(day)) {
            current++;
            day = day.minusDays(1);
        }
        int longest = 0;
        int run = 0;
        LocalDate previous = null;
        for (LocalDate d : days) {
            run = previous != null && previous.plusDays(1).equals(d) ? run + 1 : 1;
            longest = Math.max(longest, run);
            previous = d;
        }
        return new Streaks(current, longest);
    }

    private UserEntity user(String email) {
        return users.findByEmail(email).orElseThrow(() -> new NotFoundException("Unknown user"));
    }
}
