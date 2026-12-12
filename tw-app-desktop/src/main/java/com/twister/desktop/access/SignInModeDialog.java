package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.SignInMode;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.UserTile;
import java.util.Optional;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanExpression;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/**
 * The window that switches PIN sign-in off or on; see {@link SignInModeViewModel}. Switching on offers "Forgot PIN?":
 * after a while without a PIN an owner may not remember theirs, and may be the only owner.
 */
@FxView
@RequiredArgsConstructor
public class SignInModeDialog {

    private static final double LIST_HEIGHT = 200;

    private final SignInModeViewModel model;
    private final DesktopSession session;
    private final Dialogs dialogs;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private Label intro;

    @FXML
    private VBox warning;

    @FXML
    private CheckBox confirmed;

    @FXML
    private VBox withoutPin;

    @FXML
    private ScrollPane scroll;

    @FXML
    private VBox withoutPinNames;

    @FXML
    private Hyperlink forgotLink;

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
        confirmed.selectedProperty().bindBidirectional(model.warningConfirmedProperty());
        bindShown(warning, model.warnsProperty());
        bindShown(withoutPin, Bindings.isNotEmpty(model.withoutPin()));
        model.withoutPin().addListener((ListChangeListener<String>) change -> showNames());
        MessageLabels.bindCollapsing(error, model.errorKeyProperty(), messages);
        // The list takes the height it needs up to a bound, then scrolls.
        scroll.prefViewportHeightProperty().bind(Bindings.min(LIST_HEIGHT, withoutPinNames.heightProperty()));
        withoutPinNames.heightProperty().addListener((observable, before, height) -> sizeToScene());
        saveButton
                .disableProperty()
                .bind(model.busyProperty().or(model.readyProperty().not()));
        forgotLink.disableProperty().bind(model.busyProperty());
        cancelButton.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.doneProperty().addListener((observable, before, done) -> {
            if (done) {
                close();
            }
        });
    }

    /** Switches to this mode. */
    public void prepare(SignInMode mode) {
        boolean off = mode == SignInMode.NAME_PICK;
        intro.setText(messages.get(off ? "signInMode.off.intro" : "signInMode.on.intro"));
        saveButton.setText(messages.get(off ? "signInMode.off.submit" : "signInMode.on.submit"));
        forgotLink.setVisible(!off);
        forgotLink.setManaged(!off);
        model.prepare(mode);
    }

    /** Whether the mode was switched before the window closed. */
    public boolean changed() {
        return model.doneProperty().get();
    }

    /** The recovery code the owner got switching PIN off. */
    public Optional<RecoveryCode> issued() {
        return Optional.ofNullable(model.issued());
    }

    @FXML
    void save() {
        model.submit();
    }

    // The recovery signs the owner in again with a new PIN; the code that replaced the used one is shown here, before
    // the owner returns to the switch, which then takes the new PIN.
    @FXML
    void forgot() {
        if (model.busyProperty().get()) {
            return;
        }
        session.signedIn()
                .map(owner -> new UserTile(owner.userId(), owner.displayName(), true, true, Optional.empty()))
                .ifPresent(owner -> dialogs.showModal(
                                RecoveryDialog.class, "recovery.title", dialog -> dialog.prepare(owner, true))
                        .replacement()
                        .ifPresent(code -> dialogs.showModal(
                                RecoveryCodeDialog.class,
                                "recoveryCode.title",
                                dialog -> dialog.show(owner.userId(), code))));
    }

    @FXML
    void close() {
        if (model.busyProperty().get()) {
            return;
        }
        if (root.getScene() != null && root.getScene().getWindow() != null) {
            root.getScene().getWindow().hide();
        }
    }

    private void showNames() {
        withoutPinNames
                .getChildren()
                .setAll(model.withoutPin().stream()
                        .map(name -> {
                            var label = new Label(name);
                            label.setWrapText(true);
                            label.getStyleClass().add("tw-strong");
                            return label;
                        })
                        .toList());
        sizeToScene();
    }

    private void sizeToScene() {
        if (root.getScene() != null && root.getScene().getWindow() != null) {
            root.getScene().getWindow().sizeToScene();
        }
    }

    private static void bindShown(Node node, BooleanExpression shown) {
        node.visibleProperty().bind(shown);
        // From visible, before the listener below: sizeToScene() must already see the node in the layout.
        node.managedProperty().bind(node.visibleProperty());
        node.visibleProperty().addListener((observable, before, now) -> {
            if (node.getScene() != null && node.getScene().getWindow() != null) {
                node.getScene().getWindow().sizeToScene();
            }
        });
    }
}
