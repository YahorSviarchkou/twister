package com.twister.desktop.customer;

import com.twister.desktop.shared.MessageLabels;
import com.twister.domain.customer.CustomerId;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.customer.CustomerMatch;
import java.util.Optional;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** The window to register a customer or change one's contacts; see {@link CustomerDialogViewModel}. */
@FxView
public class CustomerDialog {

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
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved != null) {
                close();
            }
        });
    }

    public void edit(CustomerMatch customer) {
        model.edit(customer);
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
        root.getScene().getWindow().hide();
    }
}
