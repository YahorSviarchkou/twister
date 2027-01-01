package com.twister.desktop.order.card;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.order.OrderId;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.order.OrderCard;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

/** The window to record that the customer declined extra work; see {@link DeclineExtraWorkDialogViewModel}. */
@FxView
public class DeclineExtraWorkDialog implements SuspendableDialog {

    private final DeclineExtraWorkDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private Label service;

    @FXML
    private Label total;

    @FXML
    private TextArea note;

    @FXML
    private Label error;

    @FXML
    private Button saveButton;

    @FXML
    private Button cancelButton;

    public DeclineExtraWorkDialog(DeclineExtraWorkDialogViewModel model, FxMessages messages) {
        this.model = model;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        note.textProperty().bindBidirectional(model.noteProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        // One click stores once: the buttons and the window wait while the use case runs.
        saveButton.disableProperty().bind(model.busyProperty());
        cancelButton.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
    }

    public void prepare(OrderId id, OrderCard.Item item) {
        model.prepare(id, item);
        service.setText(item.serviceTypeName() == null ? messages.get("orderCard.unknown") : item.serviceTypeName());
        total.setText(MoneyFormat.format(item.total(), messages.locale()));
    }

    /** Called once the decision is stored, even if the window was closed meanwhile. */
    public void whenSaved(Runnable action) {
        model.whenSaved(action);
    }

    /** Whether the decision was stored before the window closed. */
    public boolean saved() {
        return model.savedProperty().get();
    }

    @FXML
    void save() {
        model.save();
    }

    @FXML
    void close() {
        if (model.busyProperty().get()) {
            return;
        }
        root.getScene().getWindow().hide();
    }
}
