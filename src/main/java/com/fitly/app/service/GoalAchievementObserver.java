package com.fitly.app.service;

import com.fitly.app.model.Workout;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** Reacts to a workout by telling the user when it completed one of their weekly goals. */
@Component
public class GoalAchievementObserver implements WorkoutObserver {

    private final GoalTrackingService goals;

    public GoalAchievementObserver(GoalTrackingService goals) {
        this.goals = goals;
    }

    @Override
    public void onWorkoutLogged(Workout workout) {
        goals.checkAchievement(workout, LocalDate.now());
    }
}
