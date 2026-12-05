package com.twister.workflow;

import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/** Beans every feature of the workflow needs, whichever of their auto-configurations an app keeps. */
@AutoConfiguration
public class SharedConfiguration {

    /**
     * The time use cases stamp on status changes, in the zone of the workshop PC: calendar values such as the year of
     * an order number follow the workshop's local date. Tests replace it with a fixed clock.
     */
    @Bean
    @ConditionalOnMissingBean
    Clock clock() {
        return Clock.systemDefaultZone();
    }
}
