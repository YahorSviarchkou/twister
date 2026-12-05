package com.twister.workflow;

import com.twister.workflow.order.ApprovalProperties;
import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;

@AutoConfiguration
@ComponentScan("com.twister.workflow")
@EnableConfigurationProperties(ApprovalProperties.class)
public class WorkflowConfiguration {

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
