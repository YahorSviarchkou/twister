package com.twister.fx.javafx.dialog;

import javafx.geometry.Orientation;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;

/**
 * Keeps a window from getting smaller than its content needs, within the screen. A wrapped text needs more height the
 * narrower the window is, and a part that a window shows later needs room too: both grow the window instead of cutting
 * texts off with "…". The window stays resizable above that.
 *
 * <p>The window never gets smaller than the minimum size of its root, at the current width; a wrapped label counts its
 * whole text there only with {@code minHeight="-Infinity"}. When the preferred height of the root grows, the window
 * grows to it: {@code sizeToScene()} from a listener of {@code visible} runs before {@code managed} follows and keeps
 * the old height.
 */
final class ContentFit {

    private ContentFit() {}

    /** Call before the stage is shown; sizes apply from its first layout on. */
    static void keep(Stage stage) {
        Scene scene = stage.getScene();
        var lastPreferred = new double[] {Double.NaN};
        // After CSS and layout, when the sizes of the content are known; a change here takes another pulse.
        scene.addPostLayoutPulseListener(() -> {
            if (!stage.isShowing() || Double.isNaN(stage.getWidth()) || Double.isNaN(stage.getHeight())) {
                return;
            }
            lastPreferred[0] = fit(stage, scene, lastPreferred[0]);
        });
    }

    private static double fit(Stage stage, Scene scene, double lastPreferred) {
        Parent root = scene.getRoot();
        double frameWidth = stage.getWidth() - scene.getWidth();
        double frameHeight = stage.getHeight() - scene.getHeight();
        double width = root.getContentBias() == Orientation.HORIZONTAL ? scene.getWidth() : -1;
        Rectangle2D screen = screenOf(stage);

        stage.setMinWidth(Math.min(root.minWidth(-1) + frameWidth, screen.getWidth()));
        stage.setMinHeight(Math.min(root.minHeight(width) + frameHeight, screen.getHeight()));

        double preferred = root.prefHeight(width);
        if (!(preferred <= lastPreferred) && scene.getHeight() < preferred) {
            double height = Math.min(preferred + frameHeight, screen.getHeight());
            if (height > stage.getHeight()) {
                stage.setHeight(height);
            }
        }
        // Grown past the bottom of the screen: moved up, so that the buttons below stay in sight.
        double overflow = stage.getY() + stage.getHeight() - screen.getMaxY();
        if (overflow > 0) {
            stage.setY(Math.max(screen.getMinY(), stage.getY() - overflow));
        }
        return preferred;
    }

    private static Rectangle2D screenOf(Stage stage) {
        return Screen.getScreensForRectangle(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight()).stream()
                .findFirst()
                .orElseGet(Screen::getPrimary)
                .getVisualBounds();
    }
}
