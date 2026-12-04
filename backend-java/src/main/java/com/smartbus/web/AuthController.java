package com.smartbus.web;

import com.smartbus.dto.Dto;
import com.smartbus.dto.Views.TokenResponse;
import com.smartbus.error.ApiException;
import com.smartbus.service.AuthService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    public TokenResponse login(@RequestBody Dto.LoginRequest body) {
        if (body == null) throw ApiException.invalid("Request body is missing");
        return auth.login(body.username(), body.password());
    }
}
