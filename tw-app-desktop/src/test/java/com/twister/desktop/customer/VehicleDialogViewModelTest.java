package com.twister.desktop.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.customer.CustomerCardTestWorkflow;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.customer.ShowCustomer;
import com.twister.workflow.vehicle.AddVehicleBrand;
import com.twister.workflow.vehicle.InMemoryVehicleTypes;
import com.twister.workflow.vehicle.VehicleTypeChoice;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VehicleDialogViewModelTest {

    private final CustomerCardTestWorkflow workflow = new CustomerCardTestWorkflow();
    private final VehicleDialogViewModel model = new VehicleDialogViewModel(
            workflow.registerVehicle,
            workflow.changeVehicle,
            workflow.vehicleChoices,
            workflow.addVehicleBrand,
            new DirectBackground());
    private CustomerId anna;

    @BeforeEach
    void annaIsACustomer() {
        anna = workflow.customer("Petrova", "Anna", null);
        workflow.addVehicleBrand.handle(new AddVehicleBrand("Merida"));
        model.forOwner(anna, List.of());
        model.load();
    }

    @Test
    void picksASeededTypeAndAKnownBrandTypedInAnotherCase() {
        var fields = model.typeAndBrand();
        assertThat(fields.types())
                .extracting(VehicleTypeChoice::code)
                .containsExactly("BIKE", "KICK_SCOOTER", "E_SCOOTER");
        assertThat(fields.brandNames()).containsExactly("Merida");
        model.nameProperty().set("Blue Merida");
        fields.typeProperty().set(fields.types().getFirst());
        fields.brandNameProperty().set(" MERIDA ");

        model.save();

        Vehicle vehicle =
                workflow.vehicles.findById(model.savedProperty().get()).orElseThrow();
        assertThat(vehicle.type().getId()).isEqualTo(InMemoryVehicleTypes.BIKE);
        assertThat(vehicle.brand().getName()).isEqualTo("Merida");
        assertThat(workflow.vehicleBrands.count()).isOne();
    }

    @Test
    void addsABrandTheListLacks() {
        model.nameProperty().set("Grey Kugoo");
        model.typeAndBrand().typeProperty().set(model.typeAndBrand().types().getLast());
        model.typeAndBrand().brandNameProperty().set("Kugoo");

        model.save();

        Vehicle vehicle =
                workflow.vehicles.findById(model.savedProperty().get()).orElseThrow();
        assertThat(vehicle.type().getName()).isEqualTo("E_SCOOTER");
        assertThat(vehicle.brand().getName()).isEqualTo("Kugoo");
        assertThat(workflow.vehicleBrands.count()).isEqualTo(2);
    }

    @Test
    void aBrandAddedBeforeTheVehicleIsRefusedIsOfferedNext() {
        model.typeAndBrand().brandNameProperty().set("Kugoo");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("vehicle.name.missing");
        assertThat(model.typeAndBrand().brandNames()).containsExactly("Kugoo", "Merida");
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
        assertThat(vehicle.type()).isNull();
        assertThat(vehicle.brand()).isNull();
    }

    @Test
    void yearIsFourDigitsOrNothing() {
        model.nameProperty().set("Blue Merida");
        model.yearProperty().set("21");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("vehicle.year.invalid");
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
    void nameIsRequiredAndARepeatedOneOnlyWarns() {
        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("vehicle.name.missing");

        VehicleId first = workflow.vehicle(anna, "Blue Merida");
        model.forOwner(
                anna, List.of(new OwnedVehicle(first, "Blue Merida", null, null, null, null, null, null, null, 0)));
        model.nameProperty().set("Blue Meri");
        assertThat(model.nameRepeatedProperty().get()).isFalse();
        model.nameProperty().set(" blue merida ");
        assertThat(model.nameRepeatedProperty().get()).isTrue();

        model.serialNumberProperty().set(" WTU 123-A ");
        model.colourProperty().set("blue");
        model.save();

        Vehicle second = workflow.vehicles.findById(model.savedProperty().get()).orElseThrow();
        assertThat(second.id()).isNotEqualTo(first);
        assertThat(second.serialNumber()).isEqualTo("WTU 123-A");
        assertThat(second.colour()).isEqualTo("blue");
    }

    @Test
    void correctsARegisteredVehicleFromAllItsDetails() {
        var types = model.typeAndBrand().types();
        model.nameProperty().set("Blue Merida");
        model.typeAndBrand().typeProperty().set(types.getLast());
        model.typeAndBrand().brandNameProperty().set("Merida");
        model.modelProperty().set("Big.Nine");
        model.yearProperty().set("2021");
        model.serialNumberProperty().set("WTU 1");
        model.colourProperty().set("blue");
        model.descriptionProperty().set("Scratched");
        model.save();
        VehicleId id = model.savedProperty().get();
        Vehicle before = workflow.vehicles.findById(id).orElseThrow();
        List<OwnedVehicle> owned = workflow.show.handle(new ShowCustomer(anna)).vehicles();

        // The types may be loaded before or after the vehicle is given.
        for (boolean loadedFirst : new boolean[] {true, false}) {
            var edit = newModel(new DirectBackground());
            if (loadedFirst) {
                edit.load();
            }
            edit.edit(owned.getFirst(), owned);
            if (!loadedFirst) {
                edit.load();
            }
            assertThat(edit.nameRepeatedProperty().get()).as("its own name").isFalse();
            assertThat(edit.missingFieldsProperty().getValue()).isEmpty();
            edit.save();
            assertThat(edit.savedProperty().get()).isEqualTo(id);
            assertThat(workflow.vehicles.findById(id)).as("nothing changed").contains(before);
        }

        var edit = newModel(new DirectBackground());
        edit.load();
        edit.edit(owned.getFirst(), owned);
        edit.nameProperty().set("Green Merida");
        edit.save();

        Vehicle changed = workflow.vehicles.findById(id).orElseThrow();
        assertThat(changed.name()).isEqualTo("Green Merida");
        assertThat(changed.type().getName()).isEqualTo("E_SCOOTER");
        assertThat(changed.serialNumber()).isEqualTo("WTU 1");
        assertThat(workflow.vehicles.count()).isOne();

        var outdated = newModel(new DirectBackground());
        outdated.load();
        outdated.edit(owned.getFirst(), owned);
        outdated.save();
        assertThat(outdated.errorKeyProperty().get()).isEqualTo("vehicle.stale");
        assertThat(outdated.savedProperty().get()).isNull();
    }

    @Test
    void aBrandThatDiffersOnlyInCaseFromAnotherStaysTheSame() {
        var older = new VehicleBrand();
        older.setName("MERIDA");
        workflow.vehicleBrands.save(older);
        for (String brand : List.of("Merida", "MERIDA")) {
            var fresh = newModel(new DirectBackground());
            fresh.forOwner(anna, List.of());
            fresh.load();
            fresh.nameProperty().set("Bike");
            fresh.typeAndBrand().brandNameProperty().set(brand);

            fresh.save();

            assertThat(workflow.vehicles
                            .findById(fresh.savedProperty().get())
                            .orElseThrow()
                            .brand()
                            .getName())
                    .isEqualTo(brand);
        }
    }

    private VehicleDialogViewModel newModel(Background background) {
        return new VehicleDialogViewModel(
                workflow.registerVehicle,
                workflow.changeVehicle,
                workflow.vehicleChoices,
                workflow.addVehicleBrand,
                background);
    }

    @Test
    void aDoubleClickRegistersTheVehicleOnce() {
        var held = new HeldBackground();
        var slow = new VehicleDialogViewModel(
                workflow.registerVehicle,
                workflow.changeVehicle,
                workflow.vehicleChoices,
                workflow.addVehicleBrand,
                held);
        slow.forOwner(anna, List.of());
        slow.nameProperty().set("Blue Merida");

        slow.save();
        slow.save();

        assertThat(held.waiting()).isOne();
        held.finishAll();
        assertThat(slow.savedProperty().get()).isNotNull();
    }

    @Test
    void tracksMissingFieldsInFormOrder() {
        model.load();
        assertThat(model.missingFieldsProperty().getValue())
                .containsExactly("vehicleDialog.name", "vehicleDialog.type");

        model.nameProperty().set("Blue Merida");
        model.typeAndBrand().typeProperty().set(model.typeAndBrand().types().getFirst());

        assertThat(model.missingFieldsProperty().getValue()).isEmpty();
    }
}
