package com.parkinglot.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Shared infrastructure beans.
 */
@Configuration
public class AppConfig {

    /**
     * A single {@link Clock} for the whole app so that "now" is injectable — tests can
     * substitute a fixed clock to assert fee calculations deterministically.
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
