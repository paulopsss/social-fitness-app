package com.fitly.app.service;

import com.fitly.app.model.User;
import com.fitly.app.repository.UserRepository;
import com.fitly.app.security.PasswordHasher;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The login and registration rules, with no HTTP in sight (Single Responsibility).
 *
 * Both collaborators are interfaces (Dependency Inversion), so this class can
 * be tested with plain Java and works unchanged when storage moves to H2 or
 * the hashing algorithm changes.
 */
@Service
public class AuthService {

    /** What happened to a registration. */
    public enum RegisterResult { CREATED, EMAIL_TAKEN, INVALID_EMAIL, WEAK_PASSWORD }

    static final int MIN_PASSWORD = 8;
    static final int MAX_PASSWORD = 128;
    private static final int MAX_EMAIL = 254;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");
    private static final Pattern DIGIT = Pattern.compile("\\d");

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;

    /**
     * Checked when the email is unknown, so a wrong email takes as long as a wrong
     * password and the response time does not reveal which accounts exist.
     */
    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordHasher passwordHasher) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.dummyHash = passwordHasher.hash("timing-equaliser-not-a-real-password");
    }

    /** Emails are compared without case and surrounding spaces. */
    public static String normalizeEmail(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }

    /** Creates an account when the email is free and valid and the password is strong enough. */
    public RegisterResult register(String email, String password) {
        String normalized = normalizeEmail(email);
        RegisterResult result;
        if (normalized.length() > MAX_EMAIL || !EMAIL.matcher(normalized).matches()) {
            result = RegisterResult.INVALID_EMAIL;
        } else if (passwordProblem(password).isPresent()) {
            result = RegisterResult.WEAK_PASSWORD;
        } else if (userRepository.existsByEmail(normalized)) {
            result = RegisterResult.EMAIL_TAKEN;
        } else {
            userRepository.save(new User(normalized, passwordHasher.hash(password)));
            result = RegisterResult.CREATED;
        }
        return result;
    }

    /** @return true only if the email exists and the password matches */
    public boolean authenticate(String email, String password) {
        Optional<User> user = userRepository.findByEmail(normalizeEmail(email));
        if (user.isEmpty()) {
            passwordHasher.matches(password == null ? "" : password, dummyHash);
            return false;
        }
        return passwordHasher.matches(password, user.get().passwordHash());
    }

    /** Replaces the password after checking the current one. */
    public void changePassword(String email, String currentPassword, String newPassword) {
        String normalized = normalizeEmail(email);
        if (!authenticate(normalized, currentPassword)) {
            throw new IllegalArgumentException("Your current password is not correct");
        }
        passwordProblem(newPassword).ifPresent(problem -> {
            throw new IllegalArgumentException(problem);
        });
        userRepository.save(new User(normalized, passwordHasher.hash(newPassword)));
    }

    /** Why a password is not allowed, or empty when it is fine. */
    public static Optional<String> passwordProblem(String password) {
        if (password == null || password.length() < MIN_PASSWORD || password.length() > MAX_PASSWORD) {
            return Optional.of("Password must be " + MIN_PASSWORD + " to " + MAX_PASSWORD + " characters");
        }
        if (!LETTER.matcher(password).find() || !DIGIT.matcher(password).find()) {
            return Optional.of("Password must contain at least one letter and one number");
        }
        return Optional.empty();
    }
}
