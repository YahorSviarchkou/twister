package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.UserSummary;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** The window that confirms with a PIN that another owner leaves or returns; see {@link OwnerChangeViewModel}. */
@FxView
@RequiredArgsConstructor
public class OwnerChangeDialog {

    private final OwnerChangeViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private Label intro;

    @FXML
    private PasswordField pin;

    @FXML
    private Label error;

    @FXML
    private Button saveButton;

    @FXML
    private Button cancelButton;

    @FXML
    void initialize() {
        pin.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("\\d{0," + SignInViewModel.MAX_DIGITS + "}") ? change : null));
        pin.textProperty().bindBidirectional(model.pinProperty());
        MessageLabels.bindCollapsing(error, model.errorKeyProperty(), messages);
        saveButton.disableProperty().bind(model.busyProperty());
        cancelButton.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                DialogWindow.close(root);
            }
        });
    }

    public void prepare(UserSummary owner) {
        model.prepare(owner);
        intro.setText(messages.get(owner.active() ? "ownerChange.leaves" : "ownerChange.returns", owner.displayName()));
    }

    /** Whether the change was stored before the window closed. */
    public boolean saved() {
        return model.savedProperty().get();
    }

    @FXML
    void save() {
        model.submit();
    }

    @FXML
    void close() {
        if (model.busyProperty().get()) {
            return;
        }
        DialogWindow.close(root);
    }
}
