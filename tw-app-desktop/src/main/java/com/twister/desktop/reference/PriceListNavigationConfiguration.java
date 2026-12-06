package com.twister.desktop.reference;

import com.twister.desktop.shell.NavigationItem;
import com.twister.desktop.shell.NavigationSection;
import com.twister.domain.access.Permission;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods = false)
class PriceListNavigationConfiguration {

    @Bean
    @Order(40)
    NavigationItem priceListNavigationItem() {
        return new NavigationItem(
                NavigationSection.CATALOGUES,
                "navigation.priceList",
                PriceListView.class,
                Permission.REFERENCES_VIEW,
                Feather.TAG);
    }
}
