package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.domain.access.Role;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.UserSummary;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** The window to add or edit a person; see {@link UserDialogViewModel}. */
@FxView
@RequiredArgsConstructor
public class UserDialog {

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
    private Label error;

    @FXML
    void initialize() {
        name.textProperty().bindBidirectional(model.nameProperty());
        for (Role role : Role.values()) {
            var box = new CheckBox(messages.get("access.role." + role.name()));
            box.selectedProperty().bindBidirectional(model.roleProperty(role));
            roles.getChildren().add(box);
        }
        pinLabel.textProperty()
                .bind(model.pinOptional()
                        .map(optional -> messages.get(optional ? "userDialog.pin.optional" : "userDialog.pin")));
        pin.textProperty().bindBidirectional(model.pinProperty());
        pinRepeat.textProperty().bindBidirectional(model.pinRepeatProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
    }

    /** Edits this person; a PIN is reset separately. */
    public void edit(UserSummary user) {
        model.edit(user);
        pinFields.setVisible(false);
        pinFields.setManaged(false);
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
        root.getScene().getWindow().hide();
    }
}
