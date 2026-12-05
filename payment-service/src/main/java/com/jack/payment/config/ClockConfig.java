package com.jack.payment.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    /**
     * The server's own time zone decides what "today" is. The Docker image sets
     * TZ=Pacific/Auckland. A bean rather than calls to now() so tests can fix the time.
     */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
