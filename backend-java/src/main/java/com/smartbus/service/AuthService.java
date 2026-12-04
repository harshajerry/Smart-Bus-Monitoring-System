package com.smartbus.service;

import com.smartbus.config.AppProps;
import com.smartbus.domain.AppUser;
import com.smartbus.dto.Views.TokenResponse;
import com.smartbus.error.ApiException;
import com.smartbus.repo.UserRepository;
import java.time.Clock;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenIssuer tokens;
    private final LoginThrottle throttle;

    public AuthService(UserRepository users, PasswordEncoder encoder, TokenIssuer tokens, AppProps props, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.throttle = new LoginThrottle(props.loginMaxFailures(), props.loginLockSeconds(), clock);
    }

    public TokenResponse login(String username, String password) {
        String key = username == null ? "" : username.trim().toLowerCase();
        throttle.check(key);
        AppUser u = key.isEmpty() || password == null ? null : users.findByUsername(username.trim()).orElse(null);
        boolean ok = u != null && u.enabled && encoder.matches(password, u.passwordHash);
        if (!ok) {
            throttle.failure(key);
            throw ApiException.unauthorized("Incorrect username or password");
        }
        throttle.success(key);
        return new TokenResponse(tokens.create(u.username, u.role), "bearer", tokens.expireSeconds(), u.role.toLowerCase());
    }
}
