package com.smartbus.config;

import com.smartbus.logic.OccupancyPolicy;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class AppConfig {
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    OccupancyPolicy occupancyPolicy(AppProps p) {
        return new OccupancyPolicy(p.freeMaxPercent(), p.lessMaxPercent(), p.mediumMaxPercent());
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
