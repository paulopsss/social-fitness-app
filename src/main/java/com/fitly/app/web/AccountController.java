package com.fitly.app.web;

import com.fitly.app.service.AuthService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** HTTP for account security settings. */
@RestController
@RequestMapping("/api/account")
public class AccountController {

    /** The JSON for a password change. */
    public record PasswordChange(String currentPassword, String newPassword) {
    }

    private final AuthService auth;

    public AccountController(AuthService auth) {
        this.auth = auth;
    }

    /** Changes the password after checking the current one. */
    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@RequestBody PasswordChange body, HttpSession session) {
        auth.changePassword(CurrentUser.email(session), body.currentPassword(), body.newPassword());
    }
}
