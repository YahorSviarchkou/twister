package com.twister.fx.javafx.dialog;

import atlantafx.base.controls.Notification;
import atlantafx.base.theme.Styles;
import java.time.Duration;
import java.util.function.Consumer;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;

/**
 * One notification of the {@link Notifier} with a thin bar along its bottom edge that shrinks toward the left edge
 * while the notification is shown. The bar's animation is its only clock: when it runs out, the notification is
 * dismissed. The mouse over the notification holds the clock. One without a time has no bar and stays until it is
 * closed.
 */
final class CountdownNotification {

    static final String BAR_STYLE_CLASS = "notification-countdown";
    private static final String STYLESHEET = "notifier.css";
    private static final double BAR_HEIGHT = 3;
    // AtlantaFX draws the notification as a 1px border with a 4px radius: the bar stays inside the border.
    private static final double BORDER = 1;
    private static final double RADIUS = 4;

    private final String kind;
    private final String text;
    private final StackPane root;
    private final Region bar;
    private final Timeline countdown;

    /**
     * @param kind the AtlantaFX style class of the kind ({@link Styles#ACCENT}, {@link Styles#SUCCESS}, …), for the
     *     notification and its bar
     * @param visibleFor {@code null} for a notification that stays until it is closed
     * @param dismiss called once the time runs out or the close button is clicked
     */
    CountdownNotification(
            String kind, String text, Duration visibleFor, double maxWidth, Consumer<CountdownNotification> dismiss) {
        var notification = new Notification(text);
        notification.getStyleClass().addAll(kind, Styles.ELEVATED_1);
        notification.setMaxWidth(maxWidth);
        notification.setOnClose(event -> dismiss.accept(this));
        root = new StackPane(notification);
        root.setMaxWidth(maxWidth);
        this.kind = kind;
        this.text = text;
        if (visibleFor == null) {
            bar = null;
            countdown = null;
            return;
        }

        bar = new Region();
        bar.getStyleClass().addAll(BAR_STYLE_CLASS, kind);
        bar.setMinHeight(BAR_HEIGHT);
        bar.setPrefHeight(BAR_HEIGHT);
        bar.setMaxHeight(BAR_HEIGHT);
        bar.setMaxWidth(Double.MAX_VALUE);
        // A transform, not a width, so that the animation never lays the notification out again.
        var remaining = new Scale(1, 1, 0, 0);
        bar.getTransforms().add(remaining);

        // The clip sits on a still track rather than on the bar, whose scale would squeeze the rounded corner, or on
        // the notification, whose shadow it would cut off.
        var track = new StackPane(bar);
        track.setAlignment(Pos.BOTTOM_LEFT);
        track.setPadding(new Insets(BORDER));
        track.setMouseTransparent(true);
        var clip = new Rectangle(BORDER, BORDER, 0, 0);
        clip.setArcWidth(2 * (RADIUS - BORDER));
        clip.setArcHeight(2 * (RADIUS - BORDER));
        clip.widthProperty().bind(track.widthProperty().subtract(2 * BORDER));
        clip.heightProperty().bind(track.heightProperty().subtract(2 * BORDER));
        track.setClip(clip);

        root.getChildren().add(track);
        root.getStylesheets()
                .add(CountdownNotification.class.getResource(STYLESHEET).toExternalForm());
        root.setOnMouseEntered(event -> hold());
        root.setOnMouseExited(event -> resume());

        countdown = new Timeline(
                new KeyFrame(javafx.util.Duration.ZERO, new KeyValue(remaining.xProperty(), 1)),
                new KeyFrame(
                        javafx.util.Duration.millis(visibleFor.toMillis()),
                        new KeyValue(remaining.xProperty(), 0, Interpolator.LINEAR)));
        countdown.setOnFinished(event -> dismiss.accept(this));
    }

    Node node() {
        return root;
    }

    /** Whether it stays until it is closed. */
    boolean stays() {
        return countdown == null;
    }

    boolean says(String otherKind, String otherText) {
        return kind.equals(otherKind) && text.equals(otherText);
    }

    void start() {
        if (countdown != null) {
            countdown.playFromStart();
        }
    }

    void stop() {
        if (countdown != null) {
            countdown.stop();
        }
    }

    Region bar() {
        return bar;
    }

    Animation countdown() {
        return countdown;
    }

    private void hold() {
        if (countdown.getStatus() == Animation.Status.RUNNING) {
            countdown.pause();
        }
    }

    private void resume() {
        // A stopped clock stays stopped: the notification is already gone.
        if (countdown.getStatus() == Animation.Status.PAUSED) {
            countdown.play();
        }
    }
}
