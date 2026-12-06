package com.twister.desktop.intake;

import com.twister.desktop.shell.ShellAction;
import com.twister.domain.access.Permission;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// The intake has no menu entry: the orders table and the customer card open it, Ctrl+N from any screen.
@Configuration(proxyBeanMethods = false)
class IntakeShortcutConfiguration {

    @Bean
    ShellAction newOrderShellAction(IntakeOpener opener) {
        return new ShellAction(
                new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN),
                Permission.ORDER_ACCEPT,
                opener::startFromShortcut);
    }
}
