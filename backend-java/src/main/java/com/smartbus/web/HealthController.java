package com.smartbus.web;

import com.smartbus.repo.BusRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {
    private final BusRepository buses;
    private final String dbUrl;

    public HealthController(BusRepository buses, @Value("${spring.datasource.url}") String dbUrl) {
        this.buses = buses;
        this.dbUrl = dbUrl;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        boolean ok;
        try {
            buses.count();
            ok = true;
        } catch (Exception e) {
            ok = false;
        }
        Map<String, Object> services = new LinkedHashMap<>();
        services.put("database", ok);
        services.put("database_type", dbUrl.contains("mysql") ? "mysql" : dbUrl.contains("h2") ? "h2 (tests only)" : "other");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", ok ? "healthy" : "degraded");
        out.put("services", services);
        out.put("version", "2.0.0");
        return out;
    }
}
