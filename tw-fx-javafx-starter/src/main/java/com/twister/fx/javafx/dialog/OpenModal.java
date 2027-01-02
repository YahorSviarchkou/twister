package com.twister.fx.javafx.dialog;

import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

/** One modal window and the wait for it, which goes on while the window is suspended. */
final class OpenModal {

    private final Stage stage;
    private final Object controller;
    private boolean suspended;
    private boolean finished;
    private boolean discarded;
    private boolean waiting;
    private boolean over;

    OpenModal(Stage stage, Object controller) {
        this.stage = stage;
        this.controller = controller;
        stage.getProperties().put(OpenModal.class, this);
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
            if (finished) {
                end();
            } else {
                stage.show();
            }
        }
    }

    /**
     * The dialog closes itself. Out of sight it only notes that: whoever opened it may go on with another window, which
     * must wait until the person is back.
     */
    void finish() {
        if (suspended) {
            finished = true;
        } else {
            stage.hide();
        }
    }

    /** Whether the wait ended while the window was suspended, so that its person never came back to it. */
    boolean isDiscarded() {
        return discarded;
    }

    void hide() {
        stage.hide();
    }

    /** Ends the wait whether the window is on the screen or suspended. */
    void close() {
        discarded = suspended;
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
