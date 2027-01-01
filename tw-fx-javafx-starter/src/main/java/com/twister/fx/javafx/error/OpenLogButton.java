package com.twister.fx.javafx.error;

import javafx.event.ActionEvent;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;

/** A button of an alert that opens the folder of the log and leaves the alert open. */
public final class OpenLogButton {

    private OpenLogButton() {}

    public static void addTo(DialogPane pane, String text, LogLocation location) {
        var open = new ButtonType(text, ButtonData.LEFT);
        pane.getButtonTypes().add(open);
        pane.lookupButton(open).addEventFilter(ActionEvent.ACTION, pressed -> {
            pressed.consume();
            location.openFolder();
        });
    }
}
