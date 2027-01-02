package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.domain.access.RecoveryCode;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import java.util.Optional;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** The window that asks the owner's PIN for a new recovery code; see {@link NewRecoveryCodeViewModel}. */
@FxView
@RequiredArgsConstructor
public class NewRecoveryCodeDialog {

    private final NewRecoveryCodeViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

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
        model.issuedProperty().addListener((observable, before, issued) -> {
            if (issued) {
                DialogWindow.close(root);
            }
        });
    }

    /** The new code, if one was issued before the window closed. */
    public Optional<RecoveryCode> issued() {
        return Optional.ofNullable(model.issued());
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
