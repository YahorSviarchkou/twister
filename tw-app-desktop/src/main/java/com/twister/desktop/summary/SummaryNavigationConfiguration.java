package com.twister.desktop.summary;

import com.twister.desktop.shell.NavigationItem;
import com.twister.desktop.shell.NavigationSection;
import com.twister.domain.access.Permission;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods = false)
class SummaryNavigationConfiguration {

    // First: every role reads orders, so this is where everyone lands after sign-in.
    @Bean
    @Order(0)
    NavigationItem summaryNavigationItem() {
        return new NavigationItem(
                NavigationSection.WORK, "navigation.summary", SummaryView.class, Permission.ORDER_VIEW, Feather.GRID);
    }
}
