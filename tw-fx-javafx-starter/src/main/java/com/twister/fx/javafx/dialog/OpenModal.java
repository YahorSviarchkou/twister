package com.twister.fx.javafx.dialog;

import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

/** One modal window and the wait for it, which goes on while the window is suspended. */
final class OpenModal {

    private final Stage stage;
    private final Object controller;
    private boolean suspended;
    private boolean waiting;
    private boolean over;

    OpenModal(Stage stage, Object controller) {
        this.stage = stage;
        this.controller = controller;
    }

    /** As {@link Stage#showAndWait}, except that a suspended window does not end the wait. */
    void showAndWait() {
        if (!Platform.canStartNestedEventLoop()) {
            throw new IllegalStateException("A dialog cannot wait during animation or layout");
        }
        stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, hidden -> {
            if (!suspended) {
                end();
            }
        });
        stage.show();
        if (!over) {
            waiting = true;
            Platform.enterNestedEventLoop(this);
        }
    }

    boolean isSuspendable() {
        return controller instanceof SuspendableDialog;
    }

    void suspend() {
        if (!suspended) {
            ((SuspendableDialog) controller).suspending();
            suspended = true;
        }
    }

    void resume() {
        if (suspended) {
            suspended = false;
            stage.show();
        }
    }

    void hide() {
        stage.hide();
    }

    /** Ends the wait whether the window is on the screen or suspended. */
    void close() {
        suspended = false;
        stage.hide();
        end();
    }

    boolean isSuspended() {
        return suspended;
    }

    private void end() {
        if (over) {
            return;
        }
        over = true;
        if (waiting) {
            Platform.exitNestedEventLoop(this, null);
        }
    }
}
