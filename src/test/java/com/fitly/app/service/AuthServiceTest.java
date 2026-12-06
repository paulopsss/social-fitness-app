package com.fitly.app.service;

import com.fitly.app.repository.InMemoryUserRepository;
import com.fitly.app.repository.UserRepository;
import com.fitly.app.security.Pbkdf2PasswordHasher;
import com.fitly.app.service.AuthService.RegisterResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Plain Java tests: no Spring, no web server. This is possible because
 * AuthService depends on interfaces (Dependency Inversion).
 */
class AuthServiceTest {

    private UserRepository repository;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        repository = new InMemoryUserRepository();
        authService = new AuthService(repository, new Pbkdf2PasswordHasher(1_000));
    }

    @Test
    void registerCreatesAnAccount() {
        assertEquals(RegisterResult.CREATED, authService.register("a@example.com", "secret123"));
        assertTrue(repository.existsByEmail("a@example.com"));
    }

    @Test
    void registerRejectsAnEmailThatIsAlreadyTaken() {
        authService.register("a@example.com", "secret123");

        assertEquals(RegisterResult.EMAIL_TAKEN, authService.register("a@example.com", "different1"));
    }

    @Test
    void passwordIsStoredAsAHashNotAsPlainText() {
        authService.register("a@example.com", "secret123");

        String stored = repository.findByEmail("a@example.com").orElseThrow().passwordHash();
        assertNotEquals("secret123", stored);
    }

    @Test
    void authenticateAcceptsTheCorrectPassword() {
        authService.register("a@example.com", "secret123");

        assertTrue(authService.authenticate("a@example.com", "secret123"));
    }

    @Test
    void authenticateRejectsAWrongPassword() {
        authService.register("a@example.com", "secret123");

        assertFalse(authService.authenticate("a@example.com", "wrong"));
    }

    @Test
    void authenticateRejectsAnUnknownEmail() {
        assertFalse(authService.authenticate("nobody@example.com", "secret123"));
    }

    @Test
    void emailIsStoredInLowerCaseAndLoginIgnoresCaseAndSpaces() {
        authService.register("  Ann@Example.COM ", "secret123");

        assertTrue(repository.existsByEmail("ann@example.com"));
        assertTrue(authService.authenticate("ANN@example.com ", "secret123"));
    }

    @Test
    void invalidEmailsAreRejected() {
        assertEquals(RegisterResult.INVALID_EMAIL, authService.register("not-an-email", "secret123"));
        assertEquals(RegisterResult.INVALID_EMAIL, authService.register("a@b", "secret123"));
    }

    @Test
    void weakPasswordsAreRejected() {
        assertEquals(RegisterResult.WEAK_PASSWORD, authService.register("a@example.com", "short1"));
        assertEquals(RegisterResult.WEAK_PASSWORD, authService.register("a@example.com", "onlyletters"));
        assertEquals(RegisterResult.WEAK_PASSWORD, authService.register("a@example.com", "12345678"));
        assertFalse(repository.existsByEmail("a@example.com"));
    }

    @Test
    void passwordCanBeChangedOnlyWithTheCurrentOne() {
        authService.register("a@example.com", "secret123");

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> authService.changePassword("a@example.com", "wrong", "newsecret9"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> authService.changePassword("a@example.com", "secret123", "weak"));

        authService.changePassword("a@example.com", "secret123", "newsecret9");
        assertTrue(authService.authenticate("a@example.com", "newsecret9"));
        assertFalse(authService.authenticate("a@example.com", "secret123"));
    }
}
