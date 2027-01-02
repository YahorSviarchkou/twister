package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.domain.access.RecoveryCode;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.UserTile;
import java.util.Optional;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** The window to set a new PIN with the recovery code; see {@link RecoveryDialogViewModel}. */
@FxView
@RequiredArgsConstructor
public class RecoveryDialog {

    private final RecoveryDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private Label intro;

    @FXML
    private TextField code;

    @FXML
    private PasswordField next;

    @FXML
    private PasswordField repeat;

    @FXML
    private Label error;

    @FXML
    private Button saveButton;

    @FXML
    private Button cancelButton;

    @FXML
    void initialize() {
        // The field shows what will be checked: other keyboard layouts and lower case become the code's own letters.
        code.setTextFormatter(new TextFormatter<String>(change -> {
            if (!change.isContentChange()) {
                return change;
            }
            String shown = RecoveryDialogViewModel.display(change.getControlNewText());
            change.setRange(0, change.getControlText().length());
            change.setText(shown);
            change.setCaretPosition(shown.length());
            change.setAnchor(shown.length());
            return change;
        }));
        code.textProperty().bindBidirectional(model.codeProperty());
        next.textProperty().bindBidirectional(model.nextProperty());
        repeat.textProperty().bindBidirectional(model.repeatProperty());
        MessageLabels.bindCollapsing(error, model.errorKeyProperty(), messages);
        saveButton.disableProperty().bind(model.busyProperty());
        cancelButton.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.recoveredProperty().addListener((observable, before, recovered) -> {
            if (recovered) {
                DialogWindow.close(root);
            }
        });
    }

    public void prepare(UserTile owner) {
        prepare(owner, false);
    }

    /** @param signedIn whether the owner recovers within their own session; see {@link #replacement()} */
    public void prepare(UserTile owner, boolean signedIn) {
        model.prepare(owner.userId(), signedIn);
        intro.setText(messages.get("recovery.intro", owner.displayName()));
    }

    /** The new code after a recovery within the session, for the caller to show while that session lasts. */
    public Optional<RecoveryCode> replacement() {
        return model.replacement();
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
