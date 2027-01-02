package com.twister.desktop.reference;

import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.shared.ui.NumberField;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.reference.ServiceTypeRow;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** The window to add or change a service; see {@link ServiceTypeDialogViewModel}. */
@FxView
@RequiredArgsConstructor
public class ServiceTypeDialog implements SuspendableDialog {

    private final ServiceTypeDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private TextField name;

    @FXML
    private TextField description;

    @FXML
    private NumberField price;

    @FXML
    private Label error;

    @FXML
    private Label nameLabel;

    @FXML
    private Label descriptionLabel;

    @FXML
    private Label priceLabel;

    @FXML
    private Label stillNeeded;

    @FXML
    private Button submit;

    @FXML
    private Button cancel;

    @FXML
    void initialize() {
        name.textProperty().bindBidirectional(model.nameProperty());
        description.textProperty().bindBidirectional(model.descriptionProperty());
        price.textProperty().bindBidirectional(model.priceProperty());
        price.reportTo(model.errorKeyProperty(), "money.severalValues");
        var fields = new FormFields(messages, error, model.errorKeyProperty(), this::errorField);
        fields.field(nameLabel, name);
        fields.field(descriptionLabel, description);
        fields.field(priceLabel, price);
        fields.required(nameLabel);
        fields.required(priceLabel);
        fields.submit(submit, stillNeeded, model.missingFieldsProperty(), model.busyProperty());
        cancel.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        price.setPromptText(messages.get("form.example", MoneyFormat.format(new Money(125_000), messages.locale())));
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
    }

    public void edit(ServiceTypeRow service) {
        model.edit(service);
        submit.setText(messages.get("form.saveChanges"));
    }

    /** Whether the service was stored before the window closed. */
    public boolean saved() {
        return model.savedProperty().get();
    }

    /** The id of the stored service, {@code null} unless it was {@linkplain #saved() saved}. */
    public Long stored() {
        return model.stored();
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
            case String value when value.startsWith("serviceType.name.") -> name;
            case String value when value.startsWith("serviceType.price.") || value.startsWith("money.") -> price;
            case "serviceType.description.tooLong" -> description;
            default -> null;
        };
    }
}
