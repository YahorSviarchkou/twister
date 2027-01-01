package com.twister.desktop.shell;

import com.twister.fx.javafx.StageReadyEvent;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.view.ViewLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ShellWindow {

    // For the first run. Later the saved window state wins.
    private static final double WIDTH = 1100;
    private static final double HEIGHT = 720;

    // The same as of the packaged program, see src/windows.
    private static final String ICON = "/images/twister.png";

    private final ViewLoader views;
    private final FxMessages messages;
    private final ThemeManager themes;

    @EventListener
    void show(StageReadyEvent event) {
        var stage = event.stage();
        stage.setTitle(messages.get("shell.title"));
        stage.getIcons().add(new Image(ShellWindow.class.getResourceAsStream(ICON)));
        var scene = new Scene(views.load(ShellView.class).root(), WIDTH, HEIGHT);
        themes.style(scene);
        stage.setScene(scene);
        stage.show();
    }
}
