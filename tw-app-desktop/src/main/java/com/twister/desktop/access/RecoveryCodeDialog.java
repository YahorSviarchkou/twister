package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.UserId;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/**
 * The window with a new recovery code; see {@link RecoveryCodeDialogViewModel}. No copy button: the clipboard is
 * shared and Windows keeps its history, and eight symbols are quick to write down.
 */
@FxView
@RequiredArgsConstructor
public class RecoveryCodeDialog {

    private final RecoveryCodeDialogViewModel model;
    private final DesktopSession session;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private Label code;

    @FXML
    private Label error;

    @FXML
    private Button confirmButton;

    @FXML
    void initialize() {
        code.textProperty().bind(model.codeProperty());
        MessageLabels.bindCollapsing(error, model.errorKeyProperty(), messages);
        confirmButton.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.confirmedProperty().addListener((observable, before, confirmed) -> {
            if (confirmed) {
                close();
            }
        });
        // The code belongs to the person who was signed in when it was shown.
        session.generationProperty().addListener((observable, before, now) -> close());
    }

    public void show(UserId owner, RecoveryCode recoveryCode) {
        model.show(owner, recoveryCode);
    }

    @FXML
    void confirm() {
        model.confirm();
    }

    private void close() {
        if (root.getScene() != null && root.getScene().getWindow() != null) {
            root.getScene().getWindow().hide();
        }
    }
}
