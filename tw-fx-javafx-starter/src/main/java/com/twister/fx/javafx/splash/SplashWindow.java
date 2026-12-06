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
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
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
        placeInTheCenter(stage, view.root());
        var refresh = new Timeline(new KeyFrame(REFRESH, event -> update.run()));
        refresh.setCycleCount(Animation.INDEFINITE);
        refresh.play();
        stage.show();
        log.debug("Splash window of style {}", stage.getStyle());
        return new SplashWindow(stage, refresh);
    }

    /**
     * Positions the stage before it is shown: {@link Stage#centerOnScreen()}, the default, puts windows at a third
     * of the height, and the stage has no size until it is shown.
     */
    private static void placeInTheCenter(Stage stage, Parent root) {
        // The steps of Scene.preferredSize(), which sizes the window on show: an undecorated window is as big as
        // its scene. The status text is already set, so its width counts.
        root.applyCss();
        root.autosize();
        double width = root.isResizable()
                ? root.getLayoutBounds().getWidth()
                : root.getBoundsInParent().getMaxX();
        double height = root.isResizable()
                ? root.getLayoutBounds().getHeight()
                : root.getBoundsInParent().getMaxY();
        Point2D corner = center(Screen.getPrimary().getVisualBounds(), width, height);
        stage.setX(corner.getX());
        stage.setY(corner.getY());
    }

    /** The top left corner that centers the window in {@code bounds}, or the corner of the bounds if it is bigger. */
    static Point2D center(Rectangle2D bounds, double width, double height) {
        return new Point2D(
                bounds.getMinX() + Math.max(0, (bounds.getWidth() - width) / 2),
                bounds.getMinY() + Math.max(0, (bounds.getHeight() - height) / 2));
    }

    void close() {
        refresh.stop();
        stage.hide();
    }
}
