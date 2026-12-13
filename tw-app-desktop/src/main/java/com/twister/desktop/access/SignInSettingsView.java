package com.twister.desktop.access;

import com.twister.domain.access.SignInMode;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * The sign-in section of the settings screen, which places it among its own sections; see
 * {@link SignInSettingsViewModel}. Hidden from people who do not manage the staff.
 */
@FxView
@RequiredArgsConstructor
public class SignInSettingsView {

    private static final PseudoClass OFF = PseudoClass.getPseudoClass("off");

    private final SignInSettingsViewModel model;
    private final DesktopSession session;
    private final Dialogs dialogs;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private Label signInState;

    @FXML
    private Button signInSwitch;

    @FXML
    void initialize() {
        root.visibleProperty().bind(model.allowedProperty());
        root.managedProperty().bind(root.visibleProperty());
        model.pinSignInOff().addListener((observable, before, off) -> showSignInMode(off));
        showSignInMode(model.pinSignInOff().get());
        model.load();
    }

    private void showSignInMode(boolean off) {
        root.pseudoClassStateChanged(OFF, off);
        signInState.setText(messages.get(off ? "users.signIn.off" : "users.signIn.pin"));
        signInState.setGraphic(off ? new FontIcon(Feather.ALERT_TRIANGLE) : null);
        signInSwitch.setText(messages.get(off ? "users.signIn.turnOn" : "users.signIn.turnOff"));
    }

    /** Moves the focus to the switch, for a screen that leads here to it. */
    public void focusSwitch() {
        signInSwitch.requestFocus();
    }

    @FXML
    void switchSignInMode() {
        SignInMode target = model.switchTarget();
        long generation = session.generation();
        var owner = session.current().userId();
        var dialog = target == SignInMode.NAME_PICK
                ? dialogs.showModal(
                        SignInModeDialog.class, "signInMode.off.title", controller -> controller.prepare(target))
                : dialogs.showModal(
                        SignInModeDialog.class, "signInMode.on.title", controller -> controller.prepare(target));
        dialog.issued()
                // Not after a lock while the dialog was open: the code is only for its owner.
                .filter(code -> session.isCurrent(generation))
                .ifPresent(code -> dialogs.showModal(
                        RecoveryCodeDialog.class, "recoveryCode.title", controller -> controller.show(owner, code)));
    }
}
