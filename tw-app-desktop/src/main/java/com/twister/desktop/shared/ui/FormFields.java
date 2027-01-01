package com.twister.desktop.shared.ui;

import com.twister.desktop.shared.MessageLabels;
import com.twister.fx.javafx.i18n.FxMessages;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.ObjectBinding;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Displays required fields, missing-field summaries and save errors for a form. */
public final class FormFields {

    private static final PseudoClass DANGER = PseudoClass.getPseudoClass("danger");

    private final FxMessages messages;
    private final StringProperty errorKey;
    private final Function<String, Node> route;

    public FormFields(FxMessages messages, Label generalError, StringProperty errorKey, Function<String, Node> route) {
        this.messages = messages;
        this.errorKey = errorKey;
        this.route = route;
        MessageLabels.bind(
                generalError,
                Bindings.createStringBinding(() -> errorField() == null ? errorKey.get() : null, errorKey),
                messages);
        collapseWhenEmpty(generalError);
    }

    public void field(Label label, TextInputControl control) {
        field(label, control, control.textProperty());
    }

    /** The control sits in a VBox so its error can appear directly below it. */
    public void field(Label label, Node control, ObservableValue<?>... edits) {
        field(label, control, control, edits);
    }

    /** For a control that shares a row with others: the row sits in a VBox and the error appears below the row. */
    public void field(Label label, Node control, Node row, ObservableValue<?>... edits) {
        label.setLabelFor(control);
        var error = new Label();
        error.getStyleClass().add("tw-error");
        error.setWrapText(true);
        error.setMinHeight(Region.USE_PREF_SIZE);
        var parent = (VBox) row.getParent();
        parent.getChildren().add(parent.getChildren().indexOf(row) + 1, error);
        MessageLabels.bind(
                error,
                Bindings.createStringBinding(() -> errorField() == control ? errorKey.get() : null, errorKey),
                messages);
        collapseWhenEmpty(error);
        error.visibleProperty()
                .addListener((observable, before, shown) -> control.pseudoClassStateChanged(DANGER, shown));
        control.pseudoClassStateChanged(DANGER, error.isVisible());
        for (ObservableValue<?> edit : edits) {
            edit.addListener((observable, before, value) -> {
                if (errorField() == control) {
                    errorKey.set(null);
                }
            });
        }
    }

    private Node errorField() {
        String key = errorKey.get();
        return key == null ? null : route.apply(key);
    }

    public void required(Label label) {
        var marker = requiredMarker(label);
        label.setGraphic(marker);
        label.accessibleTextProperty()
                .bind(label.textProperty().map(text -> messages.get("form.required.accessible", text)));
    }

    public void required(Label label, ObservableValue<Boolean> required) {
        var marker = requiredMarker(label);
        label.graphicProperty().bind(required.map(on -> on ? marker : null));
        label.accessibleTextProperty()
                .bind(Bindings.createStringBinding(
                        () -> required.getValue()
                                ? messages.get("form.required.accessible", label.getText())
                                : label.getText(),
                        required,
                        label.textProperty()));
    }

    private Label requiredMarker(Label label) {
        var marker = new Label(messages.get("form.required.marker"));
        marker.getStyleClass().add("tw-required");
        label.setContentDisplay(ContentDisplay.RIGHT);
        return marker;
    }

    /** The button waits for the missing fields and while the form is being stored. */
    public void submit(
            Button button,
            Label stillNeeded,
            ObservableValue<List<String>> missingFields,
            ObservableBooleanValue busy) {
        button.disableProperty()
                .bind(Bindings.createBooleanBinding(
                        () -> busy.get() || !missingFields.getValue().isEmpty(), busy, missingFields));
        stillNeeded(button, stillNeeded, missingFields);
    }

    /**
     * Lists the missing fields only, for a button that other states disable as well. The button's accessible help
     * repeats the list, so a screen reader tells why the button is disabled.
     */
    public void stillNeeded(Button button, Label stillNeeded, ObservableValue<List<String>> missingFields) {
        stillNeeded.textProperty().bind(missingFields.map(keys -> {
            if (keys.isEmpty()) {
                return "";
            }
            String names = keys.stream().map(messages::get).collect(Collectors.joining(", "));
            return messages.get("form.stillNeeded", names);
        }));
        button.accessibleHelpProperty().bind(stillNeeded.textProperty().map(text -> text.isEmpty() ? null : text));
        collapseWhenEmpty(stillNeeded);
    }

    private static void collapseWhenEmpty(Label label) {
        label.visibleProperty().bind(label.textProperty().isNotEmpty());
        label.managedProperty().bind(label.visibleProperty());
    }

    public record RequiredField(String shortLabelKey, ObservableValue<Boolean> missing) {}

    public static ObjectBinding<List<String>> missingFields(RequiredField... fields) {
        Observable[] dependencies =
                Arrays.stream(fields).map(RequiredField::missing).toArray(Observable[]::new);
        return Bindings.createObjectBinding(
                () -> Arrays.stream(fields)
                        .filter(field -> field.missing().getValue())
                        .map(RequiredField::shortLabelKey)
                        .toList(),
                dependencies);
    }
}
