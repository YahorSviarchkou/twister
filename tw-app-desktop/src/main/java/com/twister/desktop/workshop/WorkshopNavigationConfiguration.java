package com.twister.desktop.workshop;

import com.twister.desktop.shell.NavigationItem;
import com.twister.desktop.shell.NavigationSection;
import com.twister.domain.access.Permission;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods = false)
class WorkshopNavigationConfiguration {

    // After the staff: both are the owner's settings.
    @Bean
    @Order(95)
    NavigationItem workshopNavigationItem() {
        return new NavigationItem(
                NavigationSection.ADMINISTRATION,
                "navigation.workshop",
                WorkshopView.class,
                Permission.WORKSHOP_MANAGE,
                Feather.HOME);
    }
}
