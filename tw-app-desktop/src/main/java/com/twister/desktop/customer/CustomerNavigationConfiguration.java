package com.twister.desktop.customer;

import com.twister.desktop.shell.NavigationItem;
import com.twister.desktop.shell.NavigationSection;
import com.twister.domain.access.Permission;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods = false)
class CustomerNavigationConfiguration {

    // Right after the orders: the front desk looks customers up all day.
    @Bean
    @Order(10)
    NavigationItem customersNavigationItem() {
        return new NavigationItem(
                NavigationSection.WORK,
                "navigation.customers",
                CustomersView.class,
                Permission.CUSTOMER_VIEW,
                Feather.USER);
    }
}
