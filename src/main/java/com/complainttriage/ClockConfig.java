package com.complainttriage;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The application clock starts at midnight (UTC) of {@code triage.clock-date} and keeps running,
 * so "today" lies inside the Olist dataset period while ticket timestamps still differ.
 */
@Configuration
class ClockConfig {

    @Bean
    Clock clock(TriageProperties properties) {
        Clock system = Clock.systemUTC();
        var start = properties.clockDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        return Clock.offset(system, Duration.between(system.instant(), start));
    }
}
