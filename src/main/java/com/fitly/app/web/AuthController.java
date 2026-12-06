package com.fitly.app.web;

import com.fitly.app.security.LoginAttemptService;
import com.fitly.app.service.AuthService;
import com.fitly.app.service.AuthService.RegisterResult;
import com.fitly.app.service.ProfileService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Duration;
import java.util.Optional;

/**
 * Only translates between HTTP and the AuthService: read the form, ask the
 * service, start or end the session, pick the redirect. The rules live in
 * AuthService (Single Responsibility).
 */
@Controller
public class AuthController {

    private static final Logger LOG = LoggerFactory.getLogger(AuthController.class);
    private static final int MAX_NAME = 50;

    private final AuthService authService;
    private final LoginAttemptService attempts;
    private final ProfileService profiles;

    public AuthController(AuthService authService, LoginAttemptService attempts, ProfileService profiles) {
        this.authService = authService;
        this.attempts = attempts;
        this.profiles = profiles;
    }

    /** Checks the form details; on success starts a session and opens the dashboard. */
    @PostMapping("/login")
    public String login(@RequestParam String email,
                        @RequestParam String password,
                        HttpServletRequest request) {
        String key = AuthService.normalizeEmail(email);
        Optional<Duration> locked = attempts.lockedFor(key);
        if (locked.isPresent()) {
            LOG.warn("event=login_locked ip={}", request.getRemoteAddr());
            return Pages.redirectTo(Pages.LOGIN + "?error=locked&minutes=" + (locked.get().toMinutes() + 1));
        }
        if (authService.authenticate(key, password)) {
            attempts.recordSuccess(key);
            LoginSession.start(request, key);
            LOG.info("event=login_success");
            return Pages.redirectTo(Pages.DASHBOARD);
        }
        attempts.recordFailure(key);
        LOG.warn("event=login_failed ip={}", request.getRemoteAddr());
        return Pages.redirectTo(Pages.LOGIN + Pages.ERROR_QUERY);
    }

    /** Creates the account; on success logs the new user in and opens the dashboard. */
    @PostMapping("/register")
    public String register(@RequestParam String email,
                           @RequestParam String password,
                           @RequestParam(required = false) String displayName,
                           HttpServletRequest request) {
        if (displayName != null && displayName.strip().length() > MAX_NAME) {
            return Pages.redirectTo(Pages.REGISTER + "?error=name");
        }
        RegisterResult result = authService.register(email, password);
        if (result != RegisterResult.CREATED) {
            LOG.info("event=register_rejected reason={}", result);
            return Pages.redirectTo(Pages.REGISTER + "?error=" + errorCode(result));
        }
        String key = AuthService.normalizeEmail(email);
        if (displayName != null && !displayName.isBlank()) {
            profiles.update(key, displayName, null);
        }
        LoginSession.start(request, key);
        LOG.info("event=register_success");
        return Pages.redirectTo(Pages.DASHBOARD);
    }

    /** Ends the session and returns to the landing page. */
    @PostMapping("/logout")
    public String logout(HttpSession session) {
        LoginSession.end(session);
        return Pages.redirectTo(Pages.HOME);
    }

    private static String errorCode(RegisterResult result) {
        return switch (result) {
            case EMAIL_TAKEN -> "1";
            case INVALID_EMAIL -> "email";
            case WEAK_PASSWORD -> "password";
            default -> "unknown";
        };
    }
}
