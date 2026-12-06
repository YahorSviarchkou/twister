package com.twister.desktop.intake;

import com.twister.desktop.shell.NavigationItem;
import com.twister.domain.access.Permission;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import org.kordamp.ikonli.feather.Feather;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods = false)
class IntakeNavigationConfiguration {

    // After the orders and the customers: intake is what the desk does most.
    @Bean
    @Order(20)
    NavigationItem intakeNavigationItem() {
        return new NavigationItem(
                "navigation.intake",
                IntakeView.class,
                Permission.ORDER_ACCEPT,
                Feather.FILE_PLUS,
                new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN));
    }
}
