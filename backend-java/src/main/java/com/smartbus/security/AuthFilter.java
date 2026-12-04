package com.smartbus.security;

import com.smartbus.service.BusService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads the credentials of each request:
 *  - "Authorization: Bearer <jwt>"       -> a dashboard user (ADMIN or VIEWER)
 *  - "X-Device-Key: <key>"               -> a GPS device / phone of ONE bus (ROLE_DEVICE, principal = bus id)
 *    (for GPS phone apps that cannot set headers, "?key=<key>" is accepted on /api/v1/device/** only)
 * Anything else stays anonymous and Spring Security answers 401.
 */
public class AuthFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final BusService buses;

    public AuthFilter(JwtService jwt, BusService buses) {
        this.jwt = jwt;
        this.buses = buses;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String auth = request.getHeader("Authorization");
        String deviceKey = request.getHeader("X-Device-Key");
        if (deviceKey == null && request.getRequestURI().startsWith("/api/v1/device/")) deviceKey = request.getParameter("key");

        if (auth != null && auth.startsWith("Bearer ")) {
            try {
                Claims c = jwt.parse(auth.substring(7));
                authenticate(c.getSubject(), "ROLE_" + c.get("role", String.class).toUpperCase());
            } catch (Exception ignored) {
                // invalid / expired token: stay anonymous
            }
        } else if (deviceKey != null) {
            buses.findByDeviceKey(deviceKey).ifPresent(b -> authenticate(b.busId, "ROLE_DEVICE"));
        }
        chain.doFilter(request, response);
    }

    private void authenticate(String name, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(name, null, List.of(new SimpleGrantedAuthority(role))));
    }
}
