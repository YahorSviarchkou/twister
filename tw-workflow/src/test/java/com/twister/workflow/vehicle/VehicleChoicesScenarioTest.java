package com.twister.workflow.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.vehicle.Vehicle;
import com.twister.workflow.customer.CustomerCardTestWorkflow;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.customer.ShowCustomer;
import com.twister.workflow.order.support.SwitchableActor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The front desk registers a vehicle with one of the seeded types and a brand from the list, adding a brand the list
 * lacks; the mechanic sees the same choices.
 */
class VehicleChoicesScenarioTest {

    private final CustomerCardTestWorkflow workflow = new CustomerCardTestWorkflow();
    private CustomerId anna;

    @BeforeEach
    void frontDeskTakesAnnaIn() {
        workflow.orders.session.switchTo(SwitchableActor.FRONT_DESK);
        anna = workflow.customer("Petrova", "Anna", null);
    }

    @Test
    void frontDeskAddsABrandAndRegistersAVehicleOfASeededType() {
        VehicleBrandChoice merida = workflow.addVehicleBrand.handle(new AddVehicleBrand(" Merida "));
        VehicleBrandChoice cube = workflow.addVehicleBrand.handle(new AddVehicleBrand("Cube"));

        workflow.orders.session.switchTo(SwitchableActor.MECHANIC);
        VehicleChoices choices = workflow.vehicleChoices.handle(new ListVehicleChoices());

        assertThat(choices.types())
                .containsExactly(
                        new VehicleTypeChoice(InMemoryVehicleTypes.BIKE, "BIKE"),
                        new VehicleTypeChoice(InMemoryVehicleTypes.KICK_SCOOTER, "KICK_SCOOTER"),
                        new VehicleTypeChoice(InMemoryVehicleTypes.E_SCOOTER, "E_SCOOTER"));
        assertThat(choices.types().getFirst().nameKey()).isEqualTo("vehicle.type.BIKE");
        assertThat(choices.brands()).containsExactly(cube, merida);
        assertThat(merida.name()).isEqualTo("Merida");

        workflow.orders.session.switchTo(SwitchableActor.FRONT_DESK);
        VehicleTypeChoice eScooter = choices.types().getLast();
        var id = workflow.registerVehicle.handle(
                new RegisterVehicle(anna, "Grey Kugoo", null, "G2", null, eScooter.id(), merida.id(), null, null));

        Vehicle vehicle = workflow.vehicles.findById(id).orElseThrow();
        assertThat(vehicle.type().getName()).isEqualTo("E_SCOOTER");
        assertThat(vehicle.brand().getName()).isEqualTo("Merida");
        assertThat(workflow.show.handle(new ShowCustomer(anna)).vehicles())
                .containsExactly(
                        new OwnedVehicle(id, "Grey Kugoo", "E_SCOOTER", "Merida", "G2", null, null, null, null, 0));
    }

    @Test
    void brandNeedsANameNoOtherBrandHasInAnyCase() {
        workflow.addVehicleBrand.handle(new AddVehicleBrand("Merida"));
        workflow.addVehicleBrand.handle(new AddVehicleBrand("Стелс"));

        assertRefused(" ", "vehicleBrand.name.missing");
        assertRefused(null, "vehicleBrand.name.missing");
        assertRefused(" MERIDA ", "vehicleBrand.name.taken");
        // SQLite folds ASCII only; the check runs in Java, so Cyrillic names clash in any case too.
        assertRefused("СТЕЛС", "vehicleBrand.name.taken");
        assertThat(workflow.vehicleChoices.handle(new ListVehicleChoices()).brands())
                .extracting(VehicleBrandChoice::name)
                .containsExactly("Merida", "Стелс");
    }

    private void assertRefused(String name, String key) {
        assertThatThrownBy(() -> workflow.addVehicleBrand.handle(new AddVehicleBrand(name)))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo(key));
    }
}
