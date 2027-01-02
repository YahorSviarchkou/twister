package com.twister.fx.javafx.dialog;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Window;

/** How a dialog closes its own window, also when its work ends after the window went out of sight. */
public final class DialogWindow {

    private DialogWindow() {}

    /**
     * Closes the window of the dialog this node belongs to. A dialog that is {@linkplain Dialogs#suspend suspended}
     * will not come back, and one that is over already stays so: a late answer may find it in either state.
     */
    public static void close(Node node) {
        Scene scene = node.getScene();
        Window window = scene == null ? null : scene.getWindow();
        if (window == null) {
            return;
        }
        if (window.getProperties().get(OpenModal.class) instanceof OpenModal modal) {
            modal.finish();
        } else {
            window.hide();
        }
    }
}
