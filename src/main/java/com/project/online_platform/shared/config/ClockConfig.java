package com.project.online_platform.shared.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Exposes the application clock so time-dependent code can be tested with a fixed clock. */
@Configuration
public class ClockConfig {

    /** The system clock in UTC; JWT timestamps and token expiry are UTC based. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}