package com.twister.fx.javafx.error;

import javafx.event.ActionEvent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;

/** A button of an alert that opens the folder of the log and leaves the alert open; Enter still closes it. */
public final class OpenLogButton {

    private OpenLogButton() {}

    public static void addTo(DialogPane pane, String text, LogLocation location) {
        pane.getButtonTypes().stream()
                .findFirst()
                .ifPresent(first -> ((Button) pane.lookupButton(first)).setDefaultButton(true));
        var open = new ButtonType(text, ButtonData.LEFT);
        pane.getButtonTypes().add(open);
        pane.lookupButton(open).addEventFilter(ActionEvent.ACTION, pressed -> {
            pressed.consume();
            location.openFolder();
        });
    }
}
