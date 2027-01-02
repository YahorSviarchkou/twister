package com.twister.desktop.access;

import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.domain.access.Role;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.UserSummary;
import java.util.Arrays;
import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** The window to add or edit a person; see {@link UserDialogViewModel}. */
@FxView
@RequiredArgsConstructor
public class UserDialog implements SuspendableDialog {

    private final UserDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private TextField name;

    @FXML
    private VBox roles;

    @FXML
    private VBox pinFields;

    @FXML
    private Label pinLabel;

    @FXML
    private PasswordField pin;

    @FXML
    private PasswordField pinRepeat;

    @FXML
    private VBox ownerPinFields;

    @FXML
    private Label ownerPinLabel;

    @FXML
    private PasswordField ownerPin;

    @FXML
    private Label error;

    @FXML
    private Label nameLabel;

    @FXML
    private Label rolesLabel;

    @FXML
    private Label pinRepeatLabel;

    @FXML
    private Label stillNeeded;

    @FXML
    private Button submit;

    @FXML
    void initialize() {
        name.textProperty().bindBidirectional(model.nameProperty());
        for (Role role : Role.values()) {
            var box = new CheckBox(messages.get("access.role." + role.name()));
            box.selectedProperty().bindBidirectional(model.roleProperty(role));
            var hint = new Label(messages.get("userDialog.role." + role.name() + ".hint"));
            hint.getStyleClass().add("tw-muted");
            hint.setWrapText(true);
            hint.setMinHeight(Region.USE_PREF_SIZE);
            hint.visibleProperty().bind(model.newPersonProperty());
            hint.managedProperty().bind(hint.visibleProperty());
            roles.getChildren().add(new VBox(2, box, hint));
        }
        pinLabel.textProperty()
                .bind(model.pinOptional()
                        .map(optional -> messages.get(optional ? "userDialog.pin.optional" : "userDialog.pin")));
        pin.textProperty().bindBidirectional(model.pinProperty());
        pinRepeat.textProperty().bindBidirectional(model.pinRepeatProperty());
        ownerPin.textProperty().bindBidirectional(model.ownerPinProperty());
        ownerPinFields.visibleProperty().bind(model.ownerPinRequired());
        ownerPinFields.managedProperty().bind(ownerPinFields.visibleProperty());
        model.ownerPinRequired().addListener((observable, before, now) -> {
            // The window is already open when the role is ticked.
            if (root.getScene() != null && root.getScene().getWindow() != null) {
                Platform.runLater(() -> root.getScene().getWindow().sizeToScene());
            }
        });
        var fields = new FormFields(messages, error, model.errorKeyProperty(), this::errorField);
        fields.field(nameLabel, name);
        fields.field(
                rolesLabel,
                roles,
                Arrays.stream(Role.values()).map(model::roleProperty).toArray(ObservableValue<?>[]::new));
        fields.field(pinLabel, pin, pin.textProperty(), pinRepeat.textProperty());
        fields.field(pinRepeatLabel, pinRepeat);
        fields.field(ownerPinLabel, ownerPin);
        fields.required(nameLabel);
        fields.required(pinLabel, model.pinRequired());
        fields.required(pinRepeatLabel, model.pinRequired());
        fields.required(rolesLabel);
        fields.required(ownerPinLabel, model.ownerPinRequired());
        fields.submit(submit, stillNeeded, model.missingFieldsProperty(), model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
    }

    /** Edits this person; a PIN is reset separately. */
    public void edit(UserSummary user) {
        model.edit(user);
        submit.setText(messages.get("form.saveChanges"));
        pinFields.setVisible(false);
        pinFields.setManaged(false);
    }

    /** What to do when the save is refused because the person changed since the list was read. */
    public void whenOutdated(Runnable refresh) {
        model.errorKeyProperty().addListener((observable, before, key) -> {
            if ("user.stale".equals(key)) {
                refresh.run();
            }
        });
    }

    /** The name and the roles may wait for the same person, a PIN may not. */
    @Override
    public void suspending() {
        model.clearPins();
    }

    /** Whether the person was stored before the window closed. */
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
        DialogWindow.close(root);
    }

    private Node errorField(String key) {
        return switch (key) {
            case String value
            when value.equals("access.user.nameTaken") || value.startsWith("access.user.name.") -> name;
            case "access.user.roles.empty" -> roles;
            case String value
            when value.startsWith("access.ownerPin.") || value.equals("access.pin.locked") -> ownerPin;
            case String value
            when value.startsWith("access.pin.")
                    || value.equals("pin.mismatch")
                    || value.equals("access.owner.pinRequired") -> pin;
            default -> null;
        };
    }
}
