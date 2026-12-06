package com.twister.fx.javafx.dialog;

import atlantafx.base.theme.Styles;
import com.twister.fx.javafx.concurrent.FxThread;
import com.twister.fx.javafx.i18n.FxMessages;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.PopupWindow.AnchorLocation;
import javafx.stage.Window;
import lombok.extern.slf4j.Slf4j;

/**
 * Short messages in a corner of the active window that leave by themselves, each with a bar showing the time left
 * ({@link CountdownNotification}). Works from any thread.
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

    public Notifier(FxMessages messages, Duration visibleFor) {
        this.messages = messages;
        this.visibleFor = visibleFor;
    }

    public void info(String key, Object... args) {
        post(Styles.ACCENT, messages.get(key, args));
    }

    public void success(String key, Object... args) {
        post(Styles.SUCCESS, messages.get(key, args));
    }

    public void warning(String key, Object... args) {
        post(Styles.WARNING, messages.get(key, args));
    }

    public void error(String key, Object... args) {
        post(Styles.DANGER, messages.get(key, args));
    }

    /** The notifications on screen, the oldest first. Read on the FX thread. */
    List<CountdownNotification> shown() {
        return List.copyOf(shown);
    }

    private void post(String style, String text) {
        FxThread.run(() -> ActiveWindow.find()
                .ifPresentOrElse(
                        owner -> show(owner, style, text),
                        () -> log.info("No window to show the notification on: {}", text)));
    }

    private void show(Window owner, String style, String text) {
        if (popup == null) {
            stack = new VBox(SPACING);
            popup = new Popup();
            popup.setHideOnEscape(false);
            popup.setAnchorLocation(AnchorLocation.WINDOW_BOTTOM_RIGHT);
            popup.getContent().add(stack);
        }

        if (shown.size() >= MAX_VISIBLE) {
            dismiss(shown.getFirst());
        }
        var notification = new CountdownNotification(style, text, visibleFor, MAX_WIDTH, this::dismiss);
        shown.add(notification);
        stack.getChildren().add(notification.node());

        double right = owner.getX() + owner.getWidth() - MARGIN;
        double bottom = owner.getY() + owner.getHeight() - MARGIN;
        if (popup.isShowing() && popup.getOwnerWindow() == owner) {
            popup.setAnchorX(right);
            popup.setAnchorY(bottom);
        } else {
            popup.hide();
            popup.show(owner, right, bottom);
        }
        notification.start();
    }

    /** The one way out, so that the clock of a notification never outlives it. */
    private void dismiss(CountdownNotification notification) {
        notification.stop();
        if (shown.remove(notification)) {
            stack.getChildren().remove(notification.node());
        }
        if (shown.isEmpty()) {
            popup.hide();
        }
    }
}
