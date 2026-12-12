package com.twister.desktop.shared;

import com.twister.fx.javafx.i18n.FxMessages;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableStringValue;
import javafx.scene.control.Label;

/** Labels that show the text of a message key a view model sets. */
public final class MessageLabels {

    private MessageLabels() {}

    /** Shows the text of {@code key}, nothing while it is {@code null}. */
    public static void bind(Label label, ObservableStringValue key, FxMessages messages) {
        label.textProperty()
                .bind(Bindings.createStringBinding(() -> key.get() == null ? "" : messages.get(key.get()), key));
    }

    /**
     * Like {@link #bind}, but the label takes no room while there is no message, and the dialog's window grows to fit
     * one when it appears.
     */
    public static void bindCollapsing(Label label, ObservableStringValue key, FxMessages messages) {
        bind(label, key, messages);
        label.visibleProperty().bind(label.textProperty().isNotEmpty());
        label.managedProperty().bind(label.visibleProperty());
        label.visibleProperty().addListener((observable, before, shown) -> {
            if (label.getScene() != null && label.getScene().getWindow() != null) {
                label.getScene().getWindow().sizeToScene();
            }
        });
    }
}
