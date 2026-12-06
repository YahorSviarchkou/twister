package com.twister.desktop.access;

import com.twister.desktop.shell.NavigationItem;
import com.twister.desktop.shell.NavigationSection;
import com.twister.domain.access.Permission;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AccessProperties.class)
class AccessNavigationConfiguration {

    @Bean
    @Order(90)
    NavigationItem usersNavigationItem() {
        return new NavigationItem(
                NavigationSection.ADMINISTRATION,
                "navigation.users",
                UsersView.class,
                Permission.USERS_MANAGE,
                Feather.USERS);
    }
}
