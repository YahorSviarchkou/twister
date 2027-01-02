package com.twister.desktop.order.card;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.DateFields;
import com.twister.desktop.shared.ui.LocalizedDates;
import com.twister.domain.order.OrderId;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import java.time.Clock;
import java.time.LocalDate;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** The window to move the due date; see {@link DueDateDialogViewModel}. */
@FxView
public class DueDateDialog implements SuspendableDialog {

    private final DueDateDialogViewModel model;
    private final FxMessages messages;
    private final Clock clock;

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

    @FXML
    private Button cancelButton;

    public DueDateDialog(DueDateDialogViewModel model, FxMessages messages, Clock clock) {
        this.model = model;
        this.messages = messages;
        this.clock = clock;
    }

    @FXML
    void initialize() {
        var dates = new LocalizedDates(messages.locale(), clock);
        DateFields.bind(dueDate, dates, model.errorKeyProperty());
        dueDate.valueProperty().bindBidirectional(model.dueDateProperty());
        storedDueDate
                .textProperty()
                .bind(Bindings.createStringBinding(
                        () -> model.storedDueDateProperty().get() == null
                                ? ""
                                : messages.get(
                                        "dueDateDialog.current",
                                        dates.format(
                                                model.storedDueDateProperty().get())),
                        model.storedDueDateProperty()));
        storedDueDate.visibleProperty().bind(model.storedDueDateProperty().isNotNull());
        storedDueDate.managedProperty().bind(storedDueDate.visibleProperty());
        saveButton.disableProperty().bind(model.busyProperty());
        cancelButton.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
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
        // Enter reaches the default button before the picker has read what was typed.
        dueDate.commitValue();
        model.save();
    }

    @FXML
    void close() {
        if (model.busyProperty().get()) {
            return;
        }
        DialogWindow.close(root);
    }
}
