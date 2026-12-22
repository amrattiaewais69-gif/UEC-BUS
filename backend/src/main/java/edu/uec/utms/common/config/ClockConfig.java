package edu.uec.utms.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Authoritative time source — Africa/Cairo (spec §59). */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.system(java.time.ZoneId.of("Africa/Cairo"));
    }
}
