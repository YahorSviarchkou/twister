package com.twister.desktop.customer;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.vehicle.TypeAndBrandFields;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.vehicle.VehicleTypeChoice;
import java.util.Optional;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/** The window to add a vehicle to a customer; see {@link VehicleDialogViewModel}. */
@FxView
public class VehicleDialog {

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
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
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
        root.getScene().getWindow().hide();
    }
}
