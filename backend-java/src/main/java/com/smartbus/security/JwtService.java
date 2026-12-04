package com.smartbus.security;

import com.smartbus.config.AppProps;
import com.smartbus.service.TokenIssuer;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

/** Creates and checks login tokens (JWT, HS256). */
@Service
public class JwtService implements TokenIssuer {
    private final SecretKey key;
    private final long expireSeconds;

    public JwtService(AppProps props) {
        byte[] secret = props.jwtSecret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) throw new IllegalStateException("app.jwt-secret must be at least 32 characters (set JWT_SECRET)");
        this.key = Keys.hmacShaKeyFor(secret);
        this.expireSeconds = props.jwtExpireMinutes() * 60L;
    }

    @Override
    public String create(String username, String role) {
        Instant now = Instant.now();
        return Jwts.builder().subject(username).claim("role", role)
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(expireSeconds)))
                .signWith(key).compact();
    }

    /** Throws JwtException when the token is invalid or expired. */
    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    @Override
    public long expireSeconds() {
        return expireSeconds;
    }
}
