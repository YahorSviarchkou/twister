package com.twister.desktop.order;

import com.twister.desktop.shell.NavigationItem;
import com.twister.desktop.shell.NavigationSection;
import com.twister.domain.access.Permission;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods = false)
class OrderNavigationConfiguration {

    // First: every role reads orders, so this is where everyone lands after sign-in.
    @Bean
    @Order(0)
    NavigationItem ordersNavigationItem() {
        return new NavigationItem(
                NavigationSection.WORK,
                "navigation.orders",
                OrdersView.class,
                Permission.ORDER_VIEW,
                Feather.CLIPBOARD);
    }
}
