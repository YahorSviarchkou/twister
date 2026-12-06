package com.twister.desktop.shell;

import com.twister.desktop.access.DesktopSession;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The state of the main window and the keys of the shell itself, for everyone signed in. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ShellProperties.class)
class ShellConfiguration {

    @Bean
    SideMenuState sideMenuState(ShellProperties properties) {
        return new SideMenuState(properties.stateFile());
    }

    @Bean
    ShellAction toggleSideMenuShellAction(SideMenuState sideMenu) {
        return new ShellAction(new KeyCodeCombination(KeyCode.B, KeyCombination.SHORTCUT_DOWN), null, sideMenu::toggle);
    }

    @Bean
    ShellAction switchUserShellAction(DesktopSession session) {
        return new ShellAction(new KeyCodeCombination(KeyCode.L, KeyCombination.SHORTCUT_DOWN), null, session::lock);
    }
}
