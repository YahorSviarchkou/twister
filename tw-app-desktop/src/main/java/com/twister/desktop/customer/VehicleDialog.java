package com.twister.desktop.customer;

import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.vehicle.TypeAndBrandFields;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.vehicle.VehicleTypeChoice;
import java.util.Optional;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** The window to add a vehicle to a customer; see {@link VehicleDialogViewModel}. */
@FxView
public class VehicleDialog implements SuspendableDialog {

    private final VehicleDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private TextField name;

    @FXML
    private ComboBox<VehicleTypeChoice> type;

    @FXML
    private ComboBox<String> brand;

    @FXML
    private TextField vehicleModel;

    @FXML
    private TextField year;

    @FXML
    private TextField description;

    @FXML
    private Label error;

    @FXML
    private Label nameLabel;

    @FXML
    private Label typeLabel;

    @FXML
    private Label brandLabel;

    @FXML
    private Label vehicleModelLabel;

    @FXML
    private Label yearLabel;

    @FXML
    private Label descriptionLabel;

    @FXML
    private Label stillNeeded;

    @FXML
    private Button submit;

    @FXML
    private Button cancel;

    public VehicleDialog(VehicleDialogViewModel model, FxMessages messages) {
        this.model = model;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        name.textProperty().bindBidirectional(model.nameProperty());
        TypeAndBrandFields.bind(type, brand, model.typeAndBrand(), messages);
        vehicleModel.textProperty().bindBidirectional(model.modelProperty());
        year.textProperty().bindBidirectional(model.yearProperty());
        description.textProperty().bindBidirectional(model.descriptionProperty());
        var fields = new FormFields(messages, error, model.errorKeyProperty(), this::errorField);
        fields.field(nameLabel, name);
        fields.field(typeLabel, type, type.valueProperty());
        fields.field(brandLabel, brand, model.typeAndBrand().brandNameProperty());
        fields.field(vehicleModelLabel, vehicleModel);
        fields.field(yearLabel, year);
        fields.field(descriptionLabel, description);
        fields.required(nameLabel);
        fields.required(typeLabel);
        fields.submit(submit, stillNeeded, model.missingFieldsProperty(), model.busyProperty());
        cancel.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved != null) {
                close();
            }
        });
        model.load();
    }

    public void forOwner(CustomerId owner) {
        model.forOwner(owner);
    }

    /** The vehicle registered before the window closed, if any. */
    public Optional<VehicleId> saved() {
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
        root.getScene().getWindow().hide();
    }

    private Node errorField(String key) {
        return switch (key) {
            case String value when value.startsWith("vehicle.name.") -> name;
            case String value when value.startsWith("vehicleBrand.name.") -> brand;
            case "vehicleDialog.year.invalid" -> year;
            default -> null;
        };
    }
}
