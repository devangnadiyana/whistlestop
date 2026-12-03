package com.whistlestop.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * The clock used for opening hours, pickup times and auto-cancel. Code reads the time from
 * this bean instead of calling {@code now()} directly, so tests can fix the time of day.
 * The Docker image sets the time zone to Europe/London, where the coffee hut is.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
