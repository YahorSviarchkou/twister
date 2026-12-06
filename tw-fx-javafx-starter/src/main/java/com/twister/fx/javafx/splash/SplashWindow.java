package com.twister.fx.javafx.splash;

import com.twister.fx.javafx.concurrent.FxThread;
import com.twister.fx.javafx.theme.ThemeManager;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** An undecorated window in the middle of the screen that polls the progress, so updates cost the start nothing. */
final class SplashWindow {

    private static final Logger log = LoggerFactory.getLogger(SplashWindow.class);

    private static final Duration REFRESH = Duration.millis(50);

    private final Stage stage;
    private final Timeline refresh;

    private SplashWindow(Stage stage, Timeline refresh) {
        this.stage = stage;
        this.refresh = refresh;
    }

    static SplashWindow show(
            SplashView view, String title, ThemeManager themes, DoubleSupplier progress, Supplier<String> status) {
        FxThread.check();
        themes.apply();
        var scene = new Scene(view.root());
        themes.style(scene);
        var stage = new Stage();
        // Transparent, so the content can round its corners; plain undecorated where the platform cannot.
        if (Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW)) {
            scene.setFill(Color.TRANSPARENT);
            stage.initStyle(StageStyle.TRANSPARENT);
        } else {
            stage.initStyle(StageStyle.UNDECORATED);
        }
        stage.setTitle(title);
        stage.setResizable(false);
        stage.setScene(scene);

        Runnable update = () -> {
            double value = progress.getAsDouble();
            if (view.progress().getProgress() != value) {
                view.progress().setProgress(value);
            }
            String text = status.get();
            if (!text.equals(view.status().getText())) {
                view.status().setText(text);
            }
        };
        update.run();
        var refresh = new Timeline(new KeyFrame(REFRESH, event -> update.run()));
        refresh.setCycleCount(Animation.INDEFINITE);
        refresh.play();
        stage.show();
        log.debug("Splash window of style {}", stage.getStyle());
        return new SplashWindow(stage, refresh);
    }

    void close() {
        refresh.stop();
        stage.hide();
    }
}
