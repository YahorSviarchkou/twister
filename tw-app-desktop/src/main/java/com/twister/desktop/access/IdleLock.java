package com.twister.desktop.access;

import com.twister.fx.javafx.StageReadyEvent;
import com.twister.fx.javafx.dialog.Dialogs;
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
 * next person at the PC cannot act under the name of the last one (tw-docs/adr/0010). Only in PIN mode: without a PIN
 * the next person could pick any name anyway.
 */
@Component
class IdleLock {

    private final DesktopSession session;
    private final SignInModeState modes;
    private final Dialogs dialogs;
    private final java.time.Duration idle;
    private PauseTransition timer;

    IdleLock(DesktopSession session, SignInModeState modes, Dialogs dialogs, AccessProperties properties) {
        this.session = session;
        this.modes = modes;
        this.dialogs = dialogs;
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
        // Back in PIN mode the wait starts again; without a PIN there is nothing to wait for.
        modes.modeProperty().addListener((observable, before, now) -> {
            if (modes.locksWhenIdle()) {
                timer.playFromStart();
            } else {
                timer.stop();
            }
        });
    }

    /** Whether the time without input locks the app now: someone is signed in and the mode asks for it. */
    boolean due() {
        return session.signedIn().isPresent() && modes.locksWhenIdle();
    }

    private void lock() {
        if (!due()) {
            return;
        }
        // Dialogs left open would show the last person's data over the sign-in screen. Those with input come back for
        // the same person; the shell decides.
        dialogs.suspend();
        List<Window> owned = Window.getWindows().stream()
                .filter(window -> window instanceof Stage stage && stage.getOwner() != null)
                .toList();
        owned.forEach(Window::hide);
        session.lock();
    }
}
