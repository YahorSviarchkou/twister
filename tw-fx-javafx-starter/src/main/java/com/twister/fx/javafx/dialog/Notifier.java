package com.twister.fx.javafx.dialog;

import atlantafx.base.theme.Styles;
import com.twister.fx.javafx.concurrent.FxThread;
import com.twister.fx.javafx.i18n.FxMessages;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.value.ChangeListener;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.PopupWindow.AnchorLocation;
import javafx.stage.Window;
import lombok.extern.slf4j.Slf4j;

/**
 * Short messages in a corner of the active window ({@link CountdownNotification}). News and successes leave by
 * themselves, with a bar showing the time left; warnings and errors stay until they are closed, so that a refused
 * change is not taken for a stored one. Works from any thread.
 */
@Slf4j
public class Notifier {

    private static final int MAX_VISIBLE = 5;
    private static final double MAX_WIDTH = 420; // text wraps and the height follows it
    private static final double MARGIN = 16;
    private static final double SPACING = 8;

    private final FxMessages messages;
    private final Duration visibleFor;
    private final List<CountdownNotification> shown = new ArrayList<>();
    // Created on first use: the bean appears before the FX thread may be used.
    private Popup popup;
    private VBox stack;
    private Window followed;
    private final ChangeListener<Number> moved = (observable, before, now) -> moved();

    public Notifier(FxMessages messages, Duration visibleFor) {
        this.messages = messages;
        this.visibleFor = visibleFor;
    }

    public void info(String key, Object... args) {
        post(Styles.ACCENT, messages.get(key, args), visibleFor);
    }

    public void success(String key, Object... args) {
        post(Styles.SUCCESS, messages.get(key, args), visibleFor);
    }

    public void warning(String key, Object... args) {
        post(Styles.WARNING, messages.get(key, args), null);
    }

    public void error(String key, Object... args) {
        post(Styles.DANGER, messages.get(key, args), null);
    }

    /** Closes the warnings and errors on screen, as when another person takes over. */
    public void dismissErrors() {
        FxThread.run(() -> shown().stream().filter(CountdownNotification::stays).forEach(this::dismiss));
    }

    /** The notifications on screen, the oldest first. Read on the FX thread. */
    List<CountdownNotification> shown() {
        return List.copyOf(shown);
    }

    private void post(String style, String text, Duration time) {
        FxThread.run(() -> ActiveWindow.find()
                .ifPresentOrElse(
                        owner -> show(owner, style, text, time),
                        () -> log.info("No window to show the notification on: {}", text)));
    }

    private void show(Window owner, String style, String text, Duration time) {
        if (popup == null) {
            stack = new VBox(SPACING);
            popup = new Popup();
            popup.setHideOnEscape(false);
            popup.setAnchorLocation(AnchorLocation.WINDOW_BOTTOM_RIGHT);
            popup.getContent().add(stack);
            // A dialog that closes takes the popup with it, but not what nobody has read yet.
            popup.setOnHidden(event -> Platform.runLater(this::showAgain));
        }

        // The same problem again is one message, not a pile of them.
        shown().stream()
                .filter(before -> before.stays() && before.says(style, text))
                .forEach(this::dismiss);
        if (shown.size() >= MAX_VISIBLE) {
            // Only news gives way: nobody may have read the errors yet.
            shown.stream().filter(before -> !before.stays()).findFirst().ifPresent(this::dismiss);
        }
        var notification = new CountdownNotification(style, text, time, MAX_WIDTH, this::dismiss);
        shown.add(notification);
        stack.getChildren().add(notification.node());

        place(owner);
        notification.start();
    }

    private void showAgain() {
        if (!shown.isEmpty() && !popup.isShowing()) {
            ActiveWindow.find().ifPresent(this::place);
        }
    }

    private void place(Window owner) {
        if (!popup.isShowing() || popup.getOwnerWindow() != owner) {
            popup.hide();
            follow(owner);
            popup.show(owner, right(owner), bottom(owner));
        } else {
            popup.setAnchorX(right(owner));
            popup.setAnchorY(bottom(owner));
        }
    }

    // A message that stays has to keep its corner while the window is moved or resized.
    private void follow(Window owner) {
        if (followed == owner) {
            return;
        }
        if (followed != null) {
            bounds(followed).forEach(bound -> bound.removeListener(moved));
        }
        followed = owner;
        if (owner != null) {
            bounds(owner).forEach(bound -> bound.addListener(moved));
        }
    }

    private void moved() {
        if (popup.isShowing() && popup.getOwnerWindow() == followed) {
            popup.setAnchorX(right(followed));
            popup.setAnchorY(bottom(followed));
        }
    }

    private static List<ReadOnlyDoubleProperty> bounds(Window window) {
        return List.of(window.xProperty(), window.yProperty(), window.widthProperty(), window.heightProperty());
    }

    private static double right(Window owner) {
        return owner.getX() + owner.getWidth() - MARGIN;
    }

    private static double bottom(Window owner) {
        return owner.getY() + owner.getHeight() - MARGIN;
    }

    /** The one way out, so that the clock of a notification never outlives it. */
    private void dismiss(CountdownNotification notification) {
        notification.stop();
        if (shown.remove(notification)) {
            stack.getChildren().remove(notification.node());
        }
        if (shown.isEmpty()) {
            popup.hide();
            follow(null);
        }
    }
}
