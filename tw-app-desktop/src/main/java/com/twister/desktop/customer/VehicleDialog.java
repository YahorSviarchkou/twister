package com.twister.desktop.customer;

import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.vehicle.TypeAndBrandFields;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.vehicle.VehicleTypeChoice;
import java.util.List;
import java.util.Optional;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** The window to add a vehicle to a customer or to change one; see {@link VehicleDialogViewModel}. */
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
    private TextField serialNumber;

    @FXML
    private TextField colour;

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
    private Label serialNumberLabel;

    @FXML
    private Label colourLabel;

    @FXML
    private Label descriptionLabel;

    @FXML
    private Label nameRepeated;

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
        serialNumber.textProperty().bindBidirectional(model.serialNumberProperty());
        colour.textProperty().bindBidirectional(model.colourProperty());
        description.textProperty().bindBidirectional(model.descriptionProperty());
        var fields = new FormFields(messages, error, model.errorKeyProperty(), this::errorField);
        fields.field(nameLabel, name);
        fields.field(typeLabel, type, type.valueProperty());
        fields.field(brandLabel, brand, model.typeAndBrand().brandNameProperty());
        fields.field(vehicleModelLabel, vehicleModel);
        fields.field(yearLabel, year);
        fields.field(serialNumberLabel, serialNumber);
        fields.field(colourLabel, colour);
        fields.field(descriptionLabel, description);
        nameRepeated.visibleProperty().bind(model.nameRepeatedProperty());
        nameRepeated.managedProperty().bind(nameRepeated.visibleProperty());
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

    /** @param vehicles those the customer already has */
    public void forOwner(CustomerId owner, List<OwnedVehicle> vehicles) {
        model.forOwner(owner, vehicles);
    }

    /** @param vehicles all of the same customer */
    public void edit(OwnedVehicle vehicle, List<OwnedVehicle> vehicles) {
        model.edit(vehicle, vehicles);
        submit.setText(messages.get("form.saveChanges"));
    }

    /** The vehicle stored before the window closed, if any. */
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
        DialogWindow.close(root);
    }

    private Node errorField(String key) {
        return switch (key) {
            case String value when value.startsWith("vehicle.name.") -> name;
            case String value when value.startsWith("vehicleBrand.name.") -> brand;
            case "vehicle.year.invalid" -> year;
            case "vehicle.model.tooLong" -> vehicleModel;
            case "vehicle.serialNumber.tooLong" -> serialNumber;
            case "vehicle.colour.tooLong" -> colour;
            case "vehicle.description.tooLong" -> description;
            default -> null;
        };
    }
}
