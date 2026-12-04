package com.smartbus.config;

import com.smartbus.domain.AppUser;
import com.smartbus.domain.Bus;
import com.smartbus.domain.RouteEntity;
import com.smartbus.domain.Stop;
import com.smartbus.repo.BusRepository;
import com.smartbus.repo.RouteRepository;
import com.smartbus.repo.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * First start only: creates the admin and viewer users (passwords from environment variables, stored as BCrypt hashes) and,
 * if app.seed-on-start=true, two sample routes and three sample buses WITHOUT any passenger or GPS data.
 * The coordinates are approximate sample places in Bengaluru.
 */
@Component
public class SeedData implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(SeedData.class);
    private final UserRepository users;
    private final RouteRepository routes;
    private final BusRepository buses;
    private final PasswordEncoder encoder;
    private final AppProps props;
    private final Clock clock;

    public SeedData(UserRepository users, RouteRepository routes, BusRepository buses, PasswordEncoder encoder, AppProps props, Clock clock,
                    org.springframework.core.env.Environment env) {
        if (props.usesDefaultSecrets() && java.util.Arrays.asList(env.getActiveProfiles()).contains("prod")) {
            throw new IllegalStateException("Refusing to start with the profile 'prod' while default passwords / JWT secret are set. Set JWT_SECRET, ADMIN_PASSWORD and VIEWER_PASSWORD.");
        }
        this.users = users;
        this.routes = routes;
        this.buses = buses;
        this.encoder = encoder;
        this.props = props;
        this.clock = clock;
    }

    private void user(String name, String password, String role) {
        if (users.findByUsername(name).isPresent()) return;
        AppUser u = new AppUser();
        u.username = name;
        u.passwordHash = encoder.encode(password);
        u.role = role;
        u.createdAt = clock.instant();
        users.save(u);
    }

    private RouteEntity route(String id, String name, Object[][] stops) {
        RouteEntity r = new RouteEntity();
        r.routeId = id;
        r.name = name;
        List<Stop> list = new ArrayList<>();
        for (Object[] s : stops) list.add(new Stop((String) s[0], (Double) s[1], (Double) s[2]));
        r.stops = list;
        r.createdAt = clock.instant();
        r.updatedAt = r.createdAt;
        return r;
    }

    private void bus(String id, String number, String routeId) {
        Bus b = new Bus();
        b.busId = id;
        b.busNumber = number;
        b.routeId = routeId;
        b.capacity = props.defaultCapacity();
        Instant now = clock.instant();
        b.createdAt = now;
        b.updatedAt = now;
        buses.save(b);
    }

    @Override
    public void run(String... args) {
        user(props.adminUsername(), props.adminPassword(), "ADMIN");
        user(props.viewerUsername(), props.viewerPassword(), "VIEWER");
        if (props.usesDefaultSecrets()) log.warn("DEFAULT passwords / JWT secret are in use. Fine for a demo, NOT for real use: set ADMIN_PASSWORD, VIEWER_PASSWORD and JWT_SECRET.");
        if (!props.seedOnStart() || routes.count() > 0) return;
        routes.save(route("R1", "AMC College - City Centre", new Object[][]{
                {"AMC Engineering College", 12.8636, 77.5958}, {"Arekere", 12.8870, 77.5970},
                {"Jayanagar 4th Block", 12.9280, 77.6050}, {"City Centre", 12.9649, 77.6004}}));
        routes.save(route("R2", "Silk Board - Majestic", new Object[][]{
                {"Silk Board", 12.9172, 77.6228}, {"Koramangala", 12.9352, 77.6245}, {"Majestic", 12.9716, 77.5946}}));
        if (buses.count() == 0) {
            bus("BUS001", "KA-01-F-1001", "R1");
            bus("BUS002", "KA-01-F-1002", "R1");
            bus("BUS003", "KA-01-F-2001", "R2");
        }
        log.info("Created sample routes R1, R2 and buses BUS001-BUS003 (capacity {}).", props.defaultCapacity());
    }
}
