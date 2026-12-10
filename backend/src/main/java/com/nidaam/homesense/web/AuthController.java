package com.nidaam.homesense.web;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.security.AuthUser;
import com.nidaam.homesense.service.AccountService;
import com.nidaam.homesense.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;
    private final AccountService accounts;

    public AuthController(AuthService auth, AccountService accounts) {
        this.auth = auth;
        this.accounts = accounts;
    }

    @PostMapping("/login")
    public Api.Session login(@RequestBody Api.LoginRequest body, HttpServletRequest request) {
        return auth.login(body.email(), body.password(), request);
    }

    /** Creates the account and signs it straight in. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Api.Session register(@Valid @RequestBody Forms.Registration form, HttpServletRequest request) {
        if (form.getConfirmPassword() != null && !form.getConfirmPassword().equals(form.getPassword())) {
            throw ApiProblem.field("confirmPassword", "Passwords do not match");
        }
        accounts.register(form);
        return auth.login(form.getEmail(), form.getPassword(), request);
    }

    @GetMapping("/me")
    public Api.Me me(@AuthenticationPrincipal AuthUser user) {
        return Api.Me.of(user);
    }
}
