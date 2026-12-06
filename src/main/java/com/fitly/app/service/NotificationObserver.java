package com.fitly.app.service;

import com.fitly.app.model.Workout;
import org.springframework.stereotype.Component;

/**
 * Reacts to a workout by creating a confirmation message for that user.
 * The message is stored by NotificationService, so it survives a restart.
 */
@Component
public class NotificationObserver implements WorkoutObserver {

    private final NotificationService notifications;

    public NotificationObserver(NotificationService notifications) {
        this.notifications = notifications;
    }

    /** Adds a "Workout logged" message to the inbox of the user who did the workout. */
    @Override
    public void onWorkoutLogged(Workout workout) {
        String message = "Workout logged: " + workout.type()
                + ", " + workout.durationMinutes() + " min";
        notifications.notify(workout.userEmail(), message, "workouts");
    }
}
