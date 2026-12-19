package com.paisasync.api.restore;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ImportConfiguration {

    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }
}
