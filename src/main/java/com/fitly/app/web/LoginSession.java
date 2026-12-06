package com.fitly.app.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * The one place that knows how "logged in" is stored in the session.
 * Before this class existed, the controller and the filter each repeated
 * the string "user", and they had to stay in sync by hand.
 */
public final class LoginSession {

    private static final String USER_KEY = "user";

    private LoginSession() {
    }

    /**
     * Marks the session as logged in for this email. The session id is replaced first,
     * so an id an attacker planted before login is worthless afterwards (session fixation).
     */
    public static void start(HttpServletRequest request, String email) {
        HttpSession session = request.getSession(true);
        request.changeSessionId();
        session.setAttribute(USER_KEY, email);
    }

    /** The session can be null when the visitor has never had one. */
    public static boolean isActive(HttpSession session) {
        return session != null && session.getAttribute(USER_KEY) != null;
    }

    /** The email of the logged in user, or null when nobody is logged in. */
    public static String email(HttpSession session) {
        return isActive(session) ? (String) session.getAttribute(USER_KEY) : null;
    }

    /** Ends the session, which logs the visitor out. */
    public static void end(HttpSession session) {
        session.invalidate();
    }
}
