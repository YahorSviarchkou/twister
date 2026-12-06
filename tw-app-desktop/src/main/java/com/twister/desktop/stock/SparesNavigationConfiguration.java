package com.twister.desktop.stock;

import com.twister.desktop.shell.NavigationItem;
import com.twister.desktop.shell.NavigationSection;
import com.twister.domain.access.Permission;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods = false)
class SparesNavigationConfiguration {

    @Bean
    @Order(50)
    NavigationItem sparesNavigationItem() {
        return new NavigationItem(
                NavigationSection.CATALOGUES,
                "navigation.spares",
                SparesView.class,
                Permission.REFERENCES_VIEW,
                Feather.PACKAGE);
    }
}
