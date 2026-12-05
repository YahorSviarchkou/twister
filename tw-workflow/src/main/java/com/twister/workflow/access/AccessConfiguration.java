package com.twister.workflow.access;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Users, sign-in and permissions (tw-docs/adr/0010). Kept apart from the order use cases, so that an app can sign
 * people in before the order ports have adapters. The app provides {@code CurrentActor} and {@link UserAccounts}.
 */
@AutoConfiguration
public class AccessConfiguration {

    @Bean
    @ConditionalOnMissingBean
    AccessPolicy accessPolicy() {
        return new RolePermissions();
    }
}
