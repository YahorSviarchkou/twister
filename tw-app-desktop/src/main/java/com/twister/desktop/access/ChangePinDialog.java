package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.UserSummary;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** The window for a new PIN; see {@link ChangePinViewModel}. */
@FxView
@RequiredArgsConstructor
public class ChangePinDialog {

    private final ChangePinViewModel model;
    private final FxMessages messages;
    private final Notifier notifier;

    @FXML
    private VBox root;

    @FXML
    private VBox currentFields;

    @FXML
    private Label currentLabel;

    @FXML
    private PasswordField current;

    @FXML
    private Label nextLabel;

    @FXML
    private PasswordField next;

    @FXML
    private Label repeatLabel;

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
        current.textProperty().bindBidirectional(model.currentProperty());
        next.textProperty().bindBidirectional(model.nextProperty());
        repeat.textProperty().bindBidirectional(model.repeatProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        saveButton.disableProperty().bind(model.busyProperty());
        cancelButton.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                String note = model.savedNoteKey();
                if (note != null) {
                    notifier.success(note);
                }
                close();
            }
        });
    }

    /** Sets a new PIN for this person; for an owner only with the PIN of the owner who is signed in. */
    public void resetFor(UserSummary user) {
        model.resetFor(user);
        if (model.asksAsOwner()) {
            currentLabel.setText(messages.get("pinDialog.ownerPin"));
        } else {
            hideCurrent();
        }
    }

    /** Sets the first PIN of the signed-in person, who has none yet. */
    public void setMissing() {
        model.setMissing();
        hideCurrent();
        // The words of the first PIN at sign-in, so both places read the same.
        nextLabel.setText(messages.get("signIn.setPin.pin"));
        repeatLabel.setText(messages.get("signIn.setPin.repeat"));
    }

    /** Whether the PIN was stored before the window closed. */
    public boolean saved() {
        return model.savedProperty().get();
    }

    /** After {@link #setMissing}: whether the person has a PIN now, stored here or already set before. */
    public boolean accountHasPin() {
        return model.accountHasPin();
    }

    @FXML
    void save() {
        model.save();
    }

    private void hideCurrent() {
        currentFields.setVisible(false);
        currentFields.setManaged(false);
    }

    @FXML
    void close() {
        if (model.busyProperty().get()) {
            return;
        }
        DialogWindow.close(root);
    }
}
