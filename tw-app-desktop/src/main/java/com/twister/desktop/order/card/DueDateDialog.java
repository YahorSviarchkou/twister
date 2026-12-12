package com.twister.desktop.order.card;

import com.twister.desktop.shared.MessageLabels;
import com.twister.domain.order.OrderId;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/** The window to move the due date; see {@link DueDateDialogViewModel}. */
@FxView
public class DueDateDialog {

    private final DueDateDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private DatePicker dueDate;

    @FXML
    private Label storedDueDate;

    @FXML
    private Label error;

    @FXML
    private Button saveButton;

    public DueDateDialog(DueDateDialogViewModel model, FxMessages messages) {
        this.model = model;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        // The picker formats in the JVM's language otherwise, not in the one selected in Twister.
        var format = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(messages.locale());
        dueDate.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return date == null ? "" : format.format(date);
            }

            @Override
            public LocalDate fromString(String text) {
                if (text == null || text.isBlank()) {
                    return null;
                }
                try {
                    return LocalDate.parse(text.strip(), format);
                } catch (DateTimeParseException notADate) {
                    return null;
                }
            }
        });
        dueDate.valueProperty().bindBidirectional(model.dueDateProperty());
        storedDueDate
                .textProperty()
                .bind(Bindings.createStringBinding(
                        () -> model.storedDueDateProperty().get() == null
                                ? ""
                                : messages.get(
                                        "dueDateDialog.current",
                                        format.format(
                                                model.storedDueDateProperty().get())),
                        model.storedDueDateProperty()));
        storedDueDate.visibleProperty().bind(model.storedDueDateProperty().isNotNull());
        storedDueDate.managedProperty().bind(storedDueDate.visibleProperty());
        saveButton.disableProperty().bind(model.busyProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
    }

    public void prepare(OrderId id, LocalDate current) {
        model.prepare(id, current);
    }

    /** The window stays open with the chosen date and the message; the action refreshes what is behind it. */
    public void whenChangedMeanwhile(Runnable action) {
        model.whenChangedMeanwhile(action);
    }

    /** Whether the date was stored before the window closed. */
    public boolean saved() {
        return model.savedProperty().get();
    }

    @FXML
    void save() {
        model.save();
    }

    @FXML
    void close() {
        root.getScene().getWindow().hide();
    }
}
