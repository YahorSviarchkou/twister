package com.twister.desktop.shell;

import com.twister.desktop.shell.NavigationSection.Placement;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * The sections of the side menu every assembly has: work and catalogues at the top, administration pinned to the
 * bottom. Gaps between the positions leave room for sections of features.
 */
@Configuration(proxyBeanMethods = false)
class ShellNavigationConfiguration {

    // First: after sign-in the shell opens the first item a person may open, and everyone works with orders.
    @Bean
    @Order(0)
    NavigationSection workNavigationSection() {
        return new NavigationSection(NavigationSection.WORK, "navigation.section.work");
    }

    @Bean
    @Order(50)
    NavigationSection cataloguesNavigationSection() {
        return new NavigationSection(NavigationSection.CATALOGUES, "navigation.section.catalogues");
    }

    // Pinned to the bottom, so last: only the owner sees it, and it must never be the screen someone lands on.
    @Bean
    @Order(100)
    NavigationSection administrationNavigationSection() {
        return new NavigationSection(
                NavigationSection.ADMINISTRATION, "navigation.section.administration", Placement.BOTTOM);
    }
}
