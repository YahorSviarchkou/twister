package com.twister.desktop.customer;

import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.domain.customer.CustomerId;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.customer.CustomerMatch;
import java.util.Optional;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** The window to register a customer or change one's contacts; see {@link CustomerDialogViewModel}. */
@FxView
public class CustomerDialog implements SuspendableDialog {

    private final CustomerDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private TextField surname;

    @FXML
    private TextField name;

    @FXML
    private TextField patronymic;

    @FXML
    private TextField phone;

    @FXML
    private TextField email;

    @FXML
    private Label error;

    @FXML
    private Label surnameLabel;

    @FXML
    private Label nameLabel;

    @FXML
    private Label patronymicLabel;

    @FXML
    private Label phoneLabel;

    @FXML
    private Label emailLabel;

    @FXML
    private Label stillNeeded;

    @FXML
    private Button submit;

    @FXML
    private Button cancel;

    public CustomerDialog(CustomerDialogViewModel model, FxMessages messages) {
        this.model = model;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        surname.textProperty().bindBidirectional(model.surnameProperty());
        name.textProperty().bindBidirectional(model.nameProperty());
        patronymic.textProperty().bindBidirectional(model.patronymicProperty());
        phone.textProperty().bindBidirectional(model.phoneProperty());
        email.textProperty().bindBidirectional(model.emailProperty());
        var fields = new FormFields(messages, error, model.errorKeyProperty(), this::errorField);
        fields.field(surnameLabel, surname);
        fields.field(nameLabel, name);
        fields.field(patronymicLabel, patronymic);
        fields.field(phoneLabel, phone);
        fields.field(emailLabel, email);
        fields.required(surnameLabel);
        fields.required(nameLabel);
        fields.submit(submit, stillNeeded, model.missingFieldsProperty(), model.busyProperty());
        cancel.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved != null) {
                close();
            }
        });
    }

    public void edit(CustomerMatch customer) {
        model.edit(customer);
        submit.setText(messages.get("form.saveChanges"));
    }

    /** The customer stored before the window closed, if any. */
    public Optional<CustomerId> saved() {
        return Optional.ofNullable(model.savedProperty().get());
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
            case String value when value.startsWith("customer.surname.") -> surname;
            case String value when value.startsWith("customer.name.") -> name;
            case String value when value.startsWith("customer.patronymic.") -> patronymic;
            case String value when value.startsWith("customer.phone.") -> phone;
            case String value when value.startsWith("customer.email.") -> email;
            default -> null;
        };
    }
}
