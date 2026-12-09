package com.twister.desktop.shared.ui;

import javafx.beans.value.ObservableBooleanValue;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * Keeps a dialog's window open while its work runs: the window's own close button and the system's close shortcut do
 * nothing then. The dialog disables its buttons through the same flag.
 */
public final class BusyWindow {

    private BusyWindow() {}

    /** Watches the window the node is shown in, whenever it gets one. */
    public static void holdOpenWhile(Node root, ObservableBooleanValue busy) {
        root.sceneProperty().addListener((observable, before, scene) -> watch(scene, busy));
        watch(root.getScene(), busy);
    }

    private static void watch(Scene scene, ObservableBooleanValue busy) {
        if (scene == null) {
            return;
        }
        scene.windowProperty().addListener((observable, before, window) -> guard(window, busy));
        guard(scene.getWindow(), busy);
    }

    private static void guard(Window window, ObservableBooleanValue busy) {
        if (window != null) {
            window.addEventFilter(WindowEvent.WINDOW_CLOSE_REQUEST, request -> {
                if (busy.get()) {
                    request.consume();
                }
            });
        }
    }
}
