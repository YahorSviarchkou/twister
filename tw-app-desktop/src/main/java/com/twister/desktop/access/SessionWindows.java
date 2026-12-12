package com.twister.desktop.access;

import javafx.beans.InvalidationListener;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * Windows that show one person's secrets: they close when someone signs in or out, and forget what they showed once
 * closed. The listener on the session lives only while the window is shown, so a closed window is not kept by it.
 */
final class SessionWindows {

    private SessionWindows() {}

    /** Watches the window the root is shown in, whenever it gets one. */
    static void closeOnSessionChange(Node root, DesktopSession session, Runnable forget) {
        root.sceneProperty().addListener((observable, before, scene) -> watch(scene, session, forget));
        watch(root.getScene(), session, forget);
    }

    private static void watch(Scene scene, DesktopSession session, Runnable forget) {
        if (scene == null) {
            return;
        }
        scene.windowProperty().addListener((observable, before, window) -> guard(window, session, forget));
        guard(scene.getWindow(), session, forget);
    }

    private static void guard(Window window, DesktopSession session, Runnable forget) {
        if (window == null) {
            return;
        }
        InvalidationListener close = changed -> window.hide();
        window.addEventHandler(
                WindowEvent.WINDOW_SHOWN, shown -> session.generationProperty().addListener(close));
        window.addEventHandler(WindowEvent.WINDOW_HIDDEN, hidden -> {
            session.generationProperty().removeListener(close);
            forget.run();
        });
        if (window.isShowing()) {
            session.generationProperty().addListener(close);
        }
    }
}
