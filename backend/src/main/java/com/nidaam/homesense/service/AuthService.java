package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.model.document.ClickstreamEvent;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.User;
import com.nidaam.homesense.repository.UserRepository;
import com.nidaam.homesense.security.AuthUser;
import com.nidaam.homesense.security.JwtService;
import com.nidaam.homesense.web.ApiProblem;
import com.nidaam.homesense.web.Visitor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Optional;

/** Checks credentials, applies the lockout rule and hands out tokens. */
@Service
public class AuthService {

    private static final String WRONG_DETAILS = "That email and password do not match.";

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final AccountService accounts;
    private final DeviceService devices;
    private final ClickstreamService clickstream;
    private final JwtService jwt;
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwords, AccountService accounts, DeviceService devices,
                       ClickstreamService clickstream, JwtService jwt) {
        this.users = users;
        this.passwords = passwords;
        this.accounts = accounts;
        this.devices = devices;
        this.clickstream = clickstream;
        this.jwt = jwt;
        this.dummyHash = passwords.encode("not-a-real-password");
    }

    public Api.Session login(String email, String password, HttpServletRequest request) {
        if (!StringUtils.hasText(email) || !StringUtils.hasText(password)) {
            throw new ApiProblem(HttpStatus.UNAUTHORIZED, WRONG_DETAILS);
        }
        Optional<User> found = users.findByEmailIgnoreCase(email.trim());
        if (found.isEmpty()) {
            // Same cost as a real check, so response times do not reveal which emails exist.
            passwords.matches(password, dummyHash);
            throw new ApiProblem(HttpStatus.UNAUTHORIZED, WRONG_DETAILS);
        }
        User user = found.get();
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            // A locked account is left alone so that retries cannot keep extending the lock.
            throw new ApiProblem(HttpStatus.LOCKED, "Too many attempts. This account is locked for 15 minutes.");
        }
        if (!user.isEnabled() || !passwords.matches(password, user.getPasswordHash())) {
            accounts.recordFailedLogin(user.getEmail());
            throw new ApiProblem(HttpStatus.UNAUTHORIZED, WRONG_DETAILS);
        }

        accounts.recordSuccessfulLogin(user.getId());
        if (user.getRole() == Enums.Role.CUSTOMER) {
            devices.recordLogin(user.getId(), Visitor.deviceKey(request), Visitor.userAgent(request));
            clickstream.record(ClickstreamEvent.Type.LOGIN, user.getId(), request, null, null, null);
        }
        AuthUser principal = new AuthUser(user.getId(), user.getEmail(), user.getFullName(), user.getRole());
        return new Api.Session(jwt.issue(user), jwt.lifetime().toSeconds(), Api.Me.of(principal));
    }
}
