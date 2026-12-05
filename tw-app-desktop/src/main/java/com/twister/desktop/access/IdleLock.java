package com.twister.desktop.access;

import com.twister.fx.javafx.StageReadyEvent;
import java.util.List;
import javafx.animation.PauseTransition;
import javafx.collections.ListChangeListener;
import javafx.event.EventHandler;
import javafx.scene.input.InputEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Locks the app after {@code twister.access.idle-lock} without keyboard or mouse input in any of its windows, so the
 * next person at the PC cannot act under the name of the last one (tw-docs/adr/0010).
 */
@Component
class IdleLock {

    private final DesktopSession session;
    private final java.time.Duration idle;
    private PauseTransition timer;

    IdleLock(DesktopSession session, AccessProperties properties) {
        this.session = session;
        this.idle = properties.idleLock();
    }

    @EventListener
    void start(StageReadyEvent event) {
        if (idle.isZero()) {
            return;
        }
        timer = new PauseTransition(Duration.millis(idle.toMillis()));
        timer.setOnFinished(finished -> lock());
        EventHandler<InputEvent> activity = input -> timer.playFromStart();
        // Dialogs are windows of their own, so input there counts too.
        Window.getWindows().forEach(window -> window.addEventFilter(InputEvent.ANY, activity));
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(window -> window.addEventFilter(InputEvent.ANY, activity));
            }
        });
        timer.playFromStart();
    }

    private void lock() {
        if (session.signedIn().isEmpty()) {
            return;
        }
        // Dialogs left open would show the last person's data over the sign-in screen.
        List<Window> owned = Window.getWindows().stream()
                .filter(window -> window instanceof Stage stage && stage.getOwner() != null)
                .toList();
        owned.forEach(Window::hide);
        session.lock();
    }
}
