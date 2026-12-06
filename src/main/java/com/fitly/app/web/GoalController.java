package com.fitly.app.web;

import com.fitly.app.service.GoalTrackingService;
import com.fitly.app.service.GoalTrackingService.GoalHistory;
import com.fitly.app.service.GoalTrackingService.GoalView;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** HTTP for weekly goals of every type: minutes, workouts and calories. */
@RestController
@RequestMapping("/api/goals")
public class GoalController {

    /** The JSON for a goal target. */
    public record TargetRequest(Integer target) {
    }

    private final GoalTrackingService goals;

    public GoalController(GoalTrackingService goals) {
        this.goals = goals;
    }

    /** Progress toward every active goal this week. */
    @GetMapping
    public List<GoalView> current(HttpSession session) {
        return goals.currentGoals(CurrentUser.email(session), LocalDate.now());
    }

    /** Week by week results for the last `weeks` weeks (default 8). */
    @GetMapping("/history")
    public List<GoalHistory> history(@RequestParam(defaultValue = "8") int weeks, HttpSession session) {
        return goals.history(CurrentUser.email(session), weeks, LocalDate.now());
    }

    /** Sets the weekly target for one type: minutes, workouts or calories. */
    @PutMapping("/{type}")
    public GoalView set(@PathVariable String type, @RequestBody TargetRequest body, HttpSession session) {
        if (body.target() == null) {
            throw new IllegalArgumentException("target is required");
        }
        return goals.setGoal(CurrentUser.email(session), GoalTrackingService.parseType(type), body.target(),
                LocalDate.now());
    }

    /** Stops tracking one goal type. */
    @DeleteMapping("/{type}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable String type, HttpSession session) {
        goals.removeGoal(CurrentUser.email(session), GoalTrackingService.parseType(type), LocalDate.now());
    }
}
