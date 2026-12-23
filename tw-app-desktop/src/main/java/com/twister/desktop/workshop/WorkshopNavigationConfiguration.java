package com.twister.desktop.workshop;

import com.twister.desktop.shell.NavigationItem;
import com.twister.desktop.shell.NavigationSection;
import com.twister.domain.access.Permission;
import java.util.Set;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods = false)
class WorkshopNavigationConfiguration {

    // After the staff: both are the owner's settings. The settings screen shows each person only the sections they
    // may use: the workshop's details and printing, and the sign-in of the staff.
    @Bean
    @Order(95)
    NavigationItem workshopNavigationItem() {
        return new NavigationItem(
                NavigationSection.ADMINISTRATION,
                "navigation.workshop",
                WorkshopView.class,
                Set.of(Permission.WORKSHOP_MANAGE, Permission.USERS_MANAGE),
                Feather.SETTINGS);
    }
}
