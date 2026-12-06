package com.twister.desktop.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.customer.CustomerCardTestWorkflow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VehicleDialogViewModelTest {

    private final CustomerCardTestWorkflow workflow = new CustomerCardTestWorkflow();
    private final VehicleDialogViewModel model =
            new VehicleDialogViewModel(workflow.registerVehicle, new DirectBackground());
    private CustomerId anna;

    @BeforeEach
    void annaIsACustomer() {
        anna = workflow.customer("Petrova", "Anna", null);
        model.forOwner(anna);
    }

    @Test
    void registersTheVehicleForTheCustomer() {
        model.nameProperty().set(" Blue Merida ");
        model.modelProperty().set("Big.Nine 300");
        model.yearProperty().set("2021");
        model.descriptionProperty().set("  ");

        model.save();

        VehicleId saved = model.savedProperty().get();
        Vehicle vehicle = workflow.vehicles.findById(saved).orElseThrow();
        assertThat(vehicle.owner()).isEqualTo(anna);
        assertThat(vehicle.name()).isEqualTo("Blue Merida");
        assertThat(vehicle.model()).isEqualTo("Big.Nine 300");
        assertThat(vehicle.issueYear()).isEqualTo(2021);
        assertThat(vehicle.description()).isNull();
    }

    @Test
    void yearIsFourDigitsOrNothing() {
        model.nameProperty().set("Blue Merida");
        model.yearProperty().set("21");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("vehicleDialog.year.invalid");
        assertThat(workflow.vehicles.count()).isZero();

        model.yearProperty().set("");
        model.save();

        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(workflow.vehicles
                        .findById(model.savedProperty().get())
                        .orElseThrow()
                        .issueYear())
                .isNull();
    }

    @Test
    void nameIsRequiredAndUnique() {
        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("vehicle.name.missing");

        workflow.vehicle(anna, "Blue Merida");
        model.nameProperty().set("Blue Merida");
        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("vehicle.name.taken");
        assertThat(model.savedProperty().get()).isNull();
    }
}
