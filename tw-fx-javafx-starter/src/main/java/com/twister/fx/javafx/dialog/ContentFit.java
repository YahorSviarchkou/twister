package com.twister.fx.javafx.dialog;

import java.util.Comparator;
import java.util.function.DoubleConsumer;
import javafx.beans.value.ObservableDoubleValue;
import javafx.geometry.Orientation;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;

/**
 * Keeps a window from getting smaller than its content needs, within the screen. A wrapped text needs more height the
 * narrower the window is, and a part that a window shows later needs room too: both grow the window instead of cutting
 * texts off with "…". The window stays resizable above that, and the owner may move it anywhere.
 *
 * <p>The window never gets smaller than the minimum size of its root, at the current width; a wrapped label counts its
 * whole text there only with {@code minHeight="-Infinity"}. When the preferred height of the root grows, the window
 * grows to it: {@code sizeToScene()} from a listener of {@code visible} runs before {@code managed} follows and keeps
 * the old height. When it opens and when this resizes it, and only then, the window is fitted into the screen it is
 * mostly on: a window the owner moved stays where it is.
 */
final class ContentFit {

    // Sizes come back from the platform rounded; setting an equal value again would take another pulse, and so on.
    private static final double EPSILON = 0.5;

    private final Stage stage;
    private final Scene scene;
    private double frameWidth = Double.NaN;
    private double frameHeight = Double.NaN;
    private double lastPreferred = Double.NaN;

    private ContentFit(Stage stage) {
        this.stage = stage;
        this.scene = stage.getScene();
    }

    /** Call before the stage is shown; sizes apply from its first layout on. */
    static void keep(Stage stage) {
        var fit = new ContentFit(stage);
        // After CSS and layout, when the sizes of the content are known; a change here takes another pulse.
        stage.getScene().addPostLayoutPulseListener(fit::fit);
    }

    private void fit() {
        if (!stage.isShowing()
                || Double.isNaN(stage.getWidth())
                || Double.isNaN(stage.getHeight())
                || scene.getWidth() <= 0) {
            return;
        }
        boolean opening = Double.isNaN(frameWidth);
        if (opening) {
            // Once, as shown: later the platform may report the window resized before the scene.
            frameWidth = stage.getWidth() - scene.getWidth();
            frameHeight = stage.getHeight() - scene.getHeight();
        }
        Parent root = scene.getRoot();
        double width = root.getContentBias() == Orientation.HORIZONTAL ? scene.getWidth() : -1;
        double preferred = root.prefHeight(width);
        boolean grown = opening || preferred > lastPreferred + EPSILON;
        lastPreferred = preferred;
        Rectangle2D screen = screenOf(stage);
        double heightBefore = stage.getHeight();
        double widthBefore = stage.getWidth();

        // A minimum above the current size makes the stage grow to it.
        update(
                stage.minWidthProperty(),
                Math.min(root.minWidth(-1) + frameWidth, screen.getWidth()),
                stage::setMinWidth);
        update(
                stage.minHeightProperty(),
                Math.min(root.minHeight(width) + frameHeight, screen.getHeight()),
                stage::setMinHeight);
        if (grown) {
            double height = Math.min(Math.max(stage.getHeight(), preferred + frameHeight), screen.getHeight());
            update(stage.heightProperty(), height, stage::setHeight);
            update(stage.widthProperty(), Math.min(stage.getWidth(), screen.getWidth()), stage::setWidth);
        }
        // Only a window this pass resized is moved: the preferred height also rises when the owner narrows the
        // window, and the window the owner placed stays where it is.
        boolean resized = Math.abs(stage.getHeight() - heightBefore) > EPSILON
                || Math.abs(stage.getWidth() - widthBefore) > EPSILON;
        if (!opening && !resized) {
            return;
        }
        update(
                stage.xProperty(),
                within(stage.getX(), stage.getWidth(), screen.getMinX(), screen.getMaxX()),
                stage::setX);
        update(
                stage.yProperty(),
                within(stage.getY(), stage.getHeight(), screen.getMinY(), screen.getMaxY()),
                stage::setY);
    }

    private static void update(ObservableDoubleValue current, double value, DoubleConsumer set) {
        if (Math.abs(current.get() - value) > EPSILON) {
            set.accept(value);
        }
    }

    private static double within(double position, double size, double min, double max) {
        return Math.max(min, Math.min(position, max - size));
    }

    /** The screen the window is mostly on. */
    private static Rectangle2D screenOf(Stage stage) {
        var window = new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
        return Screen.getScreens().stream()
                .filter(screen -> overlap(screen.getBounds(), window) > 0)
                .max(Comparator.comparingDouble(screen -> overlap(screen.getBounds(), window)))
                .orElseGet(Screen::getPrimary)
                .getVisualBounds();
    }

    private static double overlap(Rectangle2D screen, Rectangle2D window) {
        double width = Math.min(screen.getMaxX(), window.getMaxX()) - Math.max(screen.getMinX(), window.getMinX());
        double height = Math.min(screen.getMaxY(), window.getMaxY()) - Math.max(screen.getMinY(), window.getMinY());
        return width > 0 && height > 0 ? width * height : 0;
    }
}
